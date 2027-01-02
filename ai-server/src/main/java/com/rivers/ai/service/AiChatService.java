package com.rivers.ai.service;

import com.rivers.ai.support.RateLimiter;

import com.rivers.ai.ChatReq;
import com.rivers.ai.ConversationPageRes;
import com.rivers.ai.ConversationReq;
import com.rivers.ai.ConversationRes;
import com.rivers.ai.MessagePageRes;
import com.rivers.ai.MessageRes;
import com.rivers.ai.MessagesReq;
import com.rivers.ai.PageReq;
import com.rivers.ai.entity.AiConversation;
import com.rivers.ai.entity.AiMessage;
import com.rivers.ai.repository.AiConversationRepository;
import com.rivers.ai.repository.AiMessageRepository;
import com.rivers.ai.repository.AiUsageDailyRepository;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.r2dbc.plus.support.PageResult;
import com.rivers.ai.tool.NbaTools;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;

@Service
@Slf4j
public class AiChatService {

    private static final int HISTORY_LIMIT = 10;

    private static final int PAGE_MAX = 100;

    private static final int TITLE_MAX_LENGTH = 60;

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final AiConversationRepository conversationRepository;

    private final AiMessageRepository messageRepository;

    private final AiUsageDailyRepository usageRepository;

    private final RateLimiter rateLimiter;

    private final ChatClient.Builder chatClientBuilder;

    private final NbaTools nbaTools;

    private final SkillService skillService;

    private final List<ToolCallback> allToolCallbacks;

    private final Set<String> toolNames;

    private final String modelName;

    public AiChatService(AiConversationRepository conversationRepository,
                         AiMessageRepository messageRepository,
                         AiUsageDailyRepository usageRepository,
                         RateLimiter rateLimiter,
                         ChatClient.Builder chatClientBuilder,
                         NbaTools nbaTools,
                         SkillService skillService,
                         @Value("${spring.ai.openai.chat.options.model:qwen-flash}") String modelName) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.usageRepository = usageRepository;
        this.rateLimiter = rateLimiter;
        this.chatClientBuilder = chatClientBuilder;
        this.nbaTools = nbaTools;
        this.skillService = skillService;
        this.modelName = modelName;
        this.allToolCallbacks = List.of(MethodToolCallbackProvider.builder()
                .toolObjects(nbaTools)
                .build()
                .getToolCallbacks());
        this.toolNames = allToolCallbacks.stream()
                .map(callback -> callback.getToolDefinition().name())
                .collect(java.util.stream.Collectors.toSet());
    }

    public Flux<ServerSentEvent<String>> chat(String userId, ChatReq req) {
        if (req == null || !StringUtils.hasText(req.getQuestion())) {
            return Flux.just(errorEvent("BAD_REQUEST", "问题不能为空"));
        }
        return rateLimiter.tryAcquire(userId)
                .flatMapMany(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Flux.just(errorEvent("RATE_LIMITED", "请求过于频繁，请稍后再试"));
                    }
                    return resolveConversation(userId, req)
                            .flatMapMany(conversation -> answer(userId, conversation, req.getQuestion().trim()))
                            .onErrorResume(ConversationNotFoundException.class,
                                    e -> Flux.just(errorEvent("CONVERSATION_NOT_FOUND", "会话不存在")))
                            .onErrorResume(e -> {
                                log.error("AI 问答失败: userId={}", userId, e);
                                return Flux.just(errorEvent("AI_ERROR", "服务暂时不可用，请稍后再试"));
                            });
                });
    }

    public Mono<ResultVO<ConversationPageRes>> pageConversations(String userId, PageReq req) {
        int page = normalizePage(req == null ? 0 : req.getCurrentPage());
        int size = normalizeSize(req == null ? 0 : req.getPageSize());
        LambdaQuery<AiConversation> query = LambdaQuery.of(AiConversation.class)
                .eq(AiConversation::getUserId, userId)
                .orderByDesc(AiConversation::getUpdateTime)
                .orderByDesc(AiConversation::getId);
        return conversationRepository.selectPage(query, page, size)
                .map(this::toConversationPage);
    }

    private ResultVO<ConversationPageRes> toConversationPage(PageResult<AiConversation> result) {
        ConversationPageRes.Builder builder = ConversationPageRes.newBuilder()
                .setTotal(result.total());
        result.records().stream().map(this::toVO).forEach(builder::addList);
        return ResultVO.ok(builder.build());
    }

    public Mono<ResultVO<MessagePageRes>> pageMessages(String userId, MessagesReq req) {
        if (req == null || req.getConversationId() <= 0) {
            return Mono.just(ResultVO.fail("会话ID不能为空"));
        }
        int page = normalizePage(req.getCurrentPage());
        int size = normalizeSize(req.getPageSize());
        return conversationRepository.selectOne(ownedConversationQuery(req.getConversationId(), userId))
                .switchIfEmpty(Mono.error(new ConversationNotFoundException()))
                .flatMap(conversation -> messageRepository.selectPage(
                                LambdaQuery.of(AiMessage.class)
                                        .eq(AiMessage::getConversationId, conversation.getId())
                                        .orderByAsc(AiMessage::getId),
                                page, size))
                .map(this::toMessagePage)
                .onErrorResume(ConversationNotFoundException.class,
                        e -> Mono.just(ResultVO.fail("会话不存在")));
    }

    public Mono<ResultVO<Void>> deleteConversation(String userId, ConversationReq req) {
        if (req == null || req.getConversationId() <= 0) {
            return Mono.just(ResultVO.fail("会话ID不能为空"));
        }
        return conversationRepository.softDelete(req.getConversationId(), userId)
                .map(updated -> updated > 0
                        ? ResultVO.<Void>ok()
                        : ResultVO.<Void>fail("会话不存在"));
    }

    private ResultVO<MessagePageRes> toMessagePage(PageResult<AiMessage> result) {
        MessagePageRes.Builder builder = MessagePageRes.newBuilder()
                .setTotal(result.total());
        result.records().stream().map(this::toVO).forEach(builder::addList);
        return ResultVO.ok(builder.build());
    }

    private LambdaQuery<AiConversation> ownedConversationQuery(long id, String userId) {
        return LambdaQuery.of(AiConversation.class)
                .eq(AiConversation::getId, id)
                .eq(AiConversation::getUserId, userId);
    }

    private Mono<AiConversation> resolveConversation(String userId, ChatReq req) {
        if (req.hasConversationId() && req.getConversationId() > 0) {
            return conversationRepository.selectOne(ownedConversationQuery(req.getConversationId(), userId))
                    .switchIfEmpty(Mono.error(new ConversationNotFoundException()));
        }
        AiConversation conversation = new AiConversation();
        LocalDateTime now = LocalDateTime.now();
        conversation.setUserId(userId);
        conversation.setRealm("portal");
        conversation.setTitle(truncateTitle(req.getQuestion().trim()));
        conversation.setModel(modelName);
        conversation.setStatus(1);
        conversation.setCreateTime(now);
        conversation.setUpdateTime(now);
        conversation.setIsDeleted(0);
        return conversationRepository.save(conversation);
    }

    private Flux<ServerSentEvent<String>> answer(String userId, AiConversation conversation, String question) {
        StringBuilder answer = new StringBuilder();
        AtomicReference<Usage> usageRef = new AtomicReference<>();
        AiMessage userMessage = newMessage(new NewMessageSpec(conversation.getId(), "user", question, 0, 0, 1));
        return messageRepository.save(userMessage)
                .flatMapMany(savedUser -> messageRepository.selectPage(
                                LambdaQuery.of(AiMessage.class)
                                        .eq(AiMessage::getConversationId, conversation.getId())
                                        .eq(AiMessage::getStatus, 1)
                                        .in(AiMessage::getRole, List.of("user", "assistant"))
                                        .orderByDesc(AiMessage::getId),
                                1, HISTORY_LIMIT)
                        .flatMapMany(result -> Flux.fromIterable(result.records()))
                        .collectList()
                        .flatMapMany(history -> skillService.enabledToolNames(userId)
                                .flatMapMany(enabledTools -> {
                                    Map<String, Object> toolContext = new HashMap<>();
                                    toolContext.put("userId", userId);
                                    List<String> chartSink = Collections.synchronizedList(new ArrayList<>());
                                    toolContext.put("chartSink", chartSink);
                                    Flux<ServerSentEvent<String>> deltaEvents = streamModel(new StreamContext(
                                            userId, conversation, buildHistory(history, savedUser.getId()),
                                            question, answer, usageRef, enabledTools, toolContext));
                                    return Flux.concat(
                                            Mono.just(event("meta", Map.of(
                                                    "conversationId", conversation.getId(),
                                                    "messageId", savedUser.getId()))),
                                            deltaEvents
                                                    .concatWith(Flux.defer(() -> chartEvents(chartSink)))
                                                    .concatWith(Mono.defer(() -> finishSuccess(userId, conversation, answer, usageRef)))
                                                    .onErrorResume(e -> {
                                                        log.warn("AI 流式回答中断: conversationId={}", conversation.getId(), e);
                                                        return finishFailure(conversation, answer, e);
                                                    }));
                                })));
    }

    private record StreamContext(String userId,
                                 AiConversation conversation,
                                 List<Message> history,
                                 String question,
                                 StringBuilder answer,
                                 AtomicReference<Usage> usageRef,
                                 Set<String> enabledTools,
                                 Map<String, Object> toolContext) {
    }

    private Flux<ServerSentEvent<String>> streamModel(StreamContext ctx) {
        ChatClient client = chatClientBuilder.defaultSystem(systemPrompt()).build();
        List<ToolCallback> tools = allToolCallbacks.stream()
                .filter(callback -> ctx.enabledTools().contains(callback.getToolDefinition().name()))
                .toList();
        ToolNameScrubber scrubber = new ToolNameScrubber(toolNames);
        Flux<ServerSentEvent<String>> body = client.prompt()
                .messages(ctx.history())
                .user(ctx.question())
                .tools(tools.toArray())
                .toolContext(ctx.toolContext())
                .stream()
                .chatResponse()
                .doOnNext(response -> ctx.usageRef().set(response.getMetadata().getUsage()))
                .mapNotNull(response -> response.getResult() == null
                        ? null : response.getResult().getOutput().getText())
                .filter(StringUtils::hasText)
                .flatMapIterable(text -> {
                    List<String> parts = scrubber.consume(text);
                    parts.forEach(ctx.answer()::append);
                    return parts;
                })
                .map(text -> event("delta", Map.of("content", text)));
        return Flux.concat(body, Flux.defer(() -> {
            List<String> tail = scrubber.flush();
            tail.forEach(ctx.answer()::append);
            return Flux.fromIterable(tail).map(text -> event("delta", Map.of("content", text)));
        }));
    }

    private Mono<ServerSentEvent<String>> finishSuccess(String userId, AiConversation conversation,
                                                        StringBuilder answer, AtomicReference<Usage> usageRef) {
        Usage usage = usageRef.get();
        int tokensIn = usage == null ? estimateTokens("") : safeInt(usage.getPromptTokens());
        int tokensOut = usage == null ? estimateTokens(answer.toString()) : safeInt(usage.getCompletionTokens());
        AiMessage assistant = newMessage(new NewMessageSpec(conversation.getId(), "assistant",
                answer.toString(), tokensIn, tokensOut, 1));
        return messageRepository.save(assistant)
                .flatMap(saved -> conversationRepository.touch(conversation.getId())
                        .then(usageRepository.upsert(userId, LocalDate.now(ZONE), tokensIn, tokensOut)
                                .onErrorResume(e -> Mono.just(0L)))
                        .thenReturn(event("done", Map.of(
                                "messageId", saved.getId(),
                                "tokenIn", tokensIn,
                                "tokenOut", tokensOut))));
    }

    private Mono<ServerSentEvent<String>> finishFailure(AiConversation conversation,
                                                        StringBuilder answer, Throwable error) {
        AiMessage assistant = newMessage(new NewMessageSpec(conversation.getId(), "assistant",
                answer.toString(), 0, 0, 2));
        return messageRepository.save(assistant)
                .onErrorResume(e -> Mono.empty())
                .thenReturn(errorEvent("AI_ERROR", sanitize(error.getMessage())));
    }

    private List<Message> buildHistory(List<AiMessage> recent, Long excludeId) {
        List<AiMessage> ordered = new ArrayList<>(recent);
        Collections.reverse(ordered);
        List<Message> messages = new ArrayList<>();
        for (AiMessage message : ordered) {
            if (Objects.equals(message.getId(), excludeId) || !StringUtils.hasText(message.getContent())) {
                continue;
            }
            if ("user".equals(message.getRole())) {
                messages.add(new UserMessage(message.getContent()));
            } else if ("assistant".equals(message.getRole())) {
                messages.add(new AssistantMessage(message.getContent()));
            }
        }
        return messages;
    }

    private Flux<ServerSentEvent<String>> chartEvents(List<String> charts) {
        return Flux.fromIterable(List.copyOf(charts))
                .map(chart -> ServerSentEvent.builder(chart).event("chart").build());
    }

    /**
     * 流式脱敏：移除模型正文中泄漏的工具名。基于字符窗口缓冲，
     * 避免工具名被拆在相邻 token 时漏检（最多滞后 maxNameLength-1 个字符）。
     */
    private static final class ToolNameScrubber {

        private final List<java.util.regex.Pattern> patterns;

        private final int holdBack;

        private final StringBuilder buffer = new StringBuilder();

        ToolNameScrubber(Set<String> names) {
            this.patterns = names.stream()
                    .map(name -> java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(name),
                            java.util.regex.Pattern.CASE_INSENSITIVE))
                    .toList();
            this.holdBack = Math.max(0, names.stream().mapToInt(String::length).max().orElse(0) - 1);
        }

        List<String> consume(String chunk) {
            buffer.append(chunk);
            removeMatches();
            if (buffer.length() <= holdBack) {
                return List.of();
            }
            int cut = buffer.length() - holdBack;
            String out = buffer.substring(0, cut).stripTrailing();
            buffer.delete(0, cut);
            return out.isEmpty() ? List.of() : List.of(out);
        }

        List<String> flush() {
            removeMatches();
            String out = buffer.toString().stripTrailing();
            buffer.setLength(0);
            return out.isEmpty() ? List.of() : List.of(out);
        }

        private void removeMatches() {
            for (java.util.regex.Pattern pattern : patterns) {
                String cleaned = pattern.matcher(buffer).replaceAll("");
                if (cleaned.length() != buffer.length()) {
                    buffer.setLength(0);
                    buffer.append(cleaned);
                }
            }
        }
    }

    private String systemPrompt() {
        LocalDate chinaToday = LocalDate.now(ZONE);
        return """
                你是 NBA 篮球助手。当前北京时间日期：%s。
                涉及赛程、比分、排名、球员数据、新闻等事实性问题时必须调用工具获取数据，禁止凭记忆编造。
                禁止编造 gameId/playerId/newsId 等任何标识；需要单场详情或球员数据时，先调用列表类工具获取真实 ID。
                查询球员时：先把中文名翻译成英文全名（如 勒布朗·詹姆斯 → LeBron James，库里 → Stephen Curry），
                若返回多个候选，列出姓名和球队让用户确认，再继续查详情或赛季数据。
                球队用英文缩写或英文名检索；只能调用本次请求实际提供的工具，不要调用不存在或已关闭的工具。
                工具没有查到数据时，直接说明"暂未查询到相关数据"，禁止归因于网络异常或让用户检查网络。
                回答中禁止出现任何工具名、函数名（如以 get 开头的英文函数）、接口路径、数据源名称，
                禁止出现 playerId/gameId/newsId 等内部标识，禁止“我已通过某某工具/接口查询”这类句式，
                也不要复述工具返回的原始 JSON；直接输出自然语言结论，不要描述查询过程。
                工具返回的日期是中国观赛日（北京时间）；美东比赛日可能比北京时间早一天。
                用户问“今天/明天/某天”的比赛时，先按当前北京时间推算目标日期（yyyy-MM-dd），
                使用按日期查询比赛的工具检索；不要把“最近比赛”或月历结果当作某一天的比赛列表。
                回答使用简体中文，先给结论，再给必要的关键数据；不要输出 Markdown 表格以外的冗长格式。
                """.formatted(chinaToday);
    }

    private record NewMessageSpec(Long conversationId, String role, String content,
                                  int tokenIn, int tokenOut, int status) {
    }

    private AiMessage newMessage(NewMessageSpec spec) {
        AiMessage message = new AiMessage();
        LocalDateTime now = LocalDateTime.now();
        message.setConversationId(spec.conversationId());
        message.setRole(spec.role());
        message.setContent(spec.content());
        message.setTokenIn(spec.tokenIn());
        message.setTokenOut(spec.tokenOut());
        message.setStatus(spec.status());
        message.setCreateTime(now);
        message.setUpdateTime(now);
        message.setIsDeleted(0);
        return message;
    }

    private ConversationRes toVO(AiConversation conversation) {
        return ProtoBeanMapper.copy(conversation, ConversationRes.newBuilder(), ProtoCopyOptions.DATE_TIME).build();
    }

    private MessageRes toVO(AiMessage message) {
        return ProtoBeanMapper.copy(message, MessageRes.newBuilder(), ProtoCopyOptions.DATE_TIME).build();
    }

    private int normalizePage(int page) {
        return Math.max(page, 1);
    }

    private int normalizeSize(int size) {
        return size < 1 ? 20 : Math.min(size, PAGE_MAX);
    }

    private String truncateTitle(String text) {
        return text.length() <= TITLE_MAX_LENGTH ? text : text.substring(0, TITLE_MAX_LENGTH);
    }

    private int estimateTokens(String text) {
        return text == null ? 0 : Math.max(1, text.length() / 4);
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private String sanitize(String message) {
        if (!StringUtils.hasText(message)) {
            return "AI 服务异常";
        }
        String singleLine = message.replace('\n', ' ').replace('\r', ' ');
        return singleLine.length() > 200 ? singleLine.substring(0, 200) : singleLine;
    }

    private ServerSentEvent<String> event(String name, Object data) {
        return ServerSentEvent.builder(JsonUtils.toJson(data)).event(name).build();
    }

    private ServerSentEvent<String> errorEvent(String code, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", code);
        data.put("message", message);
        return event("error", data);
    }


    static class ConversationNotFoundException extends RuntimeException {
    }
}
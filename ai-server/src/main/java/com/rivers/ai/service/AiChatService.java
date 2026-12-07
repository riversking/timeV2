package com.rivers.ai.service;

import com.rivers.ai.dto.ChatReq;
import com.rivers.ai.dto.ConversationPageRes;
import com.rivers.ai.dto.ConversationReq;
import com.rivers.ai.dto.ConversationVO;
import com.rivers.ai.dto.MessagePageRes;
import com.rivers.ai.dto.MessageVO;
import com.rivers.ai.dto.MessagesReq;
import com.rivers.ai.dto.PageReq;
import com.rivers.ai.entity.AiConversation;
import com.rivers.ai.entity.AiMessage;
import com.rivers.ai.repository.AiConversationRepository;
import com.rivers.ai.repository.AiMessageRepository;
import com.rivers.ai.repository.AiUsageDailyRepository;
import com.rivers.ai.tool.NbaTools;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AiChatService {

    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);

    private static final int HISTORY_LIMIT = 10;

    private static final int PAGE_MAX = 100;

    private static final int TITLE_MAX_LENGTH = 60;

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AiConversationRepository conversationRepository;

    private final AiMessageRepository messageRepository;

    private final AiUsageDailyRepository usageRepository;

    private final RateLimiter rateLimiter;

    private final ChatClient.Builder chatClientBuilder;

    private final NbaTools nbaTools;

    private final SkillService skillService;

    private final List<ToolCallback> allToolCallbacks;

    @Value("${spring.ai.openai.chat.options.model:qwen-flash}")
    private String modelName;

    public AiChatService(AiConversationRepository conversationRepository,
                         AiMessageRepository messageRepository,
                         AiUsageDailyRepository usageRepository,
                         RateLimiter rateLimiter,
                         ChatClient.Builder chatClientBuilder,
                         NbaTools nbaTools,
                         SkillService skillService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.usageRepository = usageRepository;
        this.rateLimiter = rateLimiter;
        this.chatClientBuilder = chatClientBuilder;
        this.nbaTools = nbaTools;
        this.skillService = skillService;
        this.allToolCallbacks = List.of(MethodToolCallbackProvider.builder()
                .toolObjects(nbaTools)
                .build()
                .getToolCallbacks());
    }

    public Flux<ServerSentEvent<String>> chat(String userId, ChatReq req) {
        if (req == null || !StringUtils.hasText(req.question())) {
            return Flux.just(errorEvent("BAD_REQUEST", "问题不能为空"));
        }
        return rateLimiter.tryAcquire(userId)
                .flatMapMany(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Flux.just(errorEvent("RATE_LIMITED", "请求过于频繁，请稍后再试"));
                    }
                    return resolveConversation(userId, req)
                            .flatMapMany(conversation -> answer(userId, conversation, req.question().trim()))
                            .onErrorResume(ConversationNotFoundException.class,
                                    e -> Flux.just(errorEvent("CONVERSATION_NOT_FOUND", "会话不存在")))
                            .onErrorResume(e -> {
                                log.error("AI 问答失败: userId={}", userId, e);
                                return Flux.just(errorEvent("AI_ERROR", "服务暂时不可用，请稍后再试"));
                            });
                });
    }

    public Mono<ResultVO<ConversationPageRes>> pageConversations(String userId, PageReq req) {
        int page = normalizePage(req == null ? null : req.currentPage());
        int size = normalizeSize(req == null ? null : req.pageSize());
        long offset = (long) (page - 1) * size;
        return conversationRepository.countOwned(userId)
                .flatMap(total -> conversationRepository.pageOwned(userId, size, offset)
                        .map(this::toVO)
                        .collectList()
                        .map(list -> ResultVO.ok(new ConversationPageRes(list, total))));
    }

    public Mono<ResultVO<MessagePageRes>> pageMessages(String userId, MessagesReq req) {
        if (req == null || req.conversationId() == null) {
            return Mono.just(ResultVO.fail("会话ID不能为空"));
        }
        int page = normalizePage(req.currentPage());
        int size = normalizeSize(req.pageSize());
        long offset = (long) (page - 1) * size;
        return conversationRepository.findOwned(req.conversationId(), userId)
                .switchIfEmpty(Mono.error(new ConversationNotFoundException()))
                .flatMap(conversation -> messageRepository.count(conversation.getId())
                        .flatMap(total -> messageRepository.page(conversation.getId(), size, offset)
                                .map(this::toVO)
                                .collectList()
                                .map(list -> ResultVO.ok(new MessagePageRes(list, total)))))
                .onErrorResume(ConversationNotFoundException.class,
                        e -> Mono.just(ResultVO.fail("会话不存在")));
    }

    public Mono<ResultVO<Void>> deleteConversation(String userId, ConversationReq req) {
        if (req == null || req.conversationId() == null) {
            return Mono.just(ResultVO.fail("会话ID不能为空"));
        }
        return conversationRepository.softDelete(req.conversationId(), userId)
                .map(updated -> updated > 0
                        ? ResultVO.<Void>ok()
                        : ResultVO.<Void>fail("会话不存在"));
    }

    private Mono<AiConversation> resolveConversation(String userId, ChatReq req) {
        if (req.conversationId() != null) {
            return conversationRepository.findOwned(req.conversationId(), userId)
                    .switchIfEmpty(Mono.error(new ConversationNotFoundException()));
        }
        AiConversation conversation = new AiConversation();
        LocalDateTime now = LocalDateTime.now();
        conversation.setUserId(userId);
        conversation.setRealm("portal");
        conversation.setTitle(truncateTitle(req.question().trim()));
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
        AiMessage userMessage = newMessage(conversation.getId(), "user", question, 0, 0, 1);
        return messageRepository.save(userMessage)
                .flatMapMany(savedUser -> messageRepository.findRecent(conversation.getId(), HISTORY_LIMIT)
                        .collectList()
                        .flatMapMany(history -> skillService.enabledToolNames(userId)
                                .flatMapMany(enabledTools -> {
                                    Flux<ServerSentEvent<String>> deltaEvents = streamModel(userId,
                                            conversation, buildHistory(history, savedUser.getId()),
                                            question, answer, usageRef, enabledTools);
                                    return Flux.concat(
                                            Mono.just(event("meta", Map.of(
                                                    "conversationId", conversation.getId(),
                                                    "messageId", savedUser.getId()))),
                                            deltaEvents
                                                    .concatWith(Mono.defer(() -> finishSuccess(userId, conversation, answer, usageRef)))
                                                    .onErrorResume(e -> {
                                                        log.warn("AI 流式回答中断: conversationId={}", conversation.getId(), e);
                                                        return finishFailure(conversation, answer, e);
                                                    }));
                                })));
    }

    private Flux<ServerSentEvent<String>> streamModel(String userId,
                                                      AiConversation conversation,
                                                      List<Message> history,
                                                      String question,
                                                      StringBuilder answer,
                                                      AtomicReference<Usage> usageRef,
                                                      Set<String> enabledTools) {
        ChatClient client = chatClientBuilder.defaultSystem(systemPrompt()).build();
        List<ToolCallback> tools = allToolCallbacks.stream()
                .filter(callback -> enabledTools.contains(callback.getToolDefinition().name()))
                .toList();
        return client.prompt()
                .messages(history)
                .user(question)
                .tools(tools.toArray())
                .toolContext(Map.of("userId", userId))
                .stream()
                .chatResponse()
                .doOnNext(response -> usageRef.set(response.getMetadata().getUsage()))
                .mapNotNull(response -> response.getResult() == null || response.getResult().getOutput() == null
                        ? null : response.getResult().getOutput().getText())
                .filter(StringUtils::hasText)
                .doOnNext(answer::append)
                .map(text -> event("delta", Map.of("content", text)));
    }

    private Mono<ServerSentEvent<String>> finishSuccess(String userId, AiConversation conversation,
                                                        StringBuilder answer, AtomicReference<Usage> usageRef) {
        Usage usage = usageRef.get();
        int tokensIn = usage == null ? estimateTokens("") : safeInt(usage.getPromptTokens());
        int tokensOut = usage == null ? estimateTokens(answer.toString()) : safeInt(usage.getCompletionTokens());
        AiMessage assistant = newMessage(conversation.getId(), "assistant", answer.toString(), tokensIn, tokensOut, 1);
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
        AiMessage assistant = newMessage(conversation.getId(), "assistant", answer.toString(), 0, 0, 2);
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
                回答中禁止出现工具名、函数名、接口路径、playerId/gameId/newsId 等内部标识，
                也不要复述工具返回的原始 JSON；只输出自然语言的分析结论。
                工具返回的日期是中国观赛日（北京时间）；美东比赛日可能比北京时间早一天。
                回答使用简体中文，先给结论，再给必要的关键数据；不要输出 Markdown 表格以外的冗长格式。
                """.formatted(chinaToday);
    }

    private AiMessage newMessage(Long conversationId, String role, String content,
                                 int tokenIn, int tokenOut, int status) {
        AiMessage message = new AiMessage();
        LocalDateTime now = LocalDateTime.now();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        message.setTokenIn(tokenIn);
        message.setTokenOut(tokenOut);
        message.setStatus(status);
        message.setCreateTime(now);
        message.setUpdateTime(now);
        message.setIsDeleted(0);
        return message;
    }

    private ConversationVO toVO(AiConversation conversation) {
        return new ConversationVO(conversation.getId(), conversation.getTitle(), conversation.getModel(),
                format(conversation.getUpdateTime()));
    }

    private MessageVO toVO(AiMessage message) {
        return new MessageVO(message.getId(), message.getRole(), message.getContent(),
                message.getStatus(), format(message.getCreateTime()));
    }

    private String format(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }

    private int normalizePage(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    private int normalizeSize(Integer size) {
        return size == null || size < 1 ? 20 : Math.min(size, PAGE_MAX);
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

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static class ConversationNotFoundException extends RuntimeException {
    }
}
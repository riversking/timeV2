import { nextTick, onBeforeUnmount, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import clientHttp from "@/services/clientHttp";
import { useClientAuth } from "./useClientAuth";
import type { ChartData } from "@/utils/portal/aiChart";

interface ConversationItem {
  id: number;
  title: string;
  model: string;
  updateTime: string;
}

interface ChatMessage {
  key: string;
  role: "user" | "assistant";
  content: string;
  pending?: boolean;
  charts?: ChartData[];
}

interface AssistantMessageRow {
  id?: string | number;
  role?: string;
  content?: string;
}

interface StreamErrorData {
  code?: string;
  message?: string;
  conversationId?: number;
  content?: string;
}

interface SkillItem {
  key: string;
  name: string;
  category: string;
  description: string;
  examples: string[];
  enabled: boolean;
}

export function usePortalAiAssistant() {
  const { isClientLoggedIn: loggedIn, openLoginDialog } = useClientAuth();

  const questionPool = [
    "今天有哪些 NBA 比赛？",
    "这个月哪些天比赛最多？",
    "当前球队排名前十是谁？",
    "最近有什么 NBA 新闻？",
    "对比一下东契奇和亚历山大的数据",
    "湖人这赛季表现怎么样？",
    "勇士现在的阵容有哪些人？",
    "凯尔特人最近几场比赛结果如何？",
    "湖人最近有什么交易或签约动态？",
    "我关注了哪些球队社区？",
    "这个赛季得分榜前五是谁？",
    "詹姆斯本赛季场均数据如何？",
  ];

  const SUGGESTION_COUNT = 4;
  const suggestions = ref<string[]>([]);

  function shuffleQuestions() {
    const pool = questionPool.filter((q) => !suggestions.value.includes(q));
    const source = pool.length >= SUGGESTION_COUNT ? pool : [...questionPool];
    const picked: string[] = [];
    while (picked.length < SUGGESTION_COUNT && source.length) {
      picked.push(source.splice(Math.floor(Math.random() * source.length), 1)[0]);
    }
    suggestions.value = picked;
  }

  shuffleQuestions();

  const skillsView = ref(false);
  const skills = ref<SkillItem[]>([]);
  const skillsLoading = ref(false);

  async function loadSkills() {
    if (skillsLoading.value || skills.value.length) return;
    skillsLoading.value = true;
    try {
      const res = await clientHttp.post("/api/ai-server/ai/skills", {});
      if (res.data?.code === 200) {
        skills.value = res.data.data || [];
      }
    } catch (error) {
      console.error("加载技能失败", error);
    } finally {
      skillsLoading.value = false;
    }
  }

  function openSkills() {
    skillsView.value = true;
    loadSkills();
  }

  function useExample(question: string) {
    skillsView.value = false;
    ask(question);
  }

  async function toggleSkill(skill: SkillItem, enabled: boolean) {
    const enabledCount = skills.value.filter((item) => item.enabled).length;
    if (!enabled && enabledCount <= 1) {
      ElMessage.warning("至少保留一个启用技能");
      return;
    }
    try {
      const res = await clientHttp.post("/api/ai-server/ai/skills/toggle", {
        key: skill.key,
        enabled,
      });
      if (res.data?.code !== 200) {
        ElMessage.error(res.data?.message || "设置失败");
        return;
      }
      skill.enabled = enabled;
    } catch (error) {
      console.error("设置技能失败", error);
      ElMessage.error("设置失败");
    }
  }

  const open = ref(false);
  const sidebarOpen = ref(true);
  const conversations = ref<ConversationItem[]>([]);
  const conversationId = ref<number | null>(null);
  const messages = ref<ChatMessage[]>([]);
  const input = ref("");
  const streaming = ref(false);
  const scrollRef = ref<{ setScrollTop: (top: number) => void } | null>(null);
  let seq = 0;
  let streamAbort: AbortController | null = null;

  const nextKey = () => `local-${Date.now()}-${seq++}`;

  function togglePanel() {
    open.value = !open.value;
    if (open.value) {
      loadConversations();
      scrollToBottom();
    }
  }

  function toggleSidebar() {
    sidebarOpen.value = !sidebarOpen.value;
  }

  async function loadConversations() {
    if (!loggedIn.value) return;
    try {
      const res = await clientHttp.post("/api/ai-server/ai/conversation/page", {
        currentPage: 1,
        pageSize: 30,
      });
      if (res.data?.code === 200) {
        conversations.value = res.data.data?.list || [];
      }
    } catch (error) {
      console.error("加载会话失败", error);
    }
  }

  async function openConversation(conv: ConversationItem) {
    if (streaming.value) return;
    conversationId.value = conv.id;
    messages.value = [];
    try {
      const res = await clientHttp.post("/api/ai-server/ai/conversation/messages", {
        conversationId: conv.id,
        currentPage: 1,
        pageSize: 50,
      });
      if (res.data?.code === 200) {
        messages.value = (res.data.data?.list || []).map((m: AssistantMessageRow) => ({
          key: `db-${m.id}`,
          role: m.role === "assistant" ? "assistant" : "user",
          content: m.content || "",
        }));
        scrollToBottom();
      }
    } catch (error) {
      console.error("加载消息失败", error);
    }
  }

  function newChat() {
    if (streaming.value) return;
    conversationId.value = null;
    messages.value = [];
    input.value = "";
  }

  const confirmingId = ref<number | null>(null);

  function selectConversation(conv: ConversationItem) {
    confirmingId.value = null;
    openConversation(conv);
  }

  function askDelete(conv: ConversationItem) {
    if (streaming.value) return;
    confirmingId.value = conv.id;
  }

  function cancelDelete() {
    confirmingId.value = null;
  }

  async function confirmDelete(conv: ConversationItem) {
    if (streaming.value) return;
    confirmingId.value = null;
    try {
      const res = await clientHttp.post("/api/ai-server/ai/conversation/delete", { conversationId: conv.id });
      if (res.data?.code !== 200) {
        ElMessage.error(res.data?.message || "删除失败");
        return;
      }
      if (conversationId.value === conv.id) newChat();
      await loadConversations();
    } catch {
      ElMessage.error("删除失败");
    }
  }

  function ask(question: string) {
    input.value = question;
    send();
  }

  function onEnter(event: Event | KeyboardEvent) {
    const keyboard = event as KeyboardEvent;
    if (keyboard.shiftKey) return;
    keyboard.preventDefault();
    send();
  }

  async function send() {
    if (!loggedIn.value) {
      openLoginDialog();
      return;
    }
    const question = input.value.trim();
    if (!question || streaming.value) return;
    input.value = "";
    streaming.value = true;

    messages.value.push({ key: nextKey(), role: "user", content: question });
    const pendingIndex = messages.value.length;
    messages.value.push({ key: nextKey(), role: "assistant", content: "", pending: true });
    // 必须通过响应式代理更新，直接改原始对象不会触发渲染
    const pending = messages.value[pendingIndex];
    scrollToBottom();

    const controller = new AbortController();
    streamAbort?.abort();
    streamAbort = controller;
    try {
      const response = await fetch("/api/ai-server/ai/chat", {
        method: "POST",
        credentials: "include",
        signal: controller.signal,
        headers: {
          "Content-Type": "application/json",
          "X-Requested-With": "XMLHttpRequest",
        },
        body: JSON.stringify(
          conversationId.value ? { conversationId: conversationId.value, question } : { question },
        ),
      });
      if (response.status === 401) {
        pending.content = "请先登录后再使用 AI 问答。";
        return;
      }
      if (!response.ok || !response.body) {
        throw new Error(`HTTP ${response.status}`);
      }
      await consumeStream(response.body.getReader(), pending);
      if (!pending.content) {
        pending.content = "未收到服务端响应，请重试。";
      }
    } catch (error: unknown) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      if (!pending.content) pending.content = "服务暂时不可用，请稍后再试。";
      const message = error instanceof Error ? error.message : "请求失败";
      ElMessage.error(message);
    } finally {
      if (streamAbort === controller) streamAbort = null;
      pending.pending = false;
      streaming.value = false;
      if (!controller.signal.aborted) {
        await loadConversations();
      }
      scrollToBottom();
    }
  }

  async function consumeStream(reader: ReadableStreamDefaultReader<Uint8Array>, pending: ChatMessage) {
    const decoder = new TextDecoder();
    let buffer = "";
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let index = buffer.search(/\r?\n\r?\n/);
      while (index >= 0) {
        const match = buffer.match(/\r?\n\r?\n/)!;
        handleFrame(buffer.slice(0, index), pending);
        buffer = buffer.slice(index + match[0].length);
        index = buffer.search(/\r?\n\r?\n/);
      }
    }
    if (buffer.trim()) handleFrame(buffer, pending);
  }

  function handleFrame(raw: string, pending: ChatMessage) {
    let event = "message";
    const dataLines: string[] = [];
    for (const line of raw.split("\n")) {
      if (line.startsWith("event:")) event = line.slice(6).trim();
      else if (line.startsWith("data:")) dataLines.push(line.slice(5).replace(/^ /, ""));
    }
    const payload = dataLines.join("\n");
    if (!payload) return;
    let data: StreamErrorData | null = null;
    try {
      data = JSON.parse(payload) as StreamErrorData;
    } catch {
      return;
    }
    if (event === "meta") {
      conversationId.value = typeof data.conversationId === "number" ? data.conversationId : conversationId.value;
      loadConversations();
      return;
    }
    if (event === "delta") {
      pending.content += String(data.content || "");
      scrollToBottom();
      return;
    }
    if (event === "chart") {
      if (!pending.charts) {
        pending.charts = [];
      }
      pending.charts.push(data as unknown as ChartData);
      scrollToBottom();
      return;
    }
    if (event === "done") {
      pending.pending = false;
      return;
    }
    if (event === "error") {
      pending.pending = false;
      pending.content = data.code === "UNAUTHORIZED"
        ? "请先登录后再使用 AI 问答。"
        : String(data.message || "AI 服务异常");
    }
  }

  function scrollToBottom() {
    nextTick(() => scrollRef.value?.setScrollTop(Number.MAX_SAFE_INTEGER));
  }

  onMounted(() => {
    if (loggedIn.value) loadConversations();
  });

  onBeforeUnmount(() => {
    streamAbort?.abort();
    streamAbort = null;
  });

  return {
    loggedIn,
    openLoginDialog,
    suggestions,
    shuffleQuestions,
    skillsView,
    skills,
    skillsLoading,
    openSkills,
    useExample,
    toggleSkill,
    open,
    sidebarOpen,
    conversations,
    conversationId,
    messages,
    input,
    streaming,
    scrollRef,
    confirmingId,
    togglePanel,
    toggleSidebar,
    newChat,
    selectConversation,
    askDelete,
    cancelDelete,
    confirmDelete,
    ask,
    onEnter,
    send,
  };
}

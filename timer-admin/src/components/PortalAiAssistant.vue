<template>
  <div class="ai-assistant">
    <!-- 悬浮气泡 -->
    <button
      class="ai-bubble"
      :style="{ left: bubblePos.x + 'px', top: bubblePos.y + 'px' }"
      title="AI 篮球助手"
      @pointerdown="startDrag($event, 'bubble')"
      @pointerenter="onBallEnter"
      @pointermove="onBallMove"
      @pointerleave="onBallLeave"
    >
      <span class="orb-ring" />
      <span class="ball-surface">
        <span ref="sphereRef" class="ball-sphere">
          <span class="seam-system">
            <span class="ball-ring ring-1"></span>
            <span class="ball-ring ring-2"></span>
            <span class="ball-ring ring-3"></span>
            <span class="ball-ring ring-4"></span>
          </span>
        </span>
      </span>
      <span v-if="!open" class="bubble-dot" />
    </button>

    <!-- 可拖动面板：左历史 + 右对话 -->
    <section
      v-if="open"
      class="ai-panel"
      :style="{ left: panelPos.x + 'px', top: panelPos.y + 'px' }"
    >
      <header class="ai-head" @pointerdown="startDrag($event, 'panel')">
        <div class="head-title">
          <span class="head-orb">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.4">
              <circle cx="12" cy="12" r="3" fill="currentColor" stroke="none" />
              <circle cx="12" cy="12" r="6.4" opacity="0.5" />
            </svg>
          </span>
          <span>AI 篮球助手</span>
          <span class="head-live">LIVE DATA</span>
        </div>
        <div class="head-actions" @pointerdown.stop>
          <el-button link title="新会话" @click="newChat">
            <el-icon><Plus /></el-icon>
          </el-button>
          <el-button link title="显示/隐藏历史" @click="toggleSidebar">
            <el-icon><Clock /></el-icon>
          </el-button>
          <el-button link title="最小化" @click="open = false">
            <el-icon><Close /></el-icon>
          </el-button>
        </div>
      </header>

      <div class="panel-body">
        <aside v-show="sidebarOpen" class="ai-side">
          <div class="side-head">
            <span>历史会话</span>
            <span class="side-count">{{ conversations.length }}</span>
          </div>
          <el-scrollbar class="side-list">
            <div
              v-for="conv in conversations"
              :key="conv.id"
              class="side-item"
              :class="{ active: conv.id === conversationId }"
              @click="selectConversation(conv)"
            >
              <span class="side-title" :class="{ danger: confirmingId === conv.id }">
                {{ confirmingId === conv.id ? '确认删除该会话？' : (conv.title || '新会话') }}
              </span>
              <template v-if="confirmingId === conv.id">
                <el-icon class="side-ok" title="确认删除" @click.stop="confirmDelete(conv)"><Check /></el-icon>
                <el-icon class="side-cancel" title="取消" @click.stop="cancelDelete"><Close /></el-icon>
              </template>
              <el-icon v-else class="side-del" title="删除" @click.stop="askDelete(conv)"><Delete /></el-icon>
            </div>
            <el-empty v-if="!conversations.length" description="暂无会话" :image-size="48" />
          </el-scrollbar>
        </aside>

        <section class="ai-main">
          <div v-if="!loggedIn" class="login-tip">
            <p>登录后即可使用 AI 篮球问答</p>
            <el-button type="primary" size="small" @click="openLoginDialog">去登录</el-button>
          </div>

          <template v-else>
            <div v-if="skillsView" class="skills-view">
              <div class="skills-head">
                <span class="skills-title">技能市场</span>
                <span class="skills-sub">点示例问题即可体验</span>
                <button class="skills-back" type="button" @click="skillsView = false">返回对话</button>
              </div>
              <el-scrollbar class="skills-scroll">
                <div class="skill-grid">
                  <div
                    v-for="skill in skills"
                    :key="skill.key"
                    class="skill-card"
                    :class="{ disabled: !skill.enabled }"
                  >
                    <div class="skill-top">
                      <span class="skill-name">{{ skill.name }}</span>
                      <span class="skill-cat">{{ skill.category }}</span>
                      <el-switch
                        class="skill-switch"
                        size="small"
                        :model-value="skill.enabled"
                        @change="(val) => toggleSkill(skill, Boolean(val))"
                      />
                    </div>
                    <p class="skill-desc">{{ skill.description }}</p>
                    <div class="skill-examples">
                      <button
                        v-for="q in skill.examples"
                        :key="q"
                        type="button"
                        :disabled="!skill.enabled"
                        @click="useExample(q)"
                      >
                        {{ q }}
                      </button>
                    </div>
                  </div>
                </div>
                <el-empty
                  v-if="!skills.length && !skillsLoading"
                  description="技能加载中或暂不可用"
                  :image-size="48"
                />
              </el-scrollbar>
            </div>
            <template v-else>
            <el-scrollbar ref="scrollRef" class="ai-scroll">
              <div class="msg-list">
                <div v-if="!messages.length" class="welcome">
                  <div class="welcome-head">
                    <p class="welcome-title">问我任何 NBA 问题</p>
                    <button class="refresh-btn" type="button" title="换一批问题" @click="shuffleQuestions">
                      <el-icon><Refresh /></el-icon>
                    </button>
                  </div>
                  <div class="chips">
                    <button v-for="q in suggestions" :key="q" @click="ask(q)">{{ q }}</button>
                  </div>
                </div>
                <div v-for="msg in messages" :key="msg.key" class="msg" :class="msg.role">
                  <div class="bubble" :class="{ 'has-chart': msg.charts && msg.charts.length }">
                    <span v-if="msg.content" v-html="renderContent(msg.content)" />
                    <span v-else-if="msg.pending" class="thinking">正在查询数据…</span>
                    <span v-if="msg.pending" class="caret" />

                    <div v-for="(chart, chi) in msg.charts || []" :key="chi" class="ai-chart">
                      <div class="ai-chart-head">{{ chart.title || "数据对比" }}</div>
                      <div class="ai-chart-legend">
                        <span v-for="(series, si) in chart.series" :key="series.name">
                          <i :style="{ background: chartColor(si) }"></i>{{ series.name }}
                        </span>
                      </div>
                      <div class="ai-chart-plot">
                        <div
                          v-for="(cat, ci) in chart.categories"
                          :key="`${cat}-${ci}`"
                          class="ai-chart-group"
                        >
                          <div class="ai-chart-bars">
                            <div
                              v-for="(series, si) in chart.series"
                              :key="series.name"
                              class="ai-chart-col"
                            >
                              <span class="ai-chart-val">{{ formatChartValue(series.data?.[ci] ?? 0) }}</span>
                              <div
                                class="ai-chart-bar"
                                :style="{
                                  height: chartPct(chart, ci, series.data?.[ci] ?? 0) + '%',
                                  background: chartColor(si),
                                }"
                              />
                            </div>
                          </div>
                          <span class="ai-chart-cat">{{ cat }}</span>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </el-scrollbar>

            <div class="ai-input">
              <div class="composer">
                <el-input
                  v-model="input"
                  type="textarea"
                  :rows="2"
                  resize="none"
                  :disabled="streaming"
                  placeholder="Enter 发送，Shift+Enter 换行"
                  @keydown.enter="onEnter"
                />
                <div class="composer-bar">
                  <button class="tool-btn" type="button" title="技能市场" @click="openSkills">
                    <el-icon><MagicStick /></el-icon>
                  </button>
                  <button
                    class="send-btn"
                    type="button"
                    title="发送"
                    :disabled="streaming"
                    @click="send"
                  >
                    <el-icon v-if="streaming" class="is-loading"><Loading /></el-icon>
                    <el-icon v-else><Promotion /></el-icon>
                  </button>
                </div>
              </div>
            </div>
            </template>
          </template>
        </section>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from "vue";
import { Check, Clock, Close, Delete, Loading, MagicStick, Plus, Promotion, Refresh } from "@element-plus/icons-vue";
import { ElMessage } from "element-plus";
import clientHttp from "@/services/clientHttp";
import { useClientAuth } from "@/composables/useClientAuth";

interface ConversationItem {
  id: number;
  title: string;
  model: string;
  updateTime: string;
}

interface ChartSeries {
  name: string;
  data: number[];
}

interface ChartData {
  type: string;
  title?: string;
  categories: string[];
  series: ChartSeries[];
}

interface ChatMessage {
  key: string;
  role: "user" | "assistant";
  content: string;
  pending?: boolean;
  charts?: ChartData[];
}

const BUBBLE_SIZE = 56;
const PANEL_WIDTH = 920;
const PANEL_HEIGHT = 680;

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

/** 随机换一批默认问题，尽量避免与当前重复 */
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

interface SkillItem {
  key: string;
  name: string;
  category: string;
  description: string;
  examples: string[];
  enabled: boolean;
}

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
const sphereRef = ref<HTMLElement | null>(null);
let sphereTiltX = 0;
let sphereTiltY = 0;
let sphereHovering = false;
let sphereRaf = 0;

const conversations = ref<ConversationItem[]>([]);
const conversationId = ref<number | null>(null);
const messages = ref<ChatMessage[]>([]);
const input = ref("");
const streaming = ref(false);
const scrollRef = ref<any>(null);
let seq = 0;

const CHAT_DRAWER_SPACE = 428;
const bubblePos = reactive(loadPosition("ai-bubble-pos", () => ({
  x: Math.max(
    12,
    window.innerWidth - BUBBLE_SIZE - (window.innerWidth >= 860 ? CHAT_DRAWER_SPACE : 24),
  ),
  y: Math.max(12, window.innerHeight - BUBBLE_SIZE - 32),
})));
// 旧位置落在聊天抽屉右下角区域时，自动左移避免遮挡
if (
  window.innerWidth >= 860 &&
  bubblePos.x + BUBBLE_SIZE > window.innerWidth - 416 &&
  bubblePos.y + BUBBLE_SIZE > window.innerHeight - 50
) {
  bubblePos.x = Math.max(12, window.innerWidth - BUBBLE_SIZE - CHAT_DRAWER_SPACE);
}
const panelPos = reactive(loadPosition("ai-panel-pos", () => ({
  x: clamp(bubblePos.x - PANEL_WIDTH + BUBBLE_SIZE, 8, window.innerWidth - PANEL_WIDTH - 8),
  y: Math.max(8, bubblePos.y - PANEL_HEIGHT + BUBBLE_SIZE),
})));

const nextKey = () => `local-${Date.now()}-${seq++}`;

/** 光标拨动球体：整体旋转，内部圆环仍按各自轨道自转 */
function renderSphere() {
  const el = sphereRef.value;
  if (!el) {
    return;
  }
  el.style.transform = `rotateX(${sphereTiltX.toFixed(2)}deg) rotateY(${sphereTiltY.toFixed(2)}deg)`;
}

function sphereDecay() {
  if (!sphereHovering) {
    sphereTiltX *= 0.9;
    sphereTiltY *= 0.9;
    if (Math.abs(sphereTiltX) < 0.05 && Math.abs(sphereTiltY) < 0.05) {
      sphereTiltX = 0;
      sphereTiltY = 0;
      renderSphere();
      sphereRaf = 0;
      return;
    }
    renderSphere();
  }
  sphereRaf = requestAnimationFrame(sphereDecay);
}

function startSphereLoop() {
  if (!sphereRaf) {
    sphereRaf = requestAnimationFrame(sphereDecay);
  }
}

function onBallEnter() {
  sphereHovering = true;
}

function onBallMove(e: PointerEvent) {
  if (!sphereHovering) {
    return;
  }
  const el = e.currentTarget as HTMLElement | null;
  if (!el) {
    return;
  }
  const rect = el.getBoundingClientRect();
  const dx = e.clientX - (rect.left + rect.width / 2);
  const dy = e.clientY - (rect.top + rect.height / 2);
  sphereTiltY = clamp(dx * 0.4, -18, 18);
  sphereTiltX = clamp(-dy * 0.4, -18, 18);
  renderSphere();
}

function onBallLeave() {
  sphereHovering = false;
  startSphereLoop();
}

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), Math.max(min, max));
}

function panelWidth() {
  return Math.min(PANEL_WIDTH, window.innerWidth - 16);
}

function panelHeight() {
  return Math.min(PANEL_HEIGHT, window.innerHeight - 24);
}

function loadPosition(key: string, fallback: () => { x: number; y: number }) {
  try {
    const raw = localStorage.getItem(key);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (typeof parsed.x === "number" && typeof parsed.y === "number") {
        return {
          x: clamp(parsed.x, 8, window.innerWidth - BUBBLE_SIZE - 8),
          y: clamp(parsed.y, 8, window.innerHeight - BUBBLE_SIZE - 8),
        };
      }
    }
  } catch {
    /* ignore */
  }
  return fallback();
}

function savePosition(key: string, pos: { x: number; y: number }) {
  localStorage.setItem(key, JSON.stringify(pos));
}

// ---- 拖动 ----
let dragTarget: "bubble" | "panel" | null = null;
let dragStartX = 0;
let dragStartY = 0;
let dragOriginX = 0;
let dragOriginY = 0;
let dragMoved = false;

function startDrag(event: PointerEvent, target: "bubble" | "panel") {
  if (event.button !== undefined && event.button !== 0) return;
  dragTarget = target;
  dragMoved = false;
  dragStartX = event.clientX;
  dragStartY = event.clientY;
  const pos = target === "bubble" ? bubblePos : panelPos;
  dragOriginX = pos.x;
  dragOriginY = pos.y;
  window.addEventListener("pointermove", onDragMove);
  window.addEventListener("pointerup", onDragEnd);
}

function onDragMove(event: PointerEvent) {
  if (!dragTarget) return;
  const dx = event.clientX - dragStartX;
  const dy = event.clientY - dragStartY;
  if (Math.abs(dx) + Math.abs(dy) > 4) dragMoved = true;
  const isBubble = dragTarget === "bubble";
  const pos = isBubble ? bubblePos : panelPos;
  const width = isBubble ? BUBBLE_SIZE : panelWidth();
  const height = isBubble ? BUBBLE_SIZE : panelHeight();
  pos.x = clamp(dragOriginX + dx, 8, window.innerWidth - width - 8);
  pos.y = clamp(dragOriginY + dy, 8, window.innerHeight - height - 8);
}

function onDragEnd() {
  if (dragTarget === "bubble") {
    savePosition("ai-bubble-pos", bubblePos);
    if (!dragMoved) togglePanel();
  } else if (dragTarget === "panel") {
    savePosition("ai-panel-pos", panelPos);
  }
  dragTarget = null;
  window.removeEventListener("pointermove", onDragMove);
  window.removeEventListener("pointerup", onDragEnd);
}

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

// ---- 会话 ----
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
      messages.value = (res.data.data?.list || []).map((m: any) => ({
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

// ---- 问答 ----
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

  try {
    const response = await fetch("/api/ai-server/ai/chat", {
      method: "POST",
      credentials: "include",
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
  } catch (error: any) {
    if (!pending.content) pending.content = "服务暂时不可用，请稍后再试。";
    ElMessage.error(error?.message || "请求失败");
  } finally {
    pending.pending = false;
    streaming.value = false;
    await loadConversations();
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
  let data: any = null;
  try {
    data = JSON.parse(payload);
  } catch {
    return;
  }
  if (event === "meta") {
    conversationId.value = data.conversationId ?? conversationId.value;
    loadConversations();
    return;
  }
  if (event === "delta") {
    pending.content += data.content || "";
    scrollToBottom();
    return;
  }
  if (event === "chart") {
    if (!pending.charts) {
      pending.charts = [];
    }
    pending.charts.push(data as ChartData);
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
      : data.message || "AI 服务异常";
  }
}

function scrollToBottom() {
  nextTick(() => scrollRef.value?.setScrollTop(Number.MAX_SAFE_INTEGER));
}

const CHART_COLORS = ["#6366f1", "#f97316", "#10b981", "#0ea5e9"];

function chartColor(index: number) {
  return CHART_COLORS[index % CHART_COLORS.length];
}

/** 每组按该指标两人最高值归一，柱高只表达相对差距，数值标签保持真实值 */
function chartPct(chart: ChartData, index: number, value: number) {
  const max = Math.max(1, ...chart.series.map((series) => Number(series.data?.[index]) || 0));
  return Math.min(100, Math.max(4, ((Number(value) || 0) / max) * 100));
}

function formatChartValue(value: number) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? String(num) : num.toFixed(1);
}

/** 先转义 HTML，再渲染少量安全的 Markdown（粗体/标题），避免 XSS */
function renderContent(text: string) {
  const escaped = text
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
  return escaped
    .replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>")
    .replace(/^#{1,4}\s*(.+)$/gm, '<div class="md-heading">$1</div>');
}

function onResize() {
  bubblePos.x = clamp(bubblePos.x, 8, window.innerWidth - BUBBLE_SIZE - 8);
  bubblePos.y = clamp(bubblePos.y, 8, window.innerHeight - BUBBLE_SIZE - 8);
  panelPos.x = clamp(panelPos.x, 8, window.innerWidth - panelWidth() - 8);
  panelPos.y = clamp(panelPos.y, 8, window.innerHeight - panelHeight() - 8);
}

onMounted(() => {
  window.addEventListener("resize", onResize);
  onResize();
  if (loggedIn.value) loadConversations();
});

onBeforeUnmount(() => {
  window.removeEventListener("resize", onResize);
  if (sphereRaf) cancelAnimationFrame(sphereRaf);
  window.removeEventListener("pointermove", onDragMove);
  window.removeEventListener("pointerup", onDragEnd);
});
</script>

<style scoped>
.ai-bubble {
  position: fixed;
  /* 低于 Element Plus 弹层（2000+），确保确认框/登录弹窗不被面板遮挡 */
  z-index: 1210;
  width: 56px;
  height: 56px;
  border: 1px solid rgba(129, 140, 248, 0.55);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #e0f2fe;
  cursor: grab;
  isolation: isolate;
  background: radial-gradient(circle at 32% 28%, #312e81 0%, #0b1020 72%);
  box-shadow: 0 10px 28px rgba(49, 46, 129, 0.45), inset 0 0 18px rgba(56, 189, 248, 0.18);
  touch-action: none;
  overflow: visible;
}

.ai-bubble:active {
  cursor: grabbing;
}

.orb-ring {
  position: absolute;
  inset: -3px;
  border-radius: 50%;
  background: conic-gradient(from 0deg, #22d3ee, #6366f1, #a855f7, #22d3ee);
  filter: blur(7px);
  opacity: 0.5;
  z-index: -1;
  animation: orb-spin 6s linear infinite;
}

.ball-surface {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  overflow: hidden;
  background: radial-gradient(circle at 32% 28%, #312e81 0%, #0b1020 72%);
  box-shadow: inset -6px -8px 14px rgba(2, 6, 23, 0.6), inset 4px 5px 12px rgba(56, 189, 248, 0.12);
}

.ball-surface::after {
  content: "";
  position: absolute;
  inset: 0;
  border-radius: 50%;
  box-shadow: inset 0 0 0 1.2px rgba(103, 232, 249, 0.45);
  pointer-events: none;
}

/* 线框球：三条大圆环按不同轴自转，形成霓虹弧线交汇 */
.ball-sphere {
  position: absolute;
  inset: 6%;
  transform-style: preserve-3d;
  transition: transform 0.2s ease-out;
  animation: glow-breathe 2.8s ease-in-out infinite;
  will-change: transform;
}

/* 霓虹发光带呼吸感 */
@keyframes glow-breathe {
  0%,
  100% {
    filter: drop-shadow(0 0 2px rgba(192, 132, 252, 0.85))
      drop-shadow(0 0 6px rgba(99, 102, 241, 0.6))
      drop-shadow(0 0 10px rgba(56, 189, 248, 0.4));
  }
  50% {
    filter: drop-shadow(0 0 3px rgba(192, 132, 252, 1))
      drop-shadow(0 0 9px rgba(99, 102, 241, 0.85))
      drop-shadow(0 0 16px rgba(56, 189, 248, 0.65));
  }
}

.ball-ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  background: conic-gradient(from 0deg, #c084fc, #818cf8, #38bdf8, #a855f7, #c084fc);
  -webkit-mask: radial-gradient(farthest-side, transparent calc(100% - 1.7px), #000 calc(100% - 1.5px));
  mask: radial-gradient(farthest-side, transparent calc(100% - 1.7px), #000 calc(100% - 1.5px));
}

/* 线框球：4 条大圆弧各绕不同三维轴旋转，周期错开，
   观感依次出现斜向单带、十字交汇、上下对称的「8」字 */
.seam-system {
  position: absolute;
  inset: 0;
  transform-style: preserve-3d;
}

.ring-1 {
  animation: ring-spin-a 5.2s linear infinite;
}

.ring-2 {
  animation: ring-spin-b 6.8s linear infinite;
}

.ring-3 {
  animation: ring-spin-c 8.2s linear infinite;
}

.ring-4 {
  animation: ring-spin-d 7.4s linear infinite;
}

@keyframes ring-spin-a {
  from {
    transform: rotate3d(1, 1, 0, 0deg);
  }
  to {
    transform: rotate3d(1, 1, 0, 360deg);
  }
}

@keyframes ring-spin-b {
  from {
    transform: rotate3d(0, 1, 1, 25deg);
  }
  to {
    transform: rotate3d(0, 1, 1, 385deg);
  }
}

@keyframes ring-spin-c {
  from {
    transform: rotate3d(1, 0.5, 0.3, 80deg);
  }
  to {
    transform: rotate3d(1, 0.5, 0.3, 440deg);
  }
}

@keyframes ring-spin-d {
  from {
    transform: rotate3d(0.4, 1, 0.7, -60deg);
  }
  to {
    transform: rotate3d(0.4, 1, 0.7, 300deg);
  }
}

.bubble-dot {
  position: absolute;
  top: 5px;
  right: 5px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #67e8f9;
  box-shadow: 0 0 8px #22d3ee;
  animation: pulse 1.8s ease-in-out infinite;
}

@keyframes orb-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes pulse {
  50% {
    opacity: 0.35;
    transform: scale(0.82);
  }
}

.ai-panel {
  position: fixed;
  z-index: 1200;
  width: min(920px, calc(100vw - 16px));
  height: min(680px, calc(100vh - 24px));
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 16px;
  box-shadow: 0 22px 60px rgba(15, 23, 42, 0.32);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.ai-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  color: #e0e7ff;
  cursor: grab;
  touch-action: none;
  user-select: none;
  background:
    radial-gradient(circle at 12% -40%, rgba(56, 189, 248, 0.35), transparent 55%),
    linear-gradient(135deg, #1e1b4b, #0f172a);
}

.ai-head:active {
  cursor: grabbing;
}

.head-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 0.2px;
}

.head-orb {
  width: 22px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: #67e8f9;
  border: 1px solid rgba(103, 232, 249, 0.4);
  box-shadow: 0 0 10px rgba(34, 211, 238, 0.35);
}

.head-orb svg {
  width: 15px;
  height: 15px;
}

.head-live {
  margin-left: 6px;
  font-size: 10px;
  font-weight: 500;
  letter-spacing: 1px;
  color: #67e8f9;
  border: 1px solid rgba(103, 232, 249, 0.35);
  border-radius: 999px;
  padding: 1px 7px;
}

.head-actions :deep(.el-button) {
  color: #c7d2fe;
  margin-left: 2px;
}

.panel-body {
  flex: 1;
  min-height: 0;
  display: flex;
}

.ai-side {
  width: 210px;
  flex: none;
  display: flex;
  flex-direction: column;
  background: #f8fafc;
  border-right: 1px solid #eef0f3;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px 8px;
  font-size: 12px;
  color: #64748b;
  font-weight: 600;
  letter-spacing: 0.3px;
}

.side-count {
  font-size: 11px;
  color: #94a3b8;
  background: #eef2f7;
  border-radius: 999px;
  padding: 0 7px;
}

.side-list {
  flex: 1;
  padding: 0 6px 8px;
}

.side-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  font-size: 13px;
  color: #374151;
}

.side-item:hover {
  background: #eef2f7;
}

.side-item.active {
  background: #e0e7ff;
  color: #3730a3;
  font-weight: 600;
}

.side-title {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.side-del {
  opacity: 0;
  color: #94a3b8;
}

.side-item:hover .side-del {
  opacity: 1;
}

.side-title.danger {
  color: #dc2626;
  font-weight: 600;
}

.side-ok {
  color: #dc2626;
  cursor: pointer;
}

.side-cancel {
  color: #94a3b8;
  cursor: pointer;
}

.ai-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.ai-scroll {
  flex: 1;
  padding: 14px 16px 6px;
  min-height: 0;
}

.msg-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.welcome {
  text-align: center;
  padding: 26px 4px;
}

.welcome-head {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  margin-bottom: 14px;
}

.welcome-title {
  margin: 0;
  font-size: 14px;
  color: #4b5563;
}

.refresh-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  transition: color 0.15s, background 0.15s, transform 0.3s;
}

.refresh-btn:hover {
  color: #4f46e5;
  background: #eef2ff;
  transform: rotate(180deg);
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  justify-content: center;
}

.chips button {
  border: 1px solid #e5e7eb;
  background: #f9fafb;
  color: #374151;
  border-radius: 999px;
  padding: 5px 11px;
  font-size: 12px;
  cursor: pointer;
}

.chips button:hover {
  border-color: #6366f1;
  color: #4338ca;
}

.msg {
  display: flex;
}

.msg.user {
  justify-content: flex-end;
}

.bubble {
  max-width: 82%;
  padding: 8px 12px;
  border-radius: 12px;
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg.user .bubble {
  background: linear-gradient(135deg, #6366f1, #4f46e5);
  color: #fff;
  border-bottom-right-radius: 4px;
}

.msg.assistant .bubble {
  background: #f3f4f6;
  color: #111827;
  border-bottom-left-radius: 4px;
}

.bubble :deep(strong) {
  font-weight: 600;
}

.bubble :deep(.md-heading) {
  font-weight: 600;
  margin: 3px 0;
}

.bubble.has-chart {
  max-width: 92%;
}

.thinking {
  color: #6b7280;
}

.ai-chart {
  margin-top: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid #e5e7eb;
  white-space: normal;
}

.ai-chart-head {
  font-size: 12px;
  font-weight: 700;
  color: #374151;
  margin-bottom: 6px;
}

.ai-chart-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 11px;
  color: #6b7280;
  margin-bottom: 6px;
}

.ai-chart-legend i {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 3px;
  margin-right: 4px;
}

.ai-chart-plot {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  padding: 6px 2px 0;
}

.ai-chart-group {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.ai-chart-bars {
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 5px;
  width: 100%;
  height: 110px;
  border-bottom: 1px solid #e5e7eb;
}

.ai-chart-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  height: 100%;
  gap: 2px;
}

.ai-chart-val {
  font-size: 9.5px;
  line-height: 1;
  color: #64748b;
}

.ai-chart-bar {
  width: 12px;
  min-height: 3px;
  border-radius: 3px 3px 0 0;
}

.ai-chart-cat {
  font-size: 11px;
  color: #6b7280;
  white-space: nowrap;
}

.caret {
  display: inline-block;
  width: 6px;
  height: 13px;
  margin-left: 2px;
  vertical-align: -2px;
  background: #6366f1;
  animation: blink 1s steps(2, start) infinite;
}

@keyframes blink {
  to {
    visibility: hidden;
  }
}

.ai-input {
  padding: 10px 14px 14px;
  border-top: 1px solid #eef0f3;
}

.composer {
  border: 1px solid #e5e7eb;
  border-radius: 12px;
  background: #fff;
  overflow: hidden;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.composer:focus-within {
  border-color: #a5b4fc;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.12);
}

.composer :deep(.el-textarea__inner),
.composer :deep(.el-textarea__inner:focus) {
  border: none;
  border-radius: 0;
  box-shadow: none;
  padding: 10px 12px;
  line-height: 1.6;
  background: transparent;
}

.composer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 8px;
  border-top: 1px solid #eef0f3;
  background: #fafbff;
}

.tool-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: none;
  border-radius: 8px;
  background: #eef2ff;
  color: #4f46e5;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.tool-btn:hover {
  background: #e0e7ff;
  color: #4338ca;
}

.send-btn {
  width: 32px;
  height: 28px;
  border: none;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 16px;
  cursor: pointer;
  background: linear-gradient(135deg, #6366f1, #4f46e5);
  box-shadow: 0 3px 10px rgba(79, 70, 229, 0.3);
  transition: filter 0.15s, opacity 0.15s;
}

.send-btn:hover:not(:disabled) {
  filter: brightness(1.12);
}

.send-btn:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.login-tip {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: #4b5563;
  font-size: 13px;
}

@media (max-width: 720px) {
  .ai-side {
    display: none;
  }
}

/* 技能市场 */
.skills-view {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.skills-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px 9px;
  border-bottom: 1px solid #eef0f3;
}

.skills-title {
  font-size: 14px;
  font-weight: 700;
  color: #1e293b;
}

.skills-sub {
  font-size: 11px;
  color: #94a3b8;
}

.skills-back {
  margin-left: auto;
  border: none;
  background: #eef2ff;
  color: #4338ca;
  font-size: 12px;
  border-radius: 999px;
  padding: 4px 12px;
  cursor: pointer;
}

.skills-scroll {
  flex: 1;
  min-height: 0;
  padding: 12px 14px;
}

.skill-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.skill-card {
  border: 1px solid #e5e7eb;
  border-radius: 12px;
  padding: 10px 12px;
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.skill-card:hover {
  border-color: #a5b4fc;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.12);
}

.skill-top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.skill-name {
  font-size: 13px;
  font-weight: 700;
  color: #111827;
}

.skill-cat {
  font-size: 10px;
  color: #4f46e5;
  background: #eef2ff;
  border-radius: 999px;
  padding: 1px 7px;
}

.skill-desc {
  margin: 0;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.5;
}

.skill-examples {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: auto;
}

.skill-examples button {
  text-align: left;
  border: none;
  background: #f8fafc;
  color: #4338ca;
  font-size: 12px;
  border-radius: 8px;
  padding: 4px 8px;
  cursor: pointer;
}

.skill-examples button:hover:not(:disabled) {
  background: #eef2ff;
}

.skill-switch {
  margin-left: auto;
}

.skill-card.disabled {
  opacity: 0.62;
}

.skill-examples button:disabled {
  cursor: not-allowed;
}
</style>
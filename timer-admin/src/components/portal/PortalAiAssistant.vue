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
                        @change="(val: unknown) => toggleSkill(skill, Boolean(val))"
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

                    <AiChartGroup
                      v-for="(chart, chi) in msg.charts || []"
                      :key="chi"
                      :chart="chart"
                    />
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
import AiChartGroup from "@/components/portal/AiChartGroup.vue";
import { useAssistantDrag } from "@/composables/portal/useAssistantDrag";
import { usePortalAiAssistant } from "@/composables/portal/usePortalAiAssistant";

const {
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
} = usePortalAiAssistant();

const {
  bubblePos,
  panelPos,
  sphereRef,
  startDrag,
  onBallEnter,
  onBallMove,
  onBallLeave,
} = useAssistantDrag({ onBubbleClick: togglePanel });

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
</script>

<style scoped src="./PortalAiAssistant.css"></style>
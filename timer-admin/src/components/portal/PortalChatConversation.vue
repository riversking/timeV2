<template>
      <!-- 会话详情 -->
      <section v-if="activeChat" class="chat-panel conv-view" :class="{ private: activeChat.type === 'private' }">
        <header v-if="isChatPage" class="page-conv-head">
          <button
            type="button"
            class="page-back-btn"
            title="返回聊天记录"
            @click="$emit('back')"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6" /></svg>
          </button>
          <div class="avatar page-conv-avatar" :class="avatarClass(activeChat.key)">
            <img v-if="activeChat.avatar" :src="activeChat.avatar" alt="" />
            <span v-else>{{ initial(activeChat.name) }}</span>
          </div>
          <div class="page-conv-meta">
            <span class="page-conv-name">{{ activeChat.name }}</span>
            <span class="page-conv-sub">
              {{ activeChat.type === "group" ? "群聊" : "私聊" }}
              <i :class="{ offline: !isConnected }"></i>{{ isConnected ? "已连接" : "连接中" }}
            </span>
          </div>
        </header>
        <div ref="messagesRef" class="conv-messages">
          <div v-if="historyLoading && messages.length === 0" class="conv-tip">加载消息中...</div>
          <div v-else-if="messages.length === 0" class="conv-tip">还没有消息，打个招呼吧 👋</div>
          <template v-for="item in conversationItems" :key="item.key">
            <div v-if="item.kind === 'sep'" class="day-sep">{{ item.label }}</div>
            <div v-else class="msg-row" :class="{ own: item.msg.own }">
              <div
                v-if="!item.msg.own"
                class="msg-avatar avatar"
                :class="avatarClass(item.msg.fromUserId || activeChat.key)"
              >
                <img v-if="avatarSrc(item.msg)" :src="avatarSrc(item.msg)" alt="" />
                <span v-else>{{ avatarLabel(item.msg) }}</span>
              </div>
              <div class="msg-wrap">
                <div
                  v-if="!item.msg.own && activeChat.type === 'group'"
                  class="msg-sender"
                >
                  {{ senderName(item.msg) }}
                </div>
                <div class="msg-bubble">
                  <div class="msg-content">{{ item.msg.content }}</div>
                </div>
                <div v-if="item.msg.time" class="msg-time">{{ item.msg.time }}</div>
              </div>
            </div>
          </template>
        </div>

        <div class="conv-input-row">
          <div class="conv-input-wrap">
            <input
              v-model="messageInput"
              class="conv-input"
              maxlength="1000"
              :placeholder="isConnected ? '输入消息...' : '聊天连接中...'"
              @keyup.enter="$emit('send')"
            />
            <button
              type="button"
              class="emoji-btn"
              title="表情"
              @click="showEmoji = !showEmoji"
            >☺</button>
            <div v-if="showEmoji" class="emoji-pop">
              <button
                v-for="e in EMOJIS"
                :key="e"
                type="button"
                class="emoji-cell"
                @click="$emit('insertEmoji', e)"
              >{{ e }}</button>
            </div>
          </div>
          <button
            type="button"
            class="send-btn"
            :disabled="!canSend"
            title="发送"
            @click="$emit('send')"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 2 11 13"/><path d="M22 2 15 22l-4-9-9-4z"/></svg>
          </button>
        </div>
      </section>
</template>

<script setup lang="ts">
import { avatarClass, initial } from "@/utils/portal/chatFormat";
import { EMOJIS } from "@/utils/portal/chatFormat";
import type { ActiveChat, ChatMessage, ConversationItem } from "@/types/portal/portalChatTypes";

const props = defineProps<{
  activeChat: ActiveChat;
  isChatPage: boolean;
  isConnected: boolean;
  historyLoading: boolean;
  messages: ChatMessage[];
  conversationItems: ConversationItem[];
  canSend: boolean;
  senderName: (msg: ChatMessage) => string;
  avatarSrc: (msg: ChatMessage) => string;
  avatarLabel: (msg: ChatMessage) => string;
}>();

const messageInput = defineModel<string>("messageInput", { required: true });
const showEmoji = defineModel<boolean>("showEmoji", { required: true });

const emit = defineEmits<{
  back: [];
  send: [];
  insertEmoji: [emoji: string];
}>();
</script>

<style scoped src="./PortalChatConversation.css"></style>

<template>
      <!-- 聊天记录列表 -->
      <section v-if="isChatPage || !activeChat" class="chat-panel list-view">
        <div class="list-toolbar">
          <button
            type="button"
            class="toolbar-icon-btn new-chat-btn"
            title="发起聊天"
            @click="$emit('openNewChat')"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
              <path d="M12 8.2v6.6M8.7 11.5h6.6" />
            </svg>
          </button>
          <span class="list-title">聊天记录</span>
          <div class="chat-filter-wrap">
            <select
              v-model="chatFilter"
              class="chat-filter"
              aria-label="聊天分类"
            >
              <option value="all">全部</option>
              <option value="unread">未读</option>
              <option value="read">已读</option>
              <option value="group">群组</option>
              <option value="private">个人</option>
            </select>
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
              <path d="m6 9 6 6 6-6" />
            </svg>
          </div>
          <span class="toolbar-spacer"></span>
          <button
            type="button"
            class="toolbar-icon-btn popout-btn"
            :title="isChatPage ? '收起聊天浮窗' : '打开聊天页面'"
            @click="$emit('toggleChatPage')"
          >
            <svg v-if="!isChatPage" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M9 3H3v6M15 21h6v-6M3 3l7 7M21 21l-7-7" />
            </svg>
          </button>
        </div>

        <div class="panel-search-row">
          <div class="panel-search">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
            </svg>
            <input
              v-model="keyword"
              type="text"
              placeholder="搜索聊天记录"
            />
            <button
              v-if="keyword"
              type="button"
              class="search-clear"
              title="清空搜索"
              @click="keyword = ''"
            >×</button>
          </div>
        </div>

        <div class="panel-scroll">
          <div class="section-head">
            <span class="label">聊天记录 <em>{{ filteredRecentChats.length }}</em></span>
            <div class="head-actions">
              <button
                v-if="recentConversations.length"
                type="button"
                class="text-btn"
                @click="$emit('markAllRead')"
              >全部已读</button>
            </div>
          </div>
          <div v-if="!recentConversations.length" class="list-empty chat-empty">
            <span class="chat-empty-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
              </svg>
            </span>
            <span>暂无聊天记录</span>
            <button type="button" class="empty-action" @click="$emit('openNewChat')">发起聊天</button>
          </div>
          <div
            v-for="conv in filteredRecentChats"
            :key="conv.key"
            class="chat-row recent-row"
            :class="{ active: activeChat?.key === conv.key }"
            @click="$emit('openRecentChat', conv)"
            @contextmenu.prevent="$emit('openContextMenu', $event, conv)"
          >
            <div
              class="avatar"
              :class="[avatarClass(conv.key), conv.type === 'group' ? 'group-avatar' : '']"
            >
              <img v-if="conv.avatar" :src="conv.avatar" alt="" />
              <span v-else>{{ initial(conv.name) }}</span>
            </div>
            <div class="row-main">
              <div class="row-top">
                <span class="row-name-wrap">
                  <span class="row-name">{{ conv.name }}</span>
                  <span class="type-tag" :class="conv.type">
                    {{ conv.type === "group" ? "群组" : "私聊" }}
                  </span>
                </span>
                <span class="row-time">{{ conv.time }}</span>
              </div>
              <div class="row-bottom">
                <span class="row-msg">{{ conv.lastMessage }}</span>
                <span v-if="conv.unread" class="unread">
                  {{ conv.unread > 99 ? "99+" : conv.unread }}
                </span>
              </div>
            </div>
          </div>
          <div
            v-if="recentConversations.length && !filteredRecentChats.length"
            class="list-empty"
          >
            未找到匹配的聊天记录
          </div>
        </div>
      </section>
      <section v-if="isChatPage && !activeChat" class="chat-panel page-empty">
        <span class="chat-empty-icon">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
          </svg>
        </span>
        <span>从左侧选择一条聊天记录开始聊天</span>
      </section>
</template>

<script setup lang="ts">
import { avatarClass, initial } from "@/utils/portal/chatFormat";
import type { ChatFilter } from "@/utils/portal/chatFilter";
import type { ActiveChat, RecentConversation } from "@/types/portal/portalChatTypes";

const props = defineProps<{
  isChatPage: boolean;
  recentConversations: RecentConversation[];
  filteredRecentChats: RecentConversation[];
  activeChat: ActiveChat | null;
}>();

const keyword = defineModel<string>("keyword", { required: true });
const chatFilter = defineModel<ChatFilter>("chatFilter", { required: true });

const emit = defineEmits<{
  openNewChat: [];
  toggleChatPage: [];
  markAllRead: [];
  openRecentChat: [conv: RecentConversation];
  openContextMenu: [event: MouseEvent, conv: RecentConversation];
}>();
</script>

<style scoped src="./PortalChatList.css"></style>

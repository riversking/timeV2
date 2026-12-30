<template>
  <div class="portal-chat" :class="{ 'is-dragging': isDragging }">
    <div
      class="chat-drawer"
      :class="{ open: isOpen, dragging: isDragging, chatting: !!activeChat }"
      :style="{ height: fullHeight + 'px', width: drawerWidth + 'px', transform: `translateY(${drawerTranslate}px)` }"
    >
      <!-- 顶部一体上拉按钮条：按钮在最上方，带着下方消息面板滑出 -->
      <div class="chat-pull" @pointerdown="onPullPointerDown">
        <button
          v-if="activeChat"
          type="button"
          class="pull-back"
          title="返回列表"
          @pointerdown.stop
          @click.stop="backToList"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6" /></svg>
        </button>
        <span v-if="activeChat" class="avatar pull-avatar" :class="avatarClass(activeChat.key)">
          <img v-if="activeChat.avatar" :src="activeChat.avatar" alt="" />
          <span v-else>{{ initial(activeChat.name) }}</span>
        </span>
        <span v-else class="pull-icon">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round">
            <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z"/>
          </svg>
        </span>
        <template v-if="activeChat">
          <div class="pull-conv-title">
            <span class="pull-title">{{ activeChat.name }}</span>
            <span class="pull-online">
              {{ activeChat.type === "group" ? "群聊" : "私聊" }}
              <i :class="{ offline: !isConnected }"></i>{{ isConnected ? "已连接" : "连接中" }}
            </span>
          </div>
        </template>
        <template v-else>
          <span class="pull-title">消息</span>
          <span v-if="isClientLoggedIn" class="pull-online">
            <i :class="{ offline: !isConnected }"></i>
            {{ isConnected ? "实时在线" : "连接中" }}
          </span>
          <span v-else class="pull-online">登录后聊天</span>
        </template>
        <span class="pull-spacer"></span>
        <span v-if="totalUnread > 0" class="pull-badge">
          {{ totalUnread > 99 ? "99+" : totalUnread }}
        </span>
        <span class="pull-arrow" :class="{ down: isOpen }">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
            <path d="m6 15 6-6 6 6" />
          </svg>
        </span>
      </div>

      <!-- 会话详情 -->
      <section v-if="activeChat" class="chat-panel conv-view" :class="{ private: activeChat.type === 'private' }">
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
                <img v-if="msgAvatarSrc(item.msg)" :src="msgAvatarSrc(item.msg)" alt="" />
                <span v-else>{{ msgAvatarLabel(item.msg) }}</span>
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
              @keyup.enter="sendMessage"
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
                @click="insertEmoji(e)"
              >{{ e }}</button>
            </div>
          </div>
          <button
            type="button"
            class="send-btn"
            :disabled="!canSend"
            title="发送"
            @click="sendMessage"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 2 11 13"/><path d="M22 2 15 22l-4-9-9-4z"/></svg>
          </button>
        </div>
      </section>

      <!-- 消息列表视角 -->
      <section v-else class="chat-panel list-view">
        <div class="panel-search">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.5-3.5" />
          </svg>
          <input
            v-model="keyword"
            type="text"
            :placeholder="activeNav === 'chats' ? '搜索聊天记录 / 好友 / 群组' : '搜索通讯录 / 好友 / 群组'"
          />
        </div>

        <div class="panel-scroll">
          <!-- 最近聊天 -->
          <template v-if="activeNav === 'chats'">
            <div class="section-head">
              <span class="label">最近聊天 <em>{{ filteredRecentChats.length }}</em></span>
              <div class="head-actions">
                <button type="button" class="text-btn" @click="markAllRead">全部已读</button>
              </div>
            </div>
            <div v-if="!recentConversations.length" class="list-empty">暂无聊天记录</div>
            <div
              v-for="conv in filteredRecentChats"
              :key="conv.key"
              class="chat-row recent-row"
              @click="openRecentChat(conv)"
              @contextmenu.prevent="openContextMenu($event, conv)"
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
                      {{ conv.type === "group" ? "群组" : "好友" }}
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
          </template>

          <!-- 通讯录 -->
          <template v-else>
            <div class="section-group">
              <div class="section-head collapsible-head" @click="friendsCollapsed = !friendsCollapsed">
                <span class="label">
                  <span class="chev" :class="{ collapsed: friendsCollapsed }">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6" /></svg>
                  </span>
                  好友 <em>{{ friendCount }}</em>
                </span>
              </div>
              <div v-show="!friendsCollapsed" class="section-body">
                <div v-if="loadingFriends && !friends.length" class="list-empty">加载中...</div>
                <div v-else-if="friendsLoaded && !friends.length" class="list-empty">
                  暂无好友，去个人主页关注球迷吧
                </div>
                <div
                  v-for="friend in filteredFriends"
                  :key="friend.friendId"
                  class="chat-row"
                  @click="openFriendChat(friend)"
                >
                  <div class="avatar small" :class="avatarClass(friend.friendId)">
                    <img v-if="friend.friendAvatar" :src="friend.friendAvatar" alt="" />
                    <span v-else>{{ initial(friend.friendName) }}</span>
                  </div>
                  <div class="row-main">
                    <div class="row-top">
                      <span class="row-name">{{ friend.friendName || "未知用户" }}</span>
                    </div>
                    <div class="row-bottom">
                      <span class="row-msg">
                        {{ friend.remark ? `备注：${friend.remark}` : "好友 · 点击开始聊天" }}
                      </span>
                      <span v-if="unreadOf(friend.friendId)" class="unread">
                        {{ unreadOf(friend.friendId) > 99 ? "99+" : unreadOf(friend.friendId) }}
                      </span>
                    </div>
                  </div>
                </div>
                <div v-if="friends.length && !filteredFriends.length" class="list-empty">
                  未找到匹配的好友
                </div>
              </div>
            </div>

            <div class="divider"></div>

            <div class="section-group">
              <div class="section-head collapsible-head" @click="groupsCollapsed = !groupsCollapsed">
                <span class="label">
                  <span class="chev" :class="{ collapsed: groupsCollapsed }">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6" /></svg>
                  </span>
                  群组 <em>{{ groupCount }}</em>
                </span>
                <div class="head-actions">
                  <button type="button" class="tiny-btn" @click.stop="openCreateGroupModal">＋ 创建群组</button>
                </div>
              </div>
              <div v-show="!groupsCollapsed" class="section-body">
                <div v-if="loadingGroups && !groups.length" class="list-empty">加载中...</div>
                <div v-else-if="groupsLoaded && !groups.length" class="list-empty">暂无群组</div>
                <div
                  v-for="group in filteredGroups"
                  :key="String(group.groupId)"
                  class="chat-row"
                  @click="openGroupChat(group)"
                >
                  <div class="avatar group-avatar small" :class="avatarClass('g' + group.groupId)">
                    <img v-if="group.groupAvatar" :src="group.groupAvatar" alt="" />
                    <span v-else>{{ initial(group.groupName) }}</span>
                  </div>
                  <div class="row-main">
                    <div class="row-top">
                      <span class="row-name">{{ group.groupName || "未命名群组" }}</span>
                      <span class="row-time">{{ lastTimes[groupKey(group)] || "" }}</span>
                    </div>
                    <div class="row-bottom">
                      <span class="row-msg">
                        群聊 · {{ group.announcement || group.groupDesc || "点击进入群聊" }}
                      </span>
                      <span v-if="unreadOf(groupKey(group))" class="unread">
                        {{ unreadOf(groupKey(group)) > 99 ? "99+" : unreadOf(groupKey(group)) }}
                      </span>
                    </div>
                  </div>
                </div>
                <div v-if="groups.length && !filteredGroups.length" class="list-empty">
                  未找到匹配的群组
                </div>
              </div>
            </div>
          </template>
        </div>

        <nav class="bottom-nav" aria-label="消息分类">
          <button
            type="button"
            class="bnav-item"
            :class="{ active: activeNav === 'chats' }"
            @click="setActiveNav('chats')"
          >
            <span class="bnav-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round">
                <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
              </svg>
              <span v-if="totalUnread > 0" class="bnav-badge">
                {{ totalUnread > 99 ? "99+" : totalUnread }}
              </span>
            </span>
            <span>最近聊天</span>
          </button>
          <button
            type="button"
            class="bnav-item"
            :class="{ active: activeNav === 'contacts' }"
            @click="setActiveNav('contacts')"
          >
            <span class="bnav-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="9" cy="8" r="3.2" />
                <path d="M3.5 19c.6-3.2 2.7-5 5.5-5s4.9 1.8 5.5 5" />
                <circle cx="17.5" cy="9" r="2.4" />
                <path d="M16 14c2.3.2 4 1.7 4.5 4.2" />
              </svg>
            </span>
            <span>通讯录</span>
          </button>
        </nav>
      </section>
    </div>

    <!-- 最近聊天右键菜单 -->
    <div
      v-if="contextMenu"
      class="ctx-mask"
      @click="closeContextMenu"
      @contextmenu.prevent="closeContextMenu"
    ></div>
    <div
      v-if="contextMenu"
      class="ctx-menu"
      :style="{ left: contextMenu.x + 'px', top: contextMenu.y + 'px' }"
    >
      <button
        type="button"
        class="ctx-item"
        @click="deleteChatRecord(contextMenu.conv)"
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 6h18" />
          <path d="M8 6V4h8v2" />
          <path d="M19 6l-1 14H6L5 6" />
          <path d="M10 11v6M14 11v6" />
        </svg>
        删除聊天记录
      </button>
    </div>

    <!-- 创建群组弹窗 -->
    <div v-if="showCreateGroup" class="pc-modal-mask" @click.self="closeCreateGroupModal">
      <div class="pc-modal">
        <header class="pc-modal-head">
          <span>创建群组</span>
          <button type="button" class="modal-close" @click="closeCreateGroupModal">×</button>
        </header>
        <div class="pc-modal-body">
          <div class="modal-field-label">群名称</div>
          <input
            v-model="groupNameInput"
            class="modal-input"
            type="text"
            maxlength="50"
            placeholder="请输入群名称"
            @keyup.enter="submitCreateGroup"
          />
          <div class="modal-field-label">
            选择好友
            <span class="select-count">已选 {{ selectedGroupIds.length }} 人</span>
          </div>
          <div v-if="!friends.length" class="list-empty">暂无好友可选，请先添加好友</div>
          <div v-else class="modal-friend-list">
            <div
              v-for="friend in friends"
              :key="friend.friendId"
              class="modal-friend-row"
              :class="{ selected: selectedGroupIds.includes(friend.friendId) }"
              @click="toggleGroupFriend(friend.friendId)"
            >
              <span class="fake-checkbox" :class="{ checked: selectedGroupIds.includes(friend.friendId) }">✓</span>
              <div class="avatar modal-friend-avatar" :class="avatarClass(friend.friendId)">
                <img v-if="friend.friendAvatar" :src="friend.friendAvatar" alt="" />
                <span v-else>{{ initial(friend.friendName) }}</span>
              </div>
              <span class="modal-friend-name">{{ friend.friendName || "未知用户" }}</span>
            </div>
          </div>
        </div>
        <footer class="pc-modal-foot modal-foot-actions">
          <button type="button" class="modal-cancel" @click="closeCreateGroupModal">取消</button>
          <button
            type="button"
            class="modal-primary"
            :disabled="!groupNameInput.trim() || !selectedGroupIds.length || creatingGroup"
            @click="submitCreateGroup"
          >
            {{ creatingGroup ? "创建中..." : "创建群组" }}
          </button>
        </footer>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";
import { ElMessage, ElMessageBox, ElNotification } from "element-plus";
import useWebSocket from "@/composables/useWebSocket";
import { useClientAuth } from "@/composables/useClientAuth";
import { getMySocial, getPortalProfile } from "@/api/portal";
import {
  clearPortalChatHistory,
  createPortalTicket,
  getPortalChatHistory,
  getPortalGroupMembers,
  getPortalMyGroups,
  type PortalChatHistoryItem,
  type PortalFriend,
  type PortalGroup,
  type PortalGroupMember,
} from "@/api/portalIm";

interface ChatMessage {
  id: string;
  own: boolean;
  content: string;
  fromUserId?: string;
  time?: string;
  timestamp?: number;
}

interface ActiveChat {
  key: string;
  type: "private" | "group";
  id: string;
  name: string;
  avatar?: string;
}



interface RecentConversation {
  key: string;
  type: "private" | "group";
  id: string;
  name: string;
  avatar?: string;
  lastMessage: string;
  time: string;
  timestamp: number;
  unread: number;
}

const PULL_HEIGHT = 46;
const PANEL_MAX_HEIGHT = 642;
const CHAT_PANEL_MAX_HEIGHT = 734;
const LIST_WIDTH = 392;
const CHAT_WIDTH = 620;
const WS_URL = "/websocket/im-server/ws";
const AVATAR_CLASSES = ["a1", "a2", "a3", "a4", "a5", "a6"];

const { isClientLoggedIn, openLoginDialog } = useClientAuth();
const {
  messages: wsMessages,
  isConnected,
  send: sendWsMessage,
  close: closeWsConnection,
  connect: connectWs,
} = useWebSocket(WS_URL, createPortalTicket);

const viewportHeight = ref(window.innerHeight);
const fullHeight = computed(() =>
  Math.min(
    PULL_HEIGHT + (activeChat.value ? CHAT_PANEL_MAX_HEIGHT : PANEL_MAX_HEIGHT),
    Math.max(240, viewportHeight.value - 40),
  ),
);
const drawerWidth = computed(() =>
  Math.min(activeChat.value ? CHAT_WIDTH : LIST_WIDTH, window.innerWidth - 24),
);
const panelHeight = computed(() => fullHeight.value - PULL_HEIGHT);
const drawerHeight = ref(PULL_HEIGHT);
const drawerTranslate = computed(() =>
  Math.max(0, fullHeight.value - drawerHeight.value),
);
const isOpen = computed(() => drawerHeight.value > PULL_HEIGHT + 4);
const isDragging = ref(false);

const activeNav = ref<"chats" | "contacts">("chats");
const friendsCollapsed = ref(false);
const groupsCollapsed = ref(false);
const keyword = ref("");
const friends = ref<PortalFriend[]>([]);
const groups = ref<PortalGroup[]>([]);
const loadingFriends = ref(false);
const loadingGroups = ref(false);
const friendsLoaded = ref(false);
const groupsLoaded = ref(false);
const currentUserId = ref("");
const activeChat = ref<ActiveChat | null>(null);
const messages = ref<ChatMessage[]>([]);
const messageInput = ref("");
const historyLoading = ref(false);
const unreadCounts = ref<Record<string, number>>({});
const lastMessages = ref<Record<string, string>>({});
const lastTimes = ref<Record<string, string>>({});
const lastMessageAt = ref<Record<string, number>>({});
let prefetchingRecent = false;
const groupMemberNames = reactive<Record<string, string>>({});
const groupMemberAvatars = reactive<Record<string, string>>({});
const showCreateGroup = ref(false);
const groupNameInput = ref("");
const selectedGroupIds = ref<string[]>([]);
const creatingGroup = ref(false);
const contextMenu = ref<{
  x: number;
  y: number;
  conv: RecentConversation;
} | null>(null);
const messageCache = new Map<string, ChatMessage[]>();
const pendingMsgIds = new Set<string>();
const messagesRef = ref<HTMLDivElement | null>(null);

let initialized = false;
let socialEventSource: EventSource | null = null;
let msgSeq = 0;
let processedWsCount = 0;
let dragStartY = 0;
let dragStartHeight = PULL_HEIGHT;
let dragMoved = false;

const initial = (name?: string) => {
  const text = (name || "?").trim();
  return text ? text.charAt(0).toUpperCase() : "?";
};

const avatarClass = (seed: string) => {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) >>> 0;
  }
  return AVATAR_CLASSES[hash % AVATAR_CLASSES.length];
};

const groupKey = (group: PortalGroup) => `group:${group.groupId}`;

const unreadOf = (key: string) => unreadCounts.value[key] || 0;

const addUnread = (key: string) => {
  unreadCounts.value = {
    ...unreadCounts.value,
    [key]: (unreadCounts.value[key] || 0) + 1,
  };
};

const clearUnread = (key: string) => {
  if (!unreadCounts.value[key]) return;
  const next = { ...unreadCounts.value };
  delete next[key];
  unreadCounts.value = next;
};

const markAllRead = () => {
  unreadCounts.value = {};
};

const setLastMessage = (
  key: string,
  content: string,
  time?: string,
  timestamp?: number,
) => {
  if (content) {
    lastMessages.value = { ...lastMessages.value, [key]: content };
  }
  if (time) {
    lastTimes.value = { ...lastTimes.value, [key]: time };
  }
  if (timestamp !== undefined && timestamp > 0) {
    lastMessageAt.value = { ...lastMessageAt.value, [key]: timestamp };
  }
};

const parseTimestamp = (value?: string | number) => {
  if (value === undefined || value === null || value === "") return 0;
  const date =
    typeof value === "number"
      ? new Date(value)
      : new Date(String(value).replace(" ", "T"));
  return Number.isNaN(date.getTime()) ? 0 : date.getTime();
};

const formatTime = (value?: string | number) => {
  if (value === undefined || value === null || value === "") return "";
  const date =
    typeof value === "number"
      ? new Date(value)
      : new Date(String(value).replace(" ", "T"));
  if (Number.isNaN(date.getTime())) return "";
  return `${String(date.getHours()).padStart(2, "0")}:${String(date.getMinutes()).padStart(2, "0")}`;
};

const filteredFriends = computed(() => {
  const q = keyword.value.trim().toLowerCase();
  if (!q) return friends.value;
  return friends.value.filter((friend) =>
    [friend.friendName, friend.remark, friend.friendId].some((value) =>
      (value || "").toLowerCase().includes(q),
    ),
  );
});

const filteredGroups = computed(() => {
  const q = keyword.value.trim().toLowerCase();
  if (!q) return groups.value;
  return groups.value.filter((group) =>
    [group.groupName, group.groupDesc, group.announcement, String(group.groupId)].some((value) =>
      (value || "").toLowerCase().includes(q),
    ),
  );
});

const recentConversations = computed<RecentConversation[]>(() => {
  const items: RecentConversation[] = [];
  for (const [key, lastMessage] of Object.entries(lastMessages.value)) {
    const timestamp = lastMessageAt.value[key] || 0;
    if (key.startsWith("group:")) {
      const groupId = key.slice(6);
      const group = groups.value.find((item) => String(item.groupId) === groupId);
      if (!group) continue;
      items.push({
        key,
        type: "group",
        id: groupId,
        name: group.groupName || "群聊",
        avatar: group.groupAvatar,
        lastMessage,
        time: lastTimes.value[key] || "",
        timestamp,
        unread: unreadOf(key),
      });
    } else {
      const friend = friends.value.find((item) => item.friendId === key);
      if (!friend) continue;
      items.push({
        key,
        type: "private",
        id: friend.friendId,
        name: friend.friendName || "未知用户",
        avatar: friend.friendAvatar,
        lastMessage,
        time: lastTimes.value[key] || "",
        timestamp,
        unread: unreadOf(key),
      });
    }
  }
  return items.sort((a, b) => b.timestamp - a.timestamp);
});

const filteredRecentChats = computed(() => {
  const q = keyword.value.trim().toLowerCase();
  if (!q) return recentConversations.value;
  return recentConversations.value.filter((conv) =>
    [conv.name, conv.lastMessage].some((value) =>
      (value || "").toLowerCase().includes(q),
    ),
  );
});

const friendCount = computed(() => friends.value.length);
const groupCount = computed(() => groups.value.length);
const totalUnread = computed(() =>
  Object.values(unreadCounts.value).reduce((sum, value) => sum + (value || 0), 0),
);
const canSend = computed(() => isConnected.value && !!messageInput.value.trim() && !!activeChat.value);

const scrollToBottom = () => {
  nextTick(() => {
    if (messagesRef.value) {
      messagesRef.value.scrollTop = messagesRef.value.scrollHeight;
    }
  });
};

const loadProfile = () => {
  getPortalProfile()
    .then((res: any) => {
      if (res?.code === 200 && res.data?.portalUserId) {
        currentUserId.value = res.data.portalUserId;
      }
    })
    .catch(() => undefined);
};

const mapFollowingUsers = (list: any[]): PortalFriend[] =>
  list
    .filter((item: any) => item?.userId)
    .map((item: any) => ({
      friendId: String(item.userId),
      friendName: item.userName || "未知用户",
      friendAvatar: "",
      remark: "",
    }));

const loadFollowingPage = (
  page: number,
  collected: PortalFriend[],
): Promise<PortalFriend[]> =>
  getMySocial({
    followingPage: page,
    followingPageSize: 100,
    followerPage: 1,
    followerPageSize: 1,
  }).then((res: any) => {
    if (res?.code !== 200) return collected;
    const list = Array.isArray(res.data?.following) ? res.data.following : [];
    const next = [...collected, ...mapFollowingUsers(list)];
    const total = Number(res.data?.followingTotal || next.length);
    if (list.length === 0 || next.length >= total) return next;
    return loadFollowingPage(page + 1, next);
  });

const loadFriends = () => {
  if (loadingFriends.value) return Promise.resolve();
  loadingFriends.value = true;
  return loadFollowingPage(1, [])
    .then((all) => {
      friends.value = all;
      friendsLoaded.value = true;
    })
    .catch(() => {
      friendsLoaded.value = true;
    })
    .finally(() => {
      loadingFriends.value = false;
    });
};

const loadGroups = () => {
  if (loadingGroups.value) return Promise.resolve();
  loadingGroups.value = true;
  return getPortalMyGroups()
    .then((res: any) => {
      if (res?.code === 200) {
        const list = res.data?.groups || [];
        const items = Array.isArray(list) ? list : [];
        groups.value = items
          .filter((item: any) => item?.groupId !== undefined && item?.groupId !== null)
          .map((item: any) => ({
            groupId: item.groupId,
            groupName: item.groupName || "未命名群组",
            groupAvatar: item.groupAvatar || item.avatar || "",
            groupDesc: item.groupDesc || item.description || "",
            announcement: item.announcement || "",
          }));
      }
      groupsLoaded.value = true;
    })
    .catch(() => {
      groupsLoaded.value = true;
    })
    .finally(() => {
      loadingGroups.value = false;
    });
};

const prefetchRecentChats = () => {
  if (prefetchingRecent) return;
  const targets: Array<{ key: string; type: "private" | "group"; id: string }> = [
    ...friends.value.map((friend) => ({
      key: friend.friendId,
      type: "private" as const,
      id: friend.friendId,
    })),
    ...groups.value.map((group) => ({
      key: groupKey(group),
      type: "group" as const,
      id: String(group.groupId),
    })),
  ];
  if (!targets.length) return;
  prefetchingRecent = true;
  Promise.allSettled(
    targets.map((target) =>
      getPortalChatHistory({
        chatType: target.type,
        targetId: target.id,
        pageSize: 1,
      })
        .then((res: any) => {
          if (res?.code !== 200) return;
          const list = res.data?.messages;
          if (!Array.isArray(list) || !list.length) return;
          const last = list[list.length - 1] as PortalChatHistoryItem;
          const timestamp = parseTimestamp(last.sentTime);
          if (timestamp > (lastMessageAt.value[target.key] || 0)) {
            setLastMessage(target.key, last.content || "", formatTime(last.sentTime), timestamp);
          }
        })
        .catch(() => undefined),
    ),
  ).finally(() => {
    prefetchingRecent = false;
  });
};

const refreshLists = () => {
  if (!isClientLoggedIn.value) return;
  Promise.allSettled([loadFriends(), loadGroups()]).then(prefetchRecentChats);
};

const teardown = () => {
  initialized = false;
  disconnectSocialSse();
  closeWsConnection();
  drawerHeight.value = PULL_HEIGHT;
  activeChat.value = null;
  messages.value = [];
  messageCache.clear();
  pendingMsgIds.clear();
  unreadCounts.value = {};
  lastMessages.value = {};
  lastTimes.value = {};
  lastMessageAt.value = {};
  activeNav.value = "chats";
  friendsCollapsed.value = false;
  groupsCollapsed.value = false;
  friends.value = [];
  groups.value = [];
  showCreateGroup.value = false;
  groupNameInput.value = "";
  selectedGroupIds.value = [];
  creatingGroup.value = false;
  contextMenu.value = null;
  friendsLoaded.value = false;
  groupsLoaded.value = false;
  loadingFriends.value = false;
  loadingGroups.value = false;
  currentUserId.value = "";
  Object.keys(groupMemberNames).forEach((key) => delete groupMemberNames[key]);
  Object.keys(groupMemberAvatars).forEach((key) => delete groupMemberAvatars[key]);
};

const disconnectSocialSse = () => {
  if (socialEventSource) {
    socialEventSource.close();
    socialEventSource = null;
  }
};

const connectSocialSse = () => {
  disconnectSocialSse();
  if (typeof EventSource === "undefined") return;
  const source = new EventSource("/api/moment-server/social/stream", { withCredentials: true });
  socialEventSource = source;
  source.onmessage = (event) => {
    try {
      const data = JSON.parse(event.data);
      if (data?.action === "social_changed") {
        window.dispatchEvent(new CustomEvent("portal-social-updated"));
      }
    } catch {
      /* 忽略非 JSON 事件 */
    }
  };
  source.onerror = () => {
    if (source.readyState === EventSource.CLOSED) {
      source.close();
      if (socialEventSource === source) socialEventSource = null;
    }
  };
};

const initChat = () => {
  if (initialized) return;
  initialized = true;
  processedWsCount = wsMessages.value.length;
  loadProfile();
  refreshLists();
  connectWs();
  connectSocialSse();
};

const onOpened = () => {
  refreshLists();
  if (activeChat.value) scrollToBottom();
};

const openDrawer = () => {
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  drawerHeight.value = fullHeight.value;
  onOpened();
};

const closeDrawer = () => {
  drawerHeight.value = PULL_HEIGHT;
};

const backToList = () => {
  activeChat.value = null;
  drawerHeight.value = fullHeight.value;
  keyword.value = "";
};

const onResize = () => {
  const opened = isOpen.value;
  viewportHeight.value = window.innerHeight;
  if (!isDragging.value) {
    drawerHeight.value = opened ? fullHeight.value : PULL_HEIGHT;
  }
};

const onPullPointerDown = (event: PointerEvent) => {
  if (event.button !== undefined && event.button !== 0) return;
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  isDragging.value = true;
  dragMoved = false;
  dragStartY = event.clientY;
  dragStartHeight = drawerHeight.value;
  (event.currentTarget as HTMLElement).setPointerCapture?.(event.pointerId);
  window.addEventListener("pointermove", onPullPointerMove);
  window.addEventListener("pointerup", onPullPointerUp);
  window.addEventListener("pointercancel", onPullPointerUp);
};

const detachPointerListeners = () => {
  window.removeEventListener("pointermove", onPullPointerMove);
  window.removeEventListener("pointerup", onPullPointerUp);
  window.removeEventListener("pointercancel", onPullPointerUp);
};

const onPullPointerMove = (event: PointerEvent) => {
  if (!isDragging.value) return;
  const delta = dragStartY - event.clientY;
  if (Math.abs(delta) > 8) dragMoved = true;
  drawerHeight.value = Math.max(
    PULL_HEIGHT,
    Math.min(fullHeight.value, dragStartHeight + delta),
  );
};

const onPullPointerUp = () => {
  if (!isDragging.value) return;
  isDragging.value = false;
  detachPointerListeners();
  if (!dragMoved) {
    if (isOpen.value) closeDrawer();
    else openDrawer();
    return;
  }
  const range = fullHeight.value - PULL_HEIGHT;
  const shouldOpen = range > 0 && drawerHeight.value - PULL_HEIGHT > range * 0.25;
  if (shouldOpen) {
    drawerHeight.value = fullHeight.value;
    onOpened();
  } else {
    drawerHeight.value = PULL_HEIGHT;
  }
};

const loadGroupMemberNames = (groupId: string) => {
  getPortalGroupMembers({
    groupId: Number(groupId),
    currentPage: 1,
    pageSize: 50,
  })
    .then((res: any) => {
      if (res?.code !== 200) return;
      const list: PortalGroupMember[] = Array.isArray(res.data?.groupMembers)
        ? res.data.groupMembers
        : [];
      list.forEach((member) => {
        if (member.userId) {
          groupMemberNames[member.userId] = member.username || member.userId;
          if (member.userAvatar) groupMemberAvatars[member.userId] = member.userAvatar;
        }
      });
    })
    .catch(() => undefined);
};

const loadHistory = (target: ActiveChat) => {
  historyLoading.value = true;
  getPortalChatHistory({
    chatType: target.type,
    targetId: target.id,
    pageSize: 30,
  })
    .then((res: any) => {
      if (activeChat.value?.key !== target.key) return;
      if (res?.code !== 200 || !Array.isArray(res.data?.messages)) return;
      const history: ChatMessage[] = (res.data.messages as PortalChatHistoryItem[]).map((item) => ({
        id: String(item.id),
        own: !!currentUserId.value && item.fromUserId === currentUserId.value,
        content: item.content || "",
        fromUserId: item.fromUserId || "",
        time: formatTime(item.sentTime),
        timestamp: parseTimestamp(item.sentTime),
      }));
      const cached = messageCache.get(target.key) || [];
      const serverOwnContents = new Set(
        history.filter((item) => item.own).map((item) => item.content),
      );
      const pendingLocal = cached
        .filter((item) => pendingMsgIds.has(item.id))
        .filter((item) => !item.own || !serverOwnContents.has(item.content));
      const merged = [...history, ...pendingLocal];
      messageCache.set(target.key, merged);
      messages.value = merged.slice();
      if (history.length > 0) {
        const last = res.data.messages[res.data.messages.length - 1] as PortalChatHistoryItem;
        setLastMessage(
          target.key,
          last.content || "",
          formatTime(last.sentTime),
          parseTimestamp(last.sentTime),
        );
      }
      scrollToBottom();
    })
    .catch(() => undefined)
    .finally(() => {
      historyLoading.value = false;
    });
};

const openConversation = (target: ActiveChat) => {
  activeChat.value = target;
  drawerHeight.value = fullHeight.value;
  clearUnread(target.key);
  keyword.value = "";
  messages.value = (messageCache.get(target.key) || []).slice();
  scrollToBottom();
  if (target.type === "group") loadGroupMemberNames(target.id);
  loadHistory(target);
};

const openFriendChat = (friend: PortalFriend) => {
  openConversation({
    key: friend.friendId,
    type: "private",
    id: friend.friendId,
    name: friend.friendName || "好友",
    avatar: friend.friendAvatar,
  });
};

const openGroupChat = (group: PortalGroup) => {
  openConversation({
    key: groupKey(group),
    type: "group",
    id: String(group.groupId),
    name: group.groupName || "群聊",
    avatar: group.groupAvatar,
  });
};

const openRecentChat = (conv: RecentConversation) => {
  if (conv.type === "group") {
    const group = groups.value.find((item) => String(item.groupId) === conv.id);
    if (group) openGroupChat(group);
    return;
  }
  const friend = friends.value.find((item) => item.friendId === conv.id);
  if (friend) openFriendChat(friend);
};

const setActiveNav = (nav: "chats" | "contacts") => {
  if (activeNav.value === nav) return;
  activeNav.value = nav;
  keyword.value = "";
};

const openContextMenu = (event: MouseEvent, conv: RecentConversation) => {
  const menuWidth = 172;
  const menuHeight = 48;
  contextMenu.value = {
    x: Math.max(8, Math.min(event.clientX, window.innerWidth - menuWidth - 8)),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - menuHeight - 8)),
    conv,
  };
};

const closeContextMenu = () => {
  contextMenu.value = null;
};

const removeConversationLocal = (key: string) => {
  messageCache.delete(key);
  pendingMsgIds.delete(key);
  clearUnread(key);
  const nextMessages = { ...lastMessages.value };
  delete nextMessages[key];
  lastMessages.value = nextMessages;
  const nextTimes = { ...lastTimes.value };
  delete nextTimes[key];
  lastTimes.value = nextTimes;
  const nextAt = { ...lastMessageAt.value };
  delete nextAt[key];
  lastMessageAt.value = nextAt;
  if (activeChat.value?.key === key) {
    activeChat.value = null;
    messages.value = [];
  }
};

const deleteChatRecord = (conv: RecentConversation) => {
  closeContextMenu();
  ElMessageBox.confirm(
    `确定删除与「${conv.name}」的聊天记录吗？删除后仅自己不可见，不影响对方。`,
    "删除聊天记录",
    {
      confirmButtonText: "删除",
      cancelButtonText: "取消",
      type: "warning",
    },
  )
    .then(() => {
      clearPortalChatHistory({ chatType: conv.type, targetId: conv.id })
        .then((res: any) => {
          if (res?.code !== 200) {
            ElMessage.error(res?.message || "删除聊天记录失败");
            return;
          }
          removeConversationLocal(conv.key);
          ElMessage.success("聊天记录已删除");
        })
        .catch(() => ElMessage.error("删除聊天记录失败"));
    })
    .catch(() => undefined);
};

const senderName = (msg: ChatMessage) => {
  if (!msg.fromUserId) return "群成员";
  return groupMemberNames[msg.fromUserId] || msg.fromUserId;
};

const msgAvatarSrc = (msg: ChatMessage) => {
  if (activeChat.value?.type === "private") return activeChat.value.avatar || "";
  return (msg.fromUserId && groupMemberAvatars[msg.fromUserId]) || "";
};

const msgAvatarLabel = (msg: ChatMessage) => {
  if (activeChat.value?.type === "private") return initial(activeChat.value.name);
  return initial(senderName(msg));
};

const dayLabel = (ts?: number) => {
  if (!ts) return "";
  const d = new Date(ts);
  const now = new Date();
  const startOf = (x: Date) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diffDays = Math.round((startOf(now) - startOf(d)) / 86400000);
  if (diffDays === 0) return "今天";
  if (diffDays === 1) return "昨天";
  return `${d.getMonth() + 1}月${d.getDate()}日`;
};

type ConvItem =
  | { kind: "sep"; key: string; label: string }
  | { kind: "msg"; key: string; msg: ChatMessage };

const conversationItems = computed<ConvItem[]>(() => {
  const items: ConvItem[] = [];
  let lastDay = "";
  for (const msg of messages.value) {
    const label = dayLabel(msg.timestamp);
    if (label && label !== lastDay) {
      items.push({ kind: "sep", key: `sep-${label}-${msg.id}`, label });
      lastDay = label;
    }
    items.push({ kind: "msg", key: msg.id, msg });
  }
  return items;
});

const showEmoji = ref(false);
const EMOJIS = ["😀","😂","🤣","😊","😍","😎","🤔","😅","😭","😡","👍","","🙏","💪","🔥","❤️","🎉","","🏀","⚡","✨","🍀","☕","🌙"];
const insertEmoji = (emoji: string) => {
  messageInput.value += emoji;
  showEmoji.value = false;
};

const nextMsgId = () => {
  msgSeq = (msgSeq + 1) % 1000;
  return String(Date.now() * 1000 + msgSeq);
};

const sendMessage = () => {
  const target = activeChat.value;
  const content = messageInput.value.trim();
  if (!target || !content) return;
  if (!isConnected.value) {
    ElMessage.warning("聊天连接中，请稍候");
    return;
  }
  const msgId = nextMsgId();
  const now = Date.now();
  const localMessage: ChatMessage = {
    id: msgId,
    own: true,
    content,
    time: formatTime(now),
    timestamp: now,
  };
  pendingMsgIds.add(msgId);
  messages.value.push(localMessage);
  const cache = messageCache.get(target.key) || [];
  cache.push(localMessage);
  messageCache.set(target.key, cache);
  setLastMessage(target.key, content, formatTime(now), now);
  messageInput.value = "";
  scrollToBottom();
  sendWsMessage("chat", {
    msgId,
    to: target.type === "group" ? `group:${target.id}` : target.id,
    content,
  });
};

const handleChatSendResult = (payload: any) => {
  const msgId = payload?.msgId === undefined || payload?.msgId === null ? "" : String(payload.msgId);
  if (!msgId) return;
  if (payload.success) {
    pendingMsgIds.delete(msgId);
    return;
  }
  pendingMsgIds.delete(msgId);
  messages.value = messages.value.filter((item) => item.id !== msgId);
  for (const list of messageCache.values()) {
    const index = list.findIndex((item) => item.id === msgId);
    if (index >= 0) {
      list.splice(index, 1);
      break;
    }
  }
  ElMessage.error(payload.message || "消息发送失败");
};

const handleIncomingChat = (payload: any) => {
  if (!payload) return;
  if (currentUserId.value && payload.from === currentUserId.value) return;
  const isGroup = payload.chatType === "group";
  const groupId =
    payload.groupId === undefined || payload.groupId === null || payload.groupId === 0
      ? ""
      : String(payload.groupId);
  const fromId = payload.from ? String(payload.from) : "";
  if (isGroup && !groupId) return;
  if (!isGroup && !fromId) return;
  const key = isGroup ? `group:${groupId}` : fromId;
  const msgId =
    payload.msgId !== undefined && payload.msgId !== null
      ? String(payload.msgId)
      : `ws_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
  const cache = messageCache.get(key) || [];
  if (cache.some((item) => item.id === msgId)) return;
  const timestamp = typeof payload.ts === "number" ? payload.ts : Date.now();
  const message: ChatMessage = {
    id: msgId,
    own: false,
    content: payload.content || "",
    fromUserId: fromId,
    time: formatTime(timestamp),
    timestamp,
  };
  cache.push(message);
  messageCache.set(key, cache);
  setLastMessage(key, message.content, formatTime(timestamp), timestamp);

  const viewing = isOpen.value && activeChat.value?.key === key;
  if (viewing) {
    messages.value.push(message);
    scrollToBottom();
  } else {
    addUnread(key);
  }

  if (!viewing) {
    const title = isGroup
      ? groups.value.find((group) => String(group.groupId) === groupId)?.groupName || "群聊消息"
      : friends.value.find((friend) => friend.friendId === fromId)?.friendName || fromId || "新消息";
    ElNotification({
      title,
      message: message.content,
      type: "info",
      duration: 3000,
      position: "top-right",
    });
  }
};

const openCreateGroupModal = () => {
  showCreateGroup.value = true;
  groupNameInput.value = "";
  selectedGroupIds.value = [];
  creatingGroup.value = false;
};

const closeCreateGroupModal = () => {
  if (creatingGroup.value) return;
  showCreateGroup.value = false;
};

const toggleGroupFriend = (friendId: string) => {
  selectedGroupIds.value = selectedGroupIds.value.includes(friendId)
    ? selectedGroupIds.value.filter((id) => id !== friendId)
    : [...selectedGroupIds.value, friendId];
};

const submitCreateGroup = () => {
  const name = groupNameInput.value.trim();
  if (!name) {
    ElMessage.warning("请输入群名称");
    return;
  }
  if (!selectedGroupIds.value.length) {
    ElMessage.warning("请至少选择一位好友");
    return;
  }
  if (!isConnected.value) {
    ElMessage.warning("聊天连接中，请稍候");
    return;
  }
  if (creatingGroup.value) return;
  creatingGroup.value = true;
  sendWsMessage("group", {
    action: "create",
    name,
    userIds: selectedGroupIds.value,
  });
};

const handleNotification = (payload: any) => {
  if (!payload) return;
  const action = typeof payload.action === "string" ? payload.action : "";
  if (action === "chat_send_result") {
    handleChatSendResult(payload);
    return;
  }
  if (action === "group_create_result") {
    creatingGroup.value = false;
    if (payload.success) {
      ElMessage.success(payload.message || "群组创建成功");
      showCreateGroup.value = false;
      groupNameInput.value = "";
      selectedGroupIds.value = [];
      loadGroups();
    } else {
      ElMessage.error(payload.message || "创建群组失败");
    }
    return;
  }
  if (action === "group_created") {
    loadGroups();
    return;
  }
  const shouldReload =
    action.startsWith("group_") ||
    action === "members_invited" ||
    action === "kicked_from_group";
  if (!shouldReload) return;
  if (
    activeChat.value?.type === "group" &&
    ["group_dismissed", "group_left", "kicked_from_group"].includes(action) &&
    String(payload.groupId ?? "") === activeChat.value.id
  ) {
    activeChat.value = null;
  }
  refreshLists();
};

watch(
  () => wsMessages.value.length,
  (newLen) => {
    if (newLen < processedWsCount) processedWsCount = 0;
    for (let i = processedWsCount; i < newLen; i++) {
      const envelope = wsMessages.value[i];
      if (!envelope) continue;
      if (envelope.topic === "chat") handleIncomingChat(envelope.payload);
      else if (envelope.topic === "notification") handleNotification(envelope.payload);
    }
    processedWsCount = newLen;
  },
  { immediate: true },
);

watch(isClientLoggedIn, (logged) => {
  if (logged) initChat();
  else teardown();
});

const onSocialUpdated = () => {
  if (isClientLoggedIn.value) refreshLists();
};

onMounted(() => {
  window.addEventListener("resize", onResize);
  window.addEventListener("portal-social-updated", onSocialUpdated);
  if (isClientLoggedIn.value) initChat();
});

onBeforeUnmount(() => {
  window.removeEventListener("resize", onResize);
  window.removeEventListener("portal-social-updated", onSocialUpdated);
  detachPointerListeners();
  disconnectSocialSse();
  closeWsConnection();
});
</script>

<style scoped>
.portal-chat {
  position: relative;
  z-index: 1250;
}

.chat-drawer {
  position: fixed;
  right: 24px;
  bottom: 0;
  width: min(392px, calc(100vw - 24px));
  display: flex;
  flex-direction: column;
  border-radius: 18px 18px 0 0;
  background: linear-gradient(180deg, rgba(17, 25, 45, 0.985), rgba(9, 15, 30, 0.985));
  border: 1px solid rgba(148, 163, 184, 0.22);
  border-bottom: none;
  box-shadow: 0 -22px 60px rgba(0, 0, 0, 0.5), 0 0 0 1px rgba(255, 255, 255, 0.03);
  overflow: hidden;
  z-index: 12;
  transition: transform 0.28s cubic-bezier(0.22, 1.12, 0.36, 1), width 0.28s cubic-bezier(0.22, 1.12, 0.36, 1), height 0.28s cubic-bezier(0.22, 1.12, 0.36, 1);
}

.chat-drawer.dragging {
  transition: none;
}

.chat-panel {
  position: relative;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-panel::before {
  content: "";
  position: absolute;
  top: -80px;
  right: -60px;
  width: 220px;
  height: 180px;
  background: radial-gradient(circle, rgba(249, 115, 22, 0.2), transparent 68%);
  pointer-events: none;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px 10px;
  position: relative;
  flex-shrink: 0;
}

.panel-head-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.panel-icon {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: linear-gradient(145deg, rgba(251, 146, 60, 0.24), rgba(249, 115, 22, 0.1));
  border: 1px solid rgba(251, 146, 60, 0.4);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fdba74;
}

.panel-icon svg {
  width: 16px;
  height: 16px;
}

.panel-title {
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.2px;
}

.panel-sub {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 2px;
  font-size: 10.5px;
  color: #94a3b8;
}

.panel-sub i,
.pull-online i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #34d399;
  box-shadow: 0 0 7px rgba(52, 211, 153, 0.8);
}

.panel-sub i.offline,
.pull-online i.offline {
  background: #64748b;
  box-shadow: none;
}

.panel-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.icon-btn {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #64748b;
  font-size: 16px;
  line-height: 1;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 0;
}

.icon-btn:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #cbd5e1;
}

.panel-tabs {
  display: flex;
  align-items: center;
  gap: 22px;
  padding: 0 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  position: relative;
  flex-shrink: 0;
}

.panel-tab {
  position: relative;
  padding: 9px 0 11px;
  font-size: 13.5px;
  color: #94a3b8;
  display: flex;
  align-items: center;
  gap: 6px;
  background: transparent;
  border: none;
  cursor: pointer;
}

.panel-tab.active {
  color: #fb923c;
  font-weight: 700;
}

.panel-tab.active::after {
  content: "";
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: linear-gradient(90deg, #fb923c, #ea580c);
  box-shadow: 0 0 8px rgba(249, 115, 22, 0.65);
}

.tab-count {
  min-width: 18px;
  height: 17px;
  padding: 0 5px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.07);
  color: #94a3b8;
  font-size: 10px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.panel-tab.active .tab-count {
  background: rgba(249, 115, 22, 0.2);
  color: #fdba74;
}

.mark-read {
  margin-left: auto;
  font-size: 11px;
  color: #64748b;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 4px 0;
}

.mark-read:hover {
  color: #cbd5e1;
}

.panel-search {
  margin: 12px 14px 8px;
  height: 36px;
  padding: 0 11px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.045);
  border: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
  gap: 8px;
  color: #64748b;
  flex-shrink: 0;
}

.panel-search svg {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
}

.panel-search input {
  flex: 1;
  min-width: 0;
  background: transparent;
  border: none;
  outline: none;
  color: #e2e8f0;
  font-size: 12px;
}

.panel-search input::placeholder {
  color: #64748b;
}

.panel-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 8px 6px;
}

.panel-scroll::-webkit-scrollbar,
.conv-messages::-webkit-scrollbar {
  width: 5px;
}

.panel-scroll::-webkit-scrollbar-thumb,
.conv-messages::-webkit-scrollbar-thumb {
  background: rgba(148, 163, 184, 0.25);
  border-radius: 4px;
}

.list-caption {
  padding: 6px 10px 5px;
  font-size: 10.5px;
  color: #64748b;
  letter-spacing: 0.3px;
}

.list-empty {
  padding: 26px 12px;
  text-align: center;
  font-size: 12px;
  color: #64748b;
}

.chat-row {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 9px 10px;
  border-radius: 12px;
  position: relative;
  cursor: pointer;
  transition: background 0.15s ease;
}

.chat-row:hover {
  background: rgba(249, 115, 22, 0.09);
  box-shadow: inset 2px 0 0 #f97316;
}

.chat-row + .chat-row {
  margin-top: 2px;
}

.avatar {
  position: relative;
  width: 42px;
  height: 42px;
  border-radius: 50%;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  font-weight: 800;
  color: #fff;
  overflow: hidden;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: inherit;
}

.group-avatar {
  border-radius: 12px;
  font-size: 16px;
}

.avatar.a1 { background: linear-gradient(135deg, #f97316, #7c2d12); }
.avatar.a2 { background: linear-gradient(135deg, #6366f1, #1e1b4b); }
.avatar.a3 { background: linear-gradient(135deg, #0ea5e9, #0c4a6e); }
.avatar.a4 { background: linear-gradient(135deg, #10b981, #064e3b); }
.avatar.a5 { background: linear-gradient(135deg, #a855f7, #3b0764); }
.avatar.a6 { background: linear-gradient(135deg, #64748b, #1e293b); }

.row-main {
  flex: 1;
  min-width: 0;
}

.row-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.row-name {
  font-size: 13px;
  font-weight: 600;
  color: #e2e8f0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.row-time {
  font-size: 10px;
  color: #64748b;
  flex-shrink: 0;
}

.row-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.row-msg {
  font-size: 11.5px;
  color: #94a3b8;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.unread {
  min-width: 19px;
  height: 19px;
  padding: 0 5px;
  border-radius: 999px;
  background: linear-gradient(145deg, #fb923c, #f43f5e);
  color: #fff;
  font-size: 10px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 5px 10px 7px;
}

.section-head .label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  font-weight: 700;
  color: #94a3b8;
}

.section-head .label em {
  font-style: normal;
  font-weight: 600;
  font-size: 10px;
  color: #64748b;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.text-btn {
  font-size: 10.5px;
  color: #64748b;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 2px 0;
}

.text-btn:hover {
  color: #cbd5e1;
}

.tiny-btn {
  height: 23px;
  padding: 0 8px;
  border-radius: 7px;
  border: 1px solid rgba(251, 146, 60, 0.3);
  background: rgba(249, 115, 22, 0.1);
  color: #fdba74;
  font-size: 10.5px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  cursor: pointer;
  font-family: inherit;
}

.tiny-btn:hover {
  background: rgba(249, 115, 22, 0.16);
  color: #ffedd5;
}

.collapsible-head {
  cursor: pointer;
  border-radius: 9px;
  transition: background 0.15s ease;
}

.collapsible-head:hover {
  background: rgba(255, 255, 255, 0.035);
}

.chev {
  width: 16px;
  height: 16px;
  border-radius: 5px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  transition: transform 0.2s ease, color 0.15s ease;
  flex-shrink: 0;
}

.chev svg {
  width: 11px;
  height: 11px;
}

.chev.collapsed {
  transform: rotate(-90deg);
  color: #fb923c;
}

.divider {
  height: 1px;
  background: rgba(255, 255, 255, 0.07);
  margin: 8px 10px 4px;
}

.row-name-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.type-tag {
  flex-shrink: 0;
  padding: 1px 5px;
  border-radius: 5px;
  font-size: 9px;
  font-weight: 600;
  line-height: 1.4;
}

.type-tag.friend {
  color: #94a3b8;
  background: rgba(148, 163, 184, 0.15);
}

.type-tag.group {
  color: #fdba74;
  background: rgba(249, 115, 22, 0.16);
}

.avatar.small {
  width: 38px;
  height: 38px;
  font-size: 13.5px;
}

.avatar.group-avatar.small {
  border-radius: 12px;
  font-size: 15px;
}

.chat-row.recent-row {
  padding: 9px 10px;
}

.bottom-nav {
  height: 58px;
  flex-shrink: 0;
  display: flex;
  align-items: stretch;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(2, 6, 23, 0.46);
}

.bnav-item {
  flex: 1;
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  color: #64748b;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.2px;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 0;
  font-family: inherit;
}

.bnav-item .bnav-icon {
  width: 34px;
  height: 26px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}

.bnav-item svg {
  width: 18px;
  height: 18px;
}

.bnav-item.active {
  color: #fb923c;
}

.bnav-item.active .bnav-icon {
  background: rgba(249, 115, 22, 0.14);
  box-shadow: 0 0 14px rgba(249, 115, 22, 0.14);
}

.bnav-item.active::before {
  content: "";
  position: absolute;
  top: -1px;
  left: 50%;
  width: 26px;
  height: 2px;
  margin-left: -13px;
  border-radius: 2px;
  background: linear-gradient(90deg, #fb923c, #ea580c);
  box-shadow: 0 0 8px rgba(249, 115, 22, 0.65);
}

.bnav-badge {
  position: absolute;
  top: -4px;
  right: -2px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: #f43f5e;
  border: 1.5px solid #0b1325;
  color: #fff;
  font-size: 9px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.bnav-dot {
  position: absolute;
  top: -1px;
  right: 1px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #fb923c;
  border: 1.5px solid #0b1325;
}

.ctx-mask {
  position: fixed;
  inset: 0;
  z-index: 35;
  background: transparent;
}

.ctx-menu {
  position: fixed;
  z-index: 36;
  min-width: 160px;
  padding: 6px;
  border-radius: 10px;
  background: #16223a;
  border: 1px solid rgba(148, 163, 184, 0.25);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.5);
}

.ctx-item {
  width: 100%;
  height: 32px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 10px;
  border-radius: 7px;
  border: none;
  background: transparent;
  color: #fda4af;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  text-align: left;
  font-family: inherit;
}

.ctx-item:hover {
  background: rgba(244, 63, 94, 0.14);
  color: #fecdd3;
}

.ctx-item svg {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
}

.panel-foot {
  height: 42px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  font-size: 11px;
  color: #64748b;
  background: rgba(2, 6, 23, 0.35);
  flex-shrink: 0;
}

.foot-refresh {
  color: #fb923c;
  font-size: 11px;
  font-weight: 600;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 4px 0;
}

.foot-refresh:hover {
  color: #fdba74;
}

/* ── 顶部一体上拉按钮条（带着面板滑出） ── */
.chat-pull {
  position: relative;
  height: 46px;
  padding: 0 14px;
  background: linear-gradient(180deg, rgba(30, 41, 59, 0.96), rgba(15, 23, 42, 0.98));
  border-bottom: 1px solid rgba(251, 146, 60, 0.32);
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  user-select: none;
  touch-action: none;
  flex-shrink: 0;
  z-index: 2;
  transition: filter 0.15s ease, transform 0.12s ease;
}

.chat-pull:hover {
  filter: brightness(1.07);
}

.chat-pull:active {
  transform: translateY(1px);
}

.chat-pull::before {
  content: "";
  position: absolute;
  top: 4px;
  left: 50%;
  width: 30px;
  height: 3px;
  margin-left: -15px;
  border-radius: 3px;
  background: rgba(251, 146, 60, 0.55);
}

.pull-icon {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: linear-gradient(145deg, #fb923c, #ea580c);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff7ed;
  flex-shrink: 0;
}

.pull-icon svg {
  width: 14px;
  height: 14px;
}

.pull-back {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  background: transparent;
  border: none;
  cursor: pointer;
  flex-shrink: 0;
  padding: 0;
}

.pull-back:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #f1f5f9;
}

.pull-back svg {
  width: 16px;
  height: 16px;
}

.pull-avatar {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  font-size: 12px;
}

.pull-conv-title {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.pull-conv-title .pull-title {
  max-width: 176px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pull-conv-title .pull-online {
  margin-left: 0;
}

.pull-title {
  font-size: 13px;
  font-weight: 700;
  color: #e2e8f0;
  letter-spacing: 0.2px;
}

.pull-online {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 2px;
  font-size: 10.5px;
  color: #94a3b8;
}

.pull-spacer {
  flex: 1;
}

.pull-badge {
  min-width: 19px;
  height: 19px;
  padding: 0 5px;
  border-radius: 999px;
  background: #f43f5e;
  color: #fff;
  font-size: 10px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.pull-arrow {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  background: rgba(249, 115, 22, 0.16);
  border: 1px solid rgba(251, 146, 60, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fb923c;
  flex-shrink: 0;
}

.pull-arrow svg {
  width: 12px;
  height: 12px;
}

.pull-arrow.down svg {
  transform: rotate(180deg);
}

/* ── 会话详情 ── */
.conv-head {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 12px 14px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(15, 23, 42, 0.6);
  flex-shrink: 0;
}

.conv-back {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  background: transparent;
  border: none;
  cursor: pointer;
  flex-shrink: 0;
  padding: 0;
}

.conv-back:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #f1f5f9;
}

.conv-back svg {
  width: 17px;
  height: 17px;
}

.conv-head .avatar {
  width: 34px;
  height: 34px;
  font-size: 13px;
}

.conv-title-wrap {
  flex: 1;
  min-width: 0;
}

.conv-title {
  font-size: 13.5px;
  font-weight: 700;
  color: #f1f5f9;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.conv-sub {
  font-size: 10.5px;
  color: #64748b;
  margin-top: 1px;
}

.conv-state {
  margin-left: 6px;
  color: #64748b;
}

.conv-state.online {
  color: #34d399;
}

.conv-messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 16px 8px;
  display: flex;
  flex-direction: column;
  gap: 11px;
  background:
    radial-gradient(circle at 85% 0%, rgba(249, 115, 22, 0.07), transparent 42%),
    radial-gradient(circle at 8% 35%, rgba(56, 189, 248, 0.05), transparent 38%);
}

.conv-tip {
  text-align: center;
  color: #64748b;
  font-size: 12px;
  padding: 30px 10px;
}

.day-sep {
  align-self: center;
  font-size: 10px;
  color: #7c8aa0;
  background: rgba(148, 163, 184, 0.09);
  border: 1px solid rgba(148, 163, 184, 0.1);
  padding: 2px 10px;
  border-radius: 999px;
}

.msg-row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.msg-row.own {
  justify-content: flex-end;
}

.msg-avatar {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  font-size: 10.5px;
  margin-top: 16px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.25);
}

.conv-view.private .msg-avatar {
  margin-top: 0;
}

.msg-wrap {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  max-width: 74%;
}

.msg-row.own .msg-wrap {
  align-items: flex-end;
}

.msg-bubble {
  padding: 9px 12px;
  border-radius: 4px 14px 14px 14px;
  background: linear-gradient(180deg, rgba(51, 65, 85, 0.92), rgba(30, 41, 59, 0.92));
  border: 1px solid rgba(255, 255, 255, 0.07);
  box-shadow: 0 6px 16px rgba(2, 6, 23, 0.22);
}

.msg-row.own .msg-bubble {
  border-radius: 14px 4px 14px 14px;
  background: linear-gradient(145deg, #fb923c, #ea580c);
  border-color: rgba(255, 237, 213, 0.28);
  box-shadow: 0 8px 20px rgba(234, 88, 12, 0.22);
}

.msg-sender {
  font-size: 10px;
  color: #94a3b8;
  margin: 0 2px 4px;
  font-weight: 600;
}

.msg-content {
  font-size: 13px;
  line-height: 1.55;
  color: #f1f5f9;
  word-break: break-word;
  white-space: pre-wrap;
}

.msg-row.own .msg-content {
  color: #fff7ed;
}

.msg-time {
  font-size: 9px;
  color: #64748b;
  margin: 4px 3px 0;
  line-height: 1;
}

.msg-row.own .msg-time {
  color: rgba(255, 247, 237, 0.65);
}

.conv-input-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(2, 6, 23, 0.42);
  flex-shrink: 0;
}

.conv-input-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
}

.conv-input {
  flex: 1;
  min-width: 0;
  height: 40px;
  border-radius: 20px;
  padding: 0 40px 0 14px;
  background: rgba(255, 255, 255, 0.055);
  border: 1px solid rgba(255, 255, 255, 0.11);
  color: #f1f5f9;
  font-size: 12.5px;
  outline: none;
}

.conv-input:focus {
  border-color: rgba(251, 146, 60, 0.55);
}

.conv-input::placeholder {
  color: #64748b;
}

.emoji-btn {
  position: absolute;
  right: 8px;
  width: 26px;
  height: 26px;
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 16px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

.emoji-btn:hover {
  color: #fdba74;
}

.emoji-pop {
  position: absolute;
  bottom: 46px;
  right: 0;
  width: 232px;
  padding: 8px;
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 2px;
  border-radius: 12px;
  background: #16223a;
  border: 1px solid rgba(148, 163, 184, 0.25);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.5);
  z-index: 5;
}

.emoji-cell {
  height: 32px;
  border: none;
  background: transparent;
  border-radius: 7px;
  font-size: 17px;
  cursor: pointer;
}

.emoji-cell:hover {
  background: rgba(249, 115, 22, 0.16);
}

.send-btn {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: linear-gradient(145deg, #fb923c, #ea580c);
  border: 1px solid rgba(255, 237, 213, 0.28);
  box-shadow: 0 6px 16px rgba(234, 88, 12, 0.3);
  color: #fff7ed;
  cursor: pointer;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.send-btn svg {
  width: 17px;
  height: 17px;
}

.send-btn:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}

/* ── 好友请求 / 添加入口 ── */
.request-section {
  margin: 2px 2px 8px;
  padding: 6px 6px 4px;
  border-radius: 12px;
  background: rgba(249, 115, 22, 0.07);
  border: 1px solid rgba(251, 146, 60, 0.2);
}

.request-title {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 6px 5px;
  font-size: 11px;
  font-weight: 700;
  color: #fdba74;
}

.request-count {
  min-width: 17px;
  height: 17px;
  padding: 0 5px;
  border-radius: 999px;
  background: rgba(249, 115, 22, 0.25);
  color: #fdba74;
  font-size: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.request-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px;
  border-radius: 10px;
}

.request-row + .request-row {
  border-top: 1px solid rgba(255, 255, 255, 0.05);
}

.request-avatar {
  width: 32px;
  height: 32px;
  font-size: 12px;
}

.request-row .row-name {
  font-size: 12px;
}

.request-row .row-msg {
  font-size: 10.5px;
  margin-top: 2px;
}

.request-btn {
  height: 26px;
  padding: 0 9px;
  border-radius: 7px;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
  border: 1px solid transparent;
  flex-shrink: 0;
  background: transparent;
  color: #94a3b8;
}

.request-btn.accept {
  background: linear-gradient(145deg, #fb923c, #ea580c);
  border-color: rgba(255, 237, 213, 0.25);
  color: #fff7ed;
}

.request-btn.reject {
  background: rgba(148, 163, 184, 0.12);
  border-color: rgba(148, 163, 184, 0.22);
  color: #cbd5e1;
}

.request-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.list-caption-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 5px 10px 5px;
}

.list-caption-row .list-caption {
  padding: 0;
}

.caption-action {
  background: transparent;
  border: none;
  padding: 2px 0;
  font-size: 11px;
  font-weight: 600;
  color: #fb923c;
  cursor: pointer;
}

.caption-action:hover {
  color: #fdba74;
}

/* ── 深色弹窗 ── */
.pc-modal-mask {
  position: fixed;
  inset: 0;
  z-index: 30;
  background: rgba(2, 6, 23, 0.66);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  pointer-events: auto;
}

.pc-modal {
  width: min(356px, calc(100vw - 32px));
  max-height: min(560px, calc(100vh - 60px));
  display: flex;
  flex-direction: column;
  border-radius: 16px;
  background: linear-gradient(180deg, #16223a, #0b1325);
  border: 1px solid rgba(148, 163, 184, 0.22);
  box-shadow: 0 26px 70px rgba(0, 0, 0, 0.58);
  overflow: hidden;
}

.pc-modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px 10px;
  font-size: 14.5px;
  font-weight: 700;
  color: #f1f5f9;
  flex-shrink: 0;
}

.modal-close {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 18px;
  cursor: pointer;
  line-height: 1;
}

.modal-close:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #f1f5f9;
}

.pc-modal-search {
  display: flex;
  gap: 8px;
  padding: 0 16px 10px;
  flex-shrink: 0;
}

.pc-modal-search input,
.modal-input {
  flex: 1;
  min-width: 0;
  height: 36px;
  padding: 0 11px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.1);
  color: #f1f5f9;
  font-size: 12.5px;
  outline: none;
}

.pc-modal-search input:focus,
.modal-input:focus {
  border-color: rgba(251, 146, 60, 0.55);
}

.pc-modal-search input::placeholder,
.modal-input::placeholder {
  color: #64748b;
}

.modal-primary {
  height: 36px;
  padding: 0 13px;
  border-radius: 10px;
  background: linear-gradient(145deg, #fb923c, #ea580c);
  border: 1px solid rgba(255, 237, 213, 0.25);
  color: #fff7ed;
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  flex-shrink: 0;
}

.modal-primary:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}

.modal-cancel {
  height: 36px;
  padding: 0 16px;
  border-radius: 10px;
  background: rgba(148, 163, 184, 0.12);
  border: 1px solid rgba(148, 163, 184, 0.22);
  color: #cbd5e1;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}

.pc-modal-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 12px 10px;
}

.pc-modal-body::-webkit-scrollbar {
  width: 5px;
}

.pc-modal-body::-webkit-scrollbar-thumb {
  background: rgba(148, 163, 184, 0.25);
  border-radius: 4px;
}

.discover-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 4px;
  border-radius: 10px;
}

.discover-row + .discover-row {
  border-top: 1px solid rgba(255, 255, 255, 0.05);
}

.discover-row .avatar {
  width: 36px;
  height: 36px;
  font-size: 13px;
}

.discover-row .row-name {
  font-size: 12.5px;
}

.discover-row .row-msg {
  font-size: 10.5px;
  margin-top: 2px;
}

.modal-field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 8px 4px 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: #94a3b8;
}

.select-count {
  font-size: 10.5px;
  font-weight: 400;
  color: #fb923c;
}

.modal-input {
  width: 100%;
  flex: none;
}

.modal-friend-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.modal-friend-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 7px 8px;
  border-radius: 10px;
  cursor: pointer;
  border: 1px solid transparent;
}

.modal-friend-row:hover {
  background: rgba(255, 255, 255, 0.04);
}

.modal-friend-row.selected {
  background: rgba(249, 115, 22, 0.1);
  border-color: rgba(251, 146, 60, 0.28);
}

.fake-checkbox {
  width: 16px;
  height: 16px;
  border-radius: 5px;
  border: 1px solid rgba(148, 163, 184, 0.45);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  font-weight: 800;
  color: transparent;
  flex-shrink: 0;
}

.fake-checkbox.checked {
  background: linear-gradient(145deg, #fb923c, #ea580c);
  border-color: rgba(255, 237, 213, 0.45);
  color: #fff7ed;
}

.modal-friend-avatar {
  width: 30px;
  height: 30px;
  font-size: 11px;
}

.modal-friend-name {
  font-size: 12.5px;
  color: #e2e8f0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-modal-foot {
  padding: 9px 16px 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
  font-size: 10.5px;
  color: #64748b;
  flex-shrink: 0;
}

.modal-foot-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 10px;
}

@media (max-width: 480px) {
  .chat-drawer {
    right: 12px;
    width: calc(100vw - 24px);
  }
}
</style>

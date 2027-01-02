<template>
  <div class="portal-chat" :class="{ 'is-dragging': isDragging }" role="complementary" aria-label="球迷聊天">
    <div
      ref="drawerRef"
      class="chat-drawer"
      :class="{ open: isOpen, dragging: isDragging, chatting: !!activeChat, 'page-mode': isChatPage }"
      :style="{ height: fullHeight + 'px', width: drawerWidth + 'px', transform: `translateY(${drawerTranslate}px)` }"
      :role="isChatPage ? 'dialog' : undefined"
      :aria-modal="isChatPage ? 'true' : undefined"
      aria-label="聊天"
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

      <div class="chat-body" :class="{ 'page-layout': isChatPage, 'has-conv': isChatPage && !!activeChat }">
      <PortalChatConversation
        v-if="activeChat"
        v-model:message-input="messageInput"
        v-model:show-emoji="showEmoji"
        :active-chat="activeChat"
        :is-chat-page="isChatPage"
        :is-connected="isConnected"
        :history-loading="historyLoading"
        :messages="messages"
        :conversation-items="conversationItems"
        :can-send="canSend"
        :sender-name="senderName"
        :avatar-src="msgAvatarSrc"
        :avatar-label="msgAvatarLabel"
        @back="backToList"
        @send="sendMessage"
        @insert-emoji="insertEmoji"
      />
      <PortalChatList
        v-if="isChatPage || !activeChat"
        v-model:keyword="keyword"
        v-model:chat-filter="chatFilter"
        :is-chat-page="isChatPage"
        :recent-conversations="recentConversations"
        :filtered-recent-chats="filteredRecentChats"
        :active-chat="activeChat"
        @open-new-chat="openNewChatModal"
        @toggle-chat-page="toggleChatPage"
        @mark-all-read="markAllRead"
        @open-recent-chat="openRecentChat"
        @open-context-menu="openContextMenu"
      />
      </div>
    </div>

    <PortalChatOverlays
      :show-new-chat="showNewChat"
      :keyword="newChatKeyword"
      :new-chat-loading="newChatLoading"
      :has-new-chat-results="hasNewChatResults"
      :new-chat-friends="newChatFriends"
      :new-chat-followers="newChatFollowers"
      :new-chat-groups="newChatGroups"
      :context-menu="contextMenu"
      :show-create-group="showCreateGroup"
      :group-name="groupNameInput"
      :selected-group-ids="selectedGroupIds"
      :creating-group="creatingGroup"
      :friends="friends"
      @keyword-change="newChatKeyword = $event"
      @group-name-change="groupNameInput = $event"
      @close-new-chat="closeNewChatModal"
      @open-create-group="openCreateGroupFromNewChat"
      @start-private-chat="startPrivateChat"
      @start-group-chat="startGroupChat"
      @close-context-menu="closeContextMenu"
      @delete-chat-record="deleteChatRecord"
      @close-create-group="closeCreateGroupModal"
      @toggle-group-friend="toggleGroupFriend"
      @submit-create-group="submitCreateGroup"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage, ElMessageBox, ElNotification } from "element-plus";
import useWebSocket from "@/composables/useWebSocket";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { getMySocial, getPortalProfile } from "@/api/portal";
import { filterConversations, type ChatFilter } from "@/utils/portal/chatFilter";
import { avatarClass, initial } from "@/utils/portal/chatFormat";
import { PULL_HEIGHT, usePortalChatPull } from "@/composables/portal/usePortalChatPull";
import { usePortalChatContacts } from "@/composables/portal/usePortalChatContacts";
import { usePortalChatNewChat } from "@/composables/portal/usePortalChatNewChat";
import { usePortalChatWindow } from "@/composables/portal/usePortalChatWindow";
import { formatTime, groupKey, parseTimestamp } from "@/utils/portal/portalChat";
import { buildConversationItems, buildPeerProfiles, buildRecentConversations, msgAvatarSrcFor, senderNameFor } from "@/utils/portal/portalChatView";
import PortalChatConversation from "./PortalChatConversation.vue";
import type { ActiveChat, ChatMessage, ConversationItem as ConvItem, RecentConversation } from "@/types/portal/portalChatTypes";
import PortalChatList from "./PortalChatList.vue";
import PortalChatOverlays from "@/components/portal/PortalChatOverlays.vue";
import {
  clearPortalChatHistory,
  createPortalTicket,
  getPortalChatHistory,
  getPortalGroupMembers,
  getPortalMyGroups,
  getPortalUnreadCounts,
  markPortalConversationRead,
  markPortalConversationsRead,
  type PortalChatHistoryItem,
  type PortalConversationKey,
  type PortalFriend,
  type PortalGroup,
  type PortalGroupMember,
} from "@/api/portalIm";

const WS_URL = "/websocket/im-server/ws";
const { isClientLoggedIn, openLoginDialog } = useClientAuth();
const route = useRoute();
const router = useRouter();
const {
  onMessage: onWsMessage,
  isConnected,
  send: sendWsMessage,
  close: closeWsConnection,
  connect: connectWs,
} = useWebSocket(WS_URL, createPortalTicket);

const keyword = ref("");
const isChatPage = ref(false);
const chatFilter = ref<ChatFilter>("all");
const activeChat = ref<ActiveChat | null>(null);
const {
  fullHeight,
  drawerWidth,
  drawerHeight,
  drawerTranslate,
  isOpen,
  isDragging,
  onPullPointerDown,
} = usePortalChatPull({
  activeChat,
  isLoggedIn: isClientLoggedIn,
  openLoginDialog,
  onOpen: () => openDrawer(),
  onClose: () => closeDrawer(),
  onOpened: () => onOpened(),
});
const messages = ref<ChatMessage[]>([]);
const messageInput = ref("");
const historyLoading = ref(false);
const incomingPeers = ref<Record<string, PortalFriend>>({});
const groupMemberNames = reactive<Record<string, string>>({});
const groupMemberAvatars = reactive<Record<string, string>>({});
const messageCache = new Map<string, ChatMessage[]>();
const pendingMsgIds = new Set<string>();
const messagesRef = ref<HTMLDivElement | null>(null);
const drawerRef = ref<HTMLElement | null>(null);

let initialized = false;
let socialEventSource: EventSource | null = null;
let msgSeq = 0;

const {
  friends,
  followers,
  groups,
  loadingFriends,
  loadingFollowers,
  loadingGroups,
  currentUserId,
  unreadCounts,
  lastMessages,
  lastTimes,
  lastMessageAt,
  unreadOf,
  addUnread,
  clearUnread,
  setLastMessage,
  loadProfile,
  loadFriends,
  loadFollowers,
  loadGroups,
  prefetchRecentChats,
  refreshLists,
} = usePortalChatContacts(isClientLoggedIn);

const {
  showNewChat,
  newChatKeyword,
  showCreateGroup,
  groupNameInput,
  selectedGroupIds,
  creatingGroup,
  contextMenu,
  newChatFriends,
  newChatFollowers,
  newChatGroups,
  hasNewChatResults,
  newChatLoading,
  openCreateGroupModal,
  closeCreateGroupModal,
  toggleGroupFriend,
  submitCreateGroup,
  openNewChatModal,
  closeNewChatModal,
  startPrivateChat,
  startGroupChat,
  openCreateGroupFromNewChat,
  openContextMenu,
  closeContextMenu,
} = usePortalChatNewChat({
  isClientLoggedIn,
  openLoginDialog,
  friends,
  followers,
  groups,
  loadingFriends,
  loadingFollowers,
  loadingGroups,
  refreshLists,
  openFriendChat: (friend) => openFriendChat(friend),
  openGroupChat: (group) => openGroupChat(group),
  isConnected,
  sendWsMessage,
});


const markAllRead = () => {
  const conversations: PortalConversationKey[] = recentConversations.value.map((conv) => ({
    chatType: conv.type,
    targetId: conv.id,
  }));
  if (!conversations.length) return;
  const next: Record<string, number> = {};
  unreadCounts.value = next;
  markPortalConversationsRead(conversations).catch(() => undefined);
};

const peerProfiles = computed(() =>
  buildPeerProfiles(incomingPeers.value, followers.value, friends.value),
);

const recentConversations = computed<RecentConversation[]>(() =>
  buildRecentConversations({
    lastMessages: lastMessages.value,
    lastTimes: lastTimes.value,
    lastMessageAt: lastMessageAt.value,
    unreadCounts: unreadCounts.value,
    groups: groups.value,
    peerProfiles: peerProfiles.value,
  }),
);

const filteredRecentChats = computed(() =>
  filterConversations(recentConversations.value, chatFilter.value, keyword.value),
);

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
  showNewChat.value = false;
  newChatKeyword.value = "";
  isChatPage.value = false;
  document.body.style.overflow = "";
  chatFilter.value = "all";
  friends.value = [];
  followers.value = [];
  incomingPeers.value = {};
  groups.value = [];
  showCreateGroup.value = false;
  groupNameInput.value = "";
  selectedGroupIds.value = [];
  creatingGroup.value = false;
  contextMenu.value = null;
  loadingFriends.value = false;
  loadingFollowers.value = false;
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

const showEmoji = ref(false);

const { toggleChatPage, backToList } = usePortalChatWindow({
  route,
  router,
  isChatPage,
  activeChat,
  keyword,
  drawerRef,
  drawerHeight,
  fullHeight,
  isOpen,
  showNewChat,
  showCreateGroup,
  contextMenu,
  showEmoji,
  closeNewChatModal,
  closeCreateGroupModal,
  closeContextMenu,
  closeDrawer,
});

const loadGroupMemberNames = (groupId: string) => {
  getPortalGroupMembers({
    groupId: Number(groupId),
    currentPage: 1,
    pageSize: 50,
  })
    .then((res) => {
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
    .then((res) => {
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
  markPortalConversationRead(target.type, target.id).catch(() => undefined);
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
  openConversation({
    key: conv.key,
    type: "private",
    id: conv.id,
    name: conv.name,
    avatar: conv.avatar,
  });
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
        .then((res) => {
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

const senderName = (msg: ChatMessage) => senderNameFor(msg, groupMemberNames);

const msgAvatarSrc = (msg: ChatMessage) =>
  msgAvatarSrcFor(msg, activeChat.value, groupMemberAvatars);

const msgAvatarLabel = (msg: ChatMessage) => {
  if (activeChat.value?.type === "private") return initial(activeChat.value.name);
  return initial(senderName(msg));
};

const conversationItems = computed<ConvItem[]>(() => buildConversationItems(messages.value));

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

const payloadText = (value: unknown) => (value === undefined || value === null ? "" : String(value));

const handleChatSendResult = (payload: Record<string, unknown>) => {
  const msgId = payloadText(payload.msgId);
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
  ElMessage.error(payloadText(payload.message) || "消息发送失败");
};

const handleIncomingChat = (payload?: Record<string, unknown>) => {
  if (!payload) return;
  const fromRaw = payloadText(payload.from);
  if (currentUserId.value && fromRaw === currentUserId.value) return;
  const isGroup = payload.chatType === "group";
  const groupId = payload.groupId === undefined || payload.groupId === null || payload.groupId === 0
    ? ""
    : payloadText(payload.groupId);
  const fromId = fromRaw;
  if (isGroup && !groupId) return;
  if (!isGroup && !fromId) return;
  const key = isGroup ? `group:${groupId}` : fromId;
  if (!isGroup && fromId && !peerProfiles.value.has(fromId)) {
    incomingPeers.value = {
      ...incomingPeers.value,
      [fromId]: { friendId: fromId, friendName: fromId, friendAvatar: "" },
    };
  }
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
    content: payloadText(payload.content),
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
    markPortalConversationRead(isGroup ? "group" : "private", isGroup ? groupId : fromId)
      .catch(() => undefined);
  } else {
    addUnread(key);
  }

  if (!viewing) {
    const title = isGroup
      ? groups.value.find((group) => String(group.groupId) === groupId)?.groupName || "群聊消息"
      : peerProfiles.value.get(fromId)?.friendName || fromId || "新消息";
    ElNotification({
      title,
      message: message.content,
      type: "info",
      duration: 3000,
      position: "top-right",
    });
  }
};

const handleNotification = (payload?: Record<string, unknown>) => {
  if (!payload) return;
  const action = typeof payload.action === "string" ? payload.action : "";
  if (action === "chat_send_result") {
    handleChatSendResult(payload);
    return;
  }
  if (action === "group_create_result") {
    creatingGroup.value = false;
    if (payload.success) {
      ElMessage.success(payloadText(payload.message) || "群组创建成功");
      showCreateGroup.value = false;
      groupNameInput.value = "";
      selectedGroupIds.value = [];
      loadGroups();
    } else {
      ElMessage.error(payloadText(payload.message) || "创建群组失败");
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

onWsMessage((envelope) => {
  if (!envelope) return;
  if (envelope.topic === "chat") handleIncomingChat(envelope.payload);
  else if (envelope.topic === "notification") handleNotification(envelope.payload);
});

watch(isClientLoggedIn, (logged) => {
  if (logged) initChat();
  else teardown();
});

watch(
  isChatPage,
  (page) => {
    document.body.style.overflow = page ? "hidden" : "";
  },
  { immediate: true },
);

const onSocialUpdated = () => {
  if (isClientLoggedIn.value) refreshLists();
};

onMounted(() => {
  window.addEventListener("portal-social-updated", onSocialUpdated);
  if (isClientLoggedIn.value) initChat();
});

onBeforeUnmount(() => {
  window.removeEventListener("portal-social-updated", onSocialUpdated);
  document.body.style.overflow = "";
  disconnectSocialSse();
  closeWsConnection();
});
</script>

<style scoped src="./PortalChatDrawer.css"></style>

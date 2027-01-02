<template>
  <!-- 可拖拽的机器人按钮 -->
  <div
    ref="robotButton"
    class="draggable-robot-button"
    :style="{
      right: robotPosition.right + 'px',
      bottom: robotPosition.bottom + 'px',
    }"
    @mousedown="startDrag"
    @click="toggleRobotDialog"
  >
    <div v-if="unreadCount > 0" class="unread-badge">
      {{ unreadCount > 99 ? "99+" : unreadCount }}
    </div>
    <el-icon :size="28"><ChatDotRound /></el-icon>
  </div>

  <!-- 消息中心对话框 -->
  <el-dialog
    v-model="showRobotDialog"
    title="消息中心"
    width="800px"
    :close-on-click-modal="false"
    destroy-on-close
    @closed="handleDialogClose"
  >
    <div class="chat-container">
      <ImLeftPanel
        v-model:active-tab="activeTab"
        :chat-history-list="chatHistoryList"
        :is-active-chat="isActiveChat"
        :pending-request-count="pendingRequestCount"
        :friend-requests="friendRequests"
        :accepting-request-id="acceptingRequestId"
        :request-has-more="requestHasMore"
        :request-loading-more="requestLoadingMore"
        :friend-list="friendList"
        :grouped-friends="groupedFriends"
        :selected-user="selectedUser"
        :group-list="groupList"
        :selected-group="selectedGroup"
        :select-chat-history-user="selectChatHistoryUser"
        :accept-friend-request="acceptFriendRequest"
        :load-more-friend-requests="loadMoreFriendRequests"
        :select-user="selectUser"
        :select-group="selectGroup"
        :open-create-group-dialog="openCreateGroupDialog"
        @open-add-friend="showAddFriendDialog = true"
      />
      <!-- 右侧聊天框 -->
      <div class="right-panel">
        <ImChatHeader
          :selected-group="selectedGroup"
          :selected-user="selectedUser"
          :member-count="groupMembers.length"
          :is-connected="isConnected"
          @toggle-sidebar="showChatSidebar = !showChatSidebar"
        />
        <div class="messages-wrapper">
          <div ref="messagesContainer" class="messages-area">
            <ImMessageList
              :chat-messages="chatMessages"
              :group-members="groupMembers"
              :selected-group="selectedGroup"
              :selected-user="selectedUser"
            />
                    </div>

          <ImGroupSidebar
            v-if="selectedGroup"
            v-model:show-chat-sidebar="showChatSidebar"
            v-model:group-announce-text="groupAnnounceText"
            :selected-group="selectedGroup"
            :group-members="groupMembers"
            :member-total="memberTotal"
            :member-loading="memberLoading"
            :is-group-admin="isGroupAdmin"
            :is-group-owner="isGroupOwner"
            :current-user-id="currentUserId"
            :handle-kick-member="handleKickMember"
            :load-more-members="loadMoreMembers"
            :handle-announce="handleAnnounce"
            :open-invite-dialog="openInviteDialog"
            :handle-leave-group="handleLeaveGroup"
            :handle-dismiss-group="handleDismissGroup"
          />
        </div>
        <ImChatComposer
          v-model:user-message="userMessage"
          :disabled="!isConnected || (!selectedUser && !selectedGroup)"
          @send="sendMessage"
        />
      </div>
    </div>
  </el-dialog>

  <!-- 添加好友对话框 -->
  <AddFriendModal
    v-model="showAddFriendDialog"
    :friend-list="friendList"
    @add-friend="handleAddFriend"
  />

  <!-- 创建群组对话框 -->
  <CreateGroupModal
    ref="createGroupModalRef"
    v-model="showCreateGroupDialog"
    :friend-list="friendList"
    @create-group="handleCreateGroup"
  />

  <ImInviteDialog
    v-model:visible="showInviteDialog"
    :available-invite-friends="availableInviteFriends"
    :invite-selected-ids="inviteSelectedIds"
    :inviting-members="invitingMembers"
    :toggle-invite-select="toggleInviteSelect"
    :handle-invite-members="handleInviteMembers"
  />
</template>

<script setup lang="ts">
import {
  ref,
  onMounted,
  onBeforeUnmount,
  nextTick,
  watch,
  computed,
} from "vue";
import {
  ChatDotRound,
  Plus,
  ArrowRight,
  Loading,
  UserFilled,
  MoreFilled,
  Close,
} from "@element-plus/icons-vue";
import useWebSocket from "@/composables/useWebSocket";
import { useRobotDrag } from "@/composables/chat/useRobotDrag";
import { useImFriends } from "@/composables/chat/useImFriends";
import { useImGroups } from "@/composables/chat/useImGroups";
import { ElNotification, ElMessage, ElMessageBox } from "element-plus";
import { getChatHistory } from "@/api/im";
import { useUserStore } from "@/store/user";
import AddFriendModal from "./AddFriendModal.vue";
import ImLeftPanel from "@/components/im/ImLeftPanel.vue";
import ImChatHeader from "@/components/im/ImChatHeader.vue";
import ImMessageList from "@/components/im/ImMessageList.vue";
import ImChatComposer from "@/components/im/ImChatComposer.vue";
import ImGroupSidebar from "@/components/im/ImGroupSidebar.vue";
import ImInviteDialog from "@/components/im/ImInviteDialog.vue";
import type { ChatMessage, Friend, Group, GroupMember } from "@/types/im/imTypes";
import CreateGroupModal from "./AddGroupModal.vue";

const WS_URL = "/websocket/im-server/ws";
const userStore = useUserStore();

const {
  onMessage: onWsMessage,
  isConnected,
  send: sendWsMessage,
  close: closeWsConnection,
  connect: connectWs,
} = useWebSocket(WS_URL);

const {
  friendList,
  friendListLoaded,
  showAddFriendDialog,
  addingFriend,
  friendRequests,
  acceptingRequestId,
  requestHasMore,
  requestLoadingMore,
  requestLastId,
  requestLastCreateTime,
  handleAddFriend,
  acceptFriendRequest,
  loadFriendRequests,
  loadMoreFriendRequests,
  loadFriendList,
} = useImFriends({ sendWsMessage });

// ========== 基础状态 ==========
const onlineUsers = ref<Friend[]>([]);
const selectedUser = ref<Friend | null>(null);
const activeTab = ref("chat");
// ✅ 列表加载标志：刷新后消息可能先于列表到达，未加载完成时不丢弃消息

const showRobotDialog = ref(false);
const userMessage = ref("");
const chatMessages = ref<ChatMessage[]>([]);
const unreadCount = ref(0);
const messageCache = ref<Map<string, ChatMessage[]>>(new Map());
const lastMessageUser = ref<Friend | null>(null);
const userUnreadCounts = ref<Map<string, number>>(new Map());
const chatHistoryUserIds = ref<string[]>([]);




const messagesContainer = ref<HTMLDivElement | null>(null);
const { robotButton, robotPosition, isDragging, hasMoved, startDrag, restorePosition } = useRobotDrag();

const isSubscribed = ref(false);
const currentUserId = ref("");

const {
  groupList,
  groupListLoaded,
  selectedGroup,
  groupMembers,
  memberTotal,
  memberPage,
  memberLoading,
  showCreateGroupDialog,
  showChatSidebar,
  groupAnnounceText,
  showInviteDialog,
  inviteSelectedIds,
  invitingMembers,
  isGroupOwner,
  isGroupAdmin,
  availableInviteFriends,
  loadMyGroups,
  loadGroupMembers,
  loadMoreMembers,
  openCreateGroupDialog,
  openInviteDialog,
  toggleInviteSelect,
  handleInviteMembers,
  handleKickMember,
  handleLeaveGroup,
  handleDismissGroup,
  handleAnnounce,
  handleGroupNotification,
} = useImGroups({
  sendWsMessage,
  currentUserId,
  friendList,
  clearChatMessages: () => {
    chatMessages.value = [];
  },
  selectGroup: (group) => selectGroup(group),
});

// ========== 群组相关状态 ==========
const createGroupModalRef = ref<InstanceType<typeof CreateGroupModal> | null>(
  null,
);


// ========== 计算属性 ==========
const pendingRequestCount = computed(() => {
  return friendRequests.value.filter((r) => r.status === "待处理").length;
});

const chatCacheKey = computed(() => {
  if (selectedGroup.value) return `group:${selectedGroup.value.groupId}`;
  if (selectedUser.value) return selectedUser.value.friendId;
  return "";
});

const isActiveChat = (id: string) => {
  if (id.startsWith("group:")) {
    return selectedGroup.value?.groupId === Number(id.slice(6));
  }
  return selectedUser.value?.friendId === id;
};

const chatHistoryList = computed(() => {
  return chatHistoryUserIds.value
    .map((id) => {
      const msgs = messageCache.value.get(id);
      if (!msgs || msgs.length === 0) return null;
      const lastMsg = msgs[msgs.length - 1];
      if (id.startsWith("group:")) {
        const gid = Number(id.slice(6));
        const g = groupList.value.find((x) => x.groupId === gid);
        return {
          userId: id,
          username: g?.groupName || "群聊",
          avatar: g?.avatar,
          lastMessage: lastMsg.content,
          unreadCount: 0,
        };
      }
      const user =
        onlineUsers.value.find((u) => u.friendId === id) ||
        friendList.value.find((f) => f.friendId === id);
      return {
        userId: id,
        username: user?.friendName || "未知用户",
        avatar: user?.friendAvatar,
        lastMessage: lastMsg.content,
        unreadCount: userUnreadCounts.value.get(id) || 0,
      };
    })
    .filter(Boolean) as Array<{
    userId: string;
    username: string;
    avatar?: string;
    lastMessage: string;
    unreadCount: number;
  }>;
});

const groupedFriends = computed(() => {
  const sorted = [...friendList.value].sort((a, b) =>
    (a.friendName || "").localeCompare(b.friendName || "", "zh-CN"),
  );
  const groups: Map<string, Friend[]> = new Map();
  for (const friend of sorted) {
    const firstChar = (friend.friendName || "#").charAt(0).toUpperCase();
    const letter = /[A-Z]/.test(firstChar) ? firstChar : "#";
    if (!groups.has(letter)) groups.set(letter, []);
    groups.get(letter)!.push(friend);
  }
  const result = Array.from(groups.entries()).map(([letter, items]) => ({
    letter,
    items,
  }));
  result.sort((a, b) => {
    if (a.letter === "#") return 1;
    if (b.letter === "#") return -1;
    return a.letter.localeCompare(b.letter);
  });
  return result;
});

// ========== 消息处理 ==========
interface ChatEnvelopePayload {
  action?: string;
  msgId?: string;
  success?: boolean;
  message?: string;
  serverMsgId?: string;
  from?: string;
  fromUsername?: string;
  fromAvatar?: string;
  content?: string;
  chatType?: string;
  groupId?: number;
  requestId?: number;
  createTime?: string;
  userId?: string;
  isActive?: string;
  msg?: string;
  announcement?: string;
  prevAnnouncement?: string;
}

interface HistoryMessageRow {
  id?: string | number;
  fromUserId?: string;
  content?: string;
}

const processedMsgMap = new Map<string, number>();
let cleanUpTimer: ReturnType<typeof setInterval> | null = null;

const generateMsgFingerprint = (payload: ChatEnvelopePayload): string => {
  if (payload.msgId) return `id_${payload.msgId}`;
  const secondTimestamp = Math.floor(Date.now() / 1000);
  return `hash_${payload.from}_${payload.content}_${secondTimestamp}`;
};

/** 打开会话时从服务端拉取历史，与本地缓存合并（服务端为底，保留未落库的临时消息） */
const loadChatHistory = async (chatType: "private" | "group", targetId: string) => {
  try {
    const res = await getChatHistory({ chatType, targetId, pageSize: 30 });
    if (res.code !== 200 || !res.data?.messages) return;
    // 请求期间已切换会话则丢弃结果
    if (chatType === "private" && selectedUser.value?.friendId !== targetId) return;
    if (chatType === "group" && String(selectedGroup.value?.groupId) !== targetId) return;
    const history: ChatMessage[] = (res.data.messages as HistoryMessageRow[]).map((m) => ({
      id: String(m.id),
      type: m.fromUserId === currentUserId.value ? "user" : "ai",
      content: String(m.content || ""),
      fromUserId: m.fromUserId,
    }));
    const cacheKey = chatType === "group" ? `group:${targetId}` : targetId;
    const cached: ChatMessage[] = messageCache.value.get(cacheKey) || [];
    const serverOwnContents = new Set(
      history.filter((m) => m.type === "user").map((m) => m.content),
    );
    const localOnly = cached
      .filter((m) => !m.id || !/^\d+$/.test(String(m.id)))
      .filter((m) => m.type !== "user" || !serverOwnContents.has(m.content));
    const merged = [...history, ...localOnly];
    messageCache.value.set(cacheKey, merged);
    chatMessages.value = merged;
    nextTick(scrollToBottom);
  } catch (e) {
    console.error("加载聊天记录失败:", e);
  }
};

const selectUser = (user: Friend) => {
  selectedGroup.value = null;
  selectedUser.value = user;
  userUnreadCounts.value.set(user.friendId, 0);
  const cached = messageCache.value.get(user.friendId);
  chatMessages.value = cached ? [...cached] : [];
  nextTick(scrollToBottom);
  loadChatHistory("private", user.friendId);
};

const selectGroup = async (group: Group) => {
  selectedUser.value = null;
  selectedGroup.value = group;
  const cacheKey = `group:${group.groupId}`;
  const cached = messageCache.value.get(cacheKey);
  chatMessages.value = cached ? [...cached] : [];
  showChatSidebar.value = false;
  groupAnnounceText.value = group.announcement || "";
  nextTick(scrollToBottom);
  loadGroupMembers(group.groupId);
  loadChatHistory("group", String(group.groupId));
};

const selectChatHistoryUser = (id: string) => {
  if (id.startsWith("group:")) {
    const gid = Number(id.slice(6));
    const g = groupList.value.find((x) => x.groupId === gid);
    if (g) selectGroup(g);
    return;
  }
  userUnreadCounts.value.set(id, 0);
  const user =
    onlineUsers.value.find((u) => u.friendId === id) ||
    friendList.value.find((f) => f.friendId === id);
  if (user) selectUser(user);
};

const updateUserStatus = (userId: string, isActive: string) => {
  [onlineUsers.value, friendList.value].forEach((list) => {
    list.findIndex((u) => u.friendId === userId);
    // if (idx !== -1) list[idx].isActive = isActive;
  });
};

const subscribeUserStatus = () => {
  if (!isConnected.value || isSubscribed.value) return;
  const targetUserIds = [
    ...onlineUsers.value.map((u) => u.friendId),
    ...friendList.value.map((f) => f.friendId),
  ];
  if (targetUserIds.length === 0) return;
  sendWsMessage("status", { action: "subscribe", targetUserIds });
};

const sendMessage = () => {
  if (!userMessage.value.trim() || !isConnected.value) return;
  if (!selectedUser.value && !selectedGroup.value) return;

  const content = userMessage.value;
  const msgId = `local_${Date.now()}_${Math.random().toString(36).substr(2, 5)}`;
  const userMsg: ChatMessage = { id: msgId, type: "user", content };
  chatMessages.value.push(userMsg);
  processedMsgMap.set(msgId, Date.now());

  const cacheKey = chatCacheKey.value;
  if (!messageCache.value.has(cacheKey)) messageCache.value.set(cacheKey, []);
  messageCache.value.get(cacheKey)!.push(userMsg);
  if (!chatHistoryUserIds.value.includes(cacheKey))
    chatHistoryUserIds.value.unshift(cacheKey);

  if (selectedGroup.value) {
    sendWsMessage("chat", {
      msgId,
      to: `group:${selectedGroup.value.groupId}`,
      content,
    });
  } else if (selectedUser.value) {
    sendWsMessage("chat", { msgId, to: selectedUser.value.friendId, content });
  }
  scrollToBottom();
  userMessage.value = "";
};

const scrollToBottom = () => {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight;
    }
  });
};

// ========== 群组操作 ==========
const handleCreateGroup = (data: { name: string; userIds: string[] }) => {
  try {
    sendWsMessage("group", {
      action: "create",
      name: data.name,
      userIds: data.userIds,
    });
    showCreateGroupDialog.value = false;
  } catch {
    ElMessage.error("创建群组失败");
  } finally {
    createGroupModalRef.value?.setSubmitting(false);
  }
};

// 在 handleChatMessage 旁边新增一个 handler
const handleChatSendResult = (payload: ChatEnvelopePayload) => {
  const localMsg = chatMessages.value.find((m) => m.id === payload.msgId);
  if (payload.success) {
    // 成功：无需操作，消息已本地渲染
    if (localMsg && payload.serverMsgId) {
      localMsg.id = payload.serverMsgId; // 替换临时 ID 为服务端 ID（如果有）
    }
  } else {
    // 失败：移除本地乐观消息
    if (localMsg) {
      chatMessages.value = chatMessages.value.filter((m) => m !== localMsg);
      const cacheKey = chatCacheKey.value;
      const cached = messageCache.value.get(cacheKey);
      if (cached) {
        messageCache.value.set(
          cacheKey,
          cached.filter((m) => m !== localMsg),
        );
      }
    }
    ElMessage.error(payload.message || "发送失败");
  }
};

// ========== WebSocket 消息路由 ==========
onWsMessage((envelope) => {
  if (!envelope) return;
  const { topic, payload: rawPayload } = envelope;
  const payload = (rawPayload || {}) as ChatEnvelopePayload;
  if (topic === "chat") handleChatMessage(payload);
  else if (topic === "status") handleStatusMessage(payload);
  else if (topic === "notification") {
    if (payload.action === "chat_send_result") {
      handleChatSendResult(payload);
      return;
    }
    if (
      payload.action?.startsWith("group_") ||
      payload.action === "members_invited" ||
      payload.action === "kicked_from_group"
    ) {
      handleGroupNotification(payload);
    } else {
      handleFriendMessage(payload);
    }
  }
});

const handleChatMessage = (payload: ChatEnvelopePayload) => {
  // ✅ 防御层1：过滤自己的回显（如果服务端漏了，这里兜底）
  if (payload.from === currentUserId.value) return;

  const fingerprint = generateMsgFingerprint(payload);
  if (processedMsgMap.has(fingerprint)) return;
  processedMsgMap.set(fingerprint, Date.now());

  const isGroupMsg = payload.chatType === "group";

  // ✅ 防御层2：只接受来自已知好友或已知群组的消息
  //    列表未加载完成时不拦截（服务端已校验好友关系），避免刷新后误丢首条消息
  if (isGroupMsg) {
    const knownGroup = groupList.value.find(
      (g) => g.groupId === payload.groupId,
    );
    if (!knownGroup) {
      if (!groupListLoaded.value) {
        loadMyGroups(); // 列表尚未就位：接受消息并补拉群组列表
      } else {
        console.warn(
          "⚠️ 收到未知群组的消息，已丢弃: groupId=",
          payload.groupId,
        );
        return;
      }
    }
  } else {
    const knownUser =
      friendList.value.find((f) => f.friendId === payload.from) ||
      onlineUsers.value.find((u) => u.friendId === payload.from);
    if (!knownUser) {
      if (!friendListLoaded.value) {
        loadFriendList(); // 列表尚未就位：接受消息并补拉好友列表
      } else {
        console.warn("⚠️ 收到非好友的消息，已丢弃: from=", payload.from);
        return;
      }
    }
  }

  const targetId = isGroupMsg ? `group:${payload.groupId}` : payload.from || "";
  const targetName = isGroupMsg
    ? groupList.value.find((g) => g.groupId === payload.groupId)?.groupName ||
      "群聊"
    : (
        onlineUsers.value.find((u) => u.friendId === payload.from) ||
        friendList.value.find((f) => f.friendId === payload.from)
      )?.friendName;

  const isCurrentChat = isGroupMsg
    ? selectedGroup.value?.groupId === payload.groupId
    : selectedUser.value?.friendId === payload.from;

  if (!showRobotDialog.value || !isCurrentChat) {
    unreadCount.value++;
    if (!isGroupMsg) {
      userUnreadCounts.value.set(
        targetId,
        (userUnreadCounts.value.get(targetId) || 0) + 1,
      );
    }
    if (!showRobotDialog.value) {
      ElNotification({
        title: targetName || "新消息",
        message: payload.content || "",
        type: "info",
        duration: 3000,
        position: "top-right",
      });
    }
  }

  const newMessage: ChatMessage = {
    id: fingerprint,
    type: "ai",
    content: payload.content || "",
    fromUserId: isGroupMsg ? payload.from : undefined,
  };
  if (!messageCache.value.has(targetId)) messageCache.value.set(targetId, []);
  messageCache.value.get(targetId)!.push(newMessage);
  if (!chatHistoryUserIds.value.includes(targetId))
    chatHistoryUserIds.value.unshift(targetId);

  if (isGroupMsg && selectedGroup.value?.groupId === payload.groupId) {
    chatMessages.value.push(newMessage);
    scrollToBottom();
  } else if (!isGroupMsg && selectedUser.value?.friendId === payload.from) {
    chatMessages.value.push(newMessage);
    scrollToBottom();
  }
};

const handleStatusMessage = (payload: ChatEnvelopePayload) => {
  if (payload.action === "update" && payload.userId)
    updateUserStatus(payload.userId, payload.isActive || "");
  else if (payload.action === "subscribe_success") isSubscribed.value = true;
};

const handleFriendMessage = (payload: ChatEnvelopePayload) => {
  if (payload.action === "friend_request") {
    const request: Friend = {
      requestId: payload.requestId ?? 0,
      friendId: payload.from || "",
      friendName: payload.fromUsername || "",
      friendAvatar: payload.fromAvatar,
      remark: payload.msg,
      status: "待处理",
      updateTime: payload.createTime || new Date().toISOString(),
    };
    if (!friendRequests.value.some((r) => r.requestId === request.requestId)) {
      friendRequests.value.unshift(request);
    }
    ElNotification({
      title: "好友请求",
      message: `${payload.fromUsername || payload.from || ""} 请求添加你为好友`,
      type: "info",
      duration: 5000,
      position: "top-right",
    });
  } else if (payload.action === "friend_accept") {
    const matched = friendRequests.value.find(
      (r) => r.requestId === payload.requestId,
    );
    if (matched) matched.status = "已同意";
    ElMessage.success("对方已同意你的好友请求");
    loadFriendList();
  } else if (payload.action === "friend_reject") {
    const matched = friendRequests.value.find(
      (r) => r.requestId === payload.requestId,
    );
    if (matched) matched.status = "已拒绝";
    ElMessage.info("对方已拒绝你的好友请求");
  } else if (payload.action === "friend_request_result") {
    if (payload.success) {
      ElMessage.success(payload.message || "好友请求已发送");
      loadFriendRequests(); // ← 刷新请求列表，获取后端真实的 requestId
    } else {
      ElMessage.error(payload.message || "发送失败");
      // 移除乐观添加的本地记录
      friendRequests.value = friendRequests.value.filter(
        (r) => r.requestId !== 0,
      );
    }
  } else if (payload.action === "friend_accept_result") {
    if (payload.success) {
      ElMessage.success(payload.message || "已接受好友请求");
      loadFriendList();
      loadFriendRequests();
    } else {
      ElMessage.error(payload.message || "操作失败");
    }
  } else if (payload.action === "friend_reject_result") {
    if (payload.success) {
      ElMessage.success(payload.message || "已拒绝好友请求");
      loadFriendRequests();
    } else {
      ElMessage.error(payload.message || "操作失败");
    }
  }
};

// ========== 拖拽 ==========
const toggleRobotDialog = () => {
  if (!hasMoved.value) {
    showRobotDialog.value = !showRobotDialog.value;
    if (showRobotDialog.value) {
      unreadCount.value = 0;
      userUnreadCounts.value.clear();
      requestLastId.value = "";
      requestLastCreateTime.value = "";
      requestHasMore.value = true;
      loadFriendRequests();
      loadFriendList();
      loadMyGroups();
      if (
        lastMessageUser.value &&
        !selectedUser.value &&
        !selectedGroup.value
      ) {
        selectUser(lastMessageUser.value);
      } else if (selectedUser.value) {
        const cached = messageCache.value.get(selectedUser.value.friendId);
        chatMessages.value = cached ? [...cached] : [];
        nextTick(scrollToBottom);
      }
    }
  }
};

const handleDialogClose = () => {
  selectedUser.value = null;
  selectedGroup.value = null;
  groupMembers.value = [];
  memberTotal.value = 0;
  memberPage.value = 1;
  chatMessages.value = [];
  showChatSidebar.value = false;
};

// ========== 生命周期 ==========
onMounted(() => {
  currentUserId.value = userStore.userInfo?.userId || "";
  restorePosition();
  // ✅ 刷新后立即预加载好友/群组列表，避免首条消息因列表为空被丢弃
  loadFriendList();
  loadMyGroups();
  connectWs();
  cleanUpTimer = setInterval(() => {
    const now = Date.now();
    for (const [key, time] of processedMsgMap.entries()) {
      if (now - time > 5000) processedMsgMap.delete(key);
    }
  }, 5000);
});

watch(isConnected, (connected) => {
  if (connected) {
    isSubscribed.value = false;
    nextTick(subscribeUserStatus);
  }
});

onBeforeUnmount(() => {
  closeWsConnection();
  if (cleanUpTimer) clearInterval(cleanUpTimer);
});
</script>

<style scoped src="./AiChat.css"></style>

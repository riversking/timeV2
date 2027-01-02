import clientHttp from "@/services/clientHttp";

const API_PREFIX = "/api/im-server";

export interface PortalFriend {
  friendId: string;
  friendName?: string;
  friendAvatar?: string;
  remark?: string;
}

export interface PortalGroup {
  groupId: number | string;
  groupName?: string;
  groupAvatar?: string;
  groupDesc?: string;
  announcement?: string;
}

export interface PortalGroupMember {
  groupId: number;
  userId: string;
  username?: string;
  userAvatar?: string;
  role?: number;
}

export interface PortalChatHistoryItem {
  id: number | string;
  fromUserId?: string;
  toUserId?: string;
  groupId?: number;
  content?: string;
  sentTime?: string;
}

export function createPortalTicket() {
  return clientHttp
    .post(`${API_PREFIX}/wsTicket/createTicket`, {})
    .then((res) => res.data);
}

export function getPortalFriendList() {
  return clientHttp
    .post(`${API_PREFIX}/friend/getFriendList`, {})
    .then((res) => res.data);
}

export function getPortalFriendRequestPage(data?: {
  pageSize?: number;
  lastId?: number;
  lastCreateTime?: string;
}) {
  return clientHttp
    .post(`${API_PREFIX}/friend/getFriendRequestPage`, data || {})
    .then((res) => res.data);
}

export function getPortalMyGroups() {
  return clientHttp
    .post(`${API_PREFIX}/group/getMyGroups`, {})
    .then((res) => res.data);
}

export function getPortalGroupMembers(data: {
  groupId: number;
  currentPage: number;
  pageSize: number;
}) {
  return clientHttp
    .post(`${API_PREFIX}/group/getGroupMembers`, data)
    .then((res) => res.data);
}

export function getPortalChatHistory(data: {
  chatType: "private" | "group";
  targetId: string;
  beforeId?: number;
  pageSize?: number;
}) {
  return clientHttp
    .post(`${API_PREFIX}/message/getChatHistory`, data)
    .then((res) => res.data);
}

export function clearPortalChatHistory(data: {
  chatType: "private" | "group";
  targetId: string;
}) {
  return clientHttp
    .post(`${API_PREFIX}/message/clearChatHistory`, data)
    .then((res) => res.data);
}

export interface PortalConversationKey {
  chatType: "private" | "group";
  targetId: string;
}

export function getPortalUnreadCounts(conversations: PortalConversationKey[]) {
  return clientHttp
    .post(`${API_PREFIX}/message/unreadCounts`, { conversations })
    .then((res) => res.data);
}

export function markPortalConversationRead(chatType: "private" | "group", targetId: string) {
  return clientHttp
    .post(`${API_PREFIX}/message/markRead`, { chatType, targetId })
    .then((res) => res.data);
}

export function markPortalConversationsRead(conversations: PortalConversationKey[]) {
  return clientHttp
    .post(`${API_PREFIX}/message/markAllRead`, { conversations })
    .then((res) => res.data);
}

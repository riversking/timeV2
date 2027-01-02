import type { PortalFriend, PortalGroup } from "@/api/portalIm";
import type { ActiveChat, ChatMessage, ConversationItem, RecentConversation } from "@/types/portal/portalChatTypes";
import { dayLabel } from "./portalChat";

interface RecentConversationInput {
  lastMessages: Record<string, string>;
  lastTimes: Record<string, string>;
  lastMessageAt: Record<string, number>;
  unreadCounts: Record<string, number>;
  groups: PortalGroup[];
  peerProfiles: Map<string, PortalFriend>;
}

export function buildPeerProfiles(
  incomingPeers: Record<string, PortalFriend>,
  followers: PortalFriend[],
  friends: PortalFriend[],
): Map<string, PortalFriend> {
  const map = new Map<string, PortalFriend>();
  Object.values(incomingPeers).forEach((peer) => map.set(peer.friendId, peer));
  followers.forEach((peer) => map.set(peer.friendId, peer));
  friends.forEach((peer) => map.set(peer.friendId, peer));
  return map;
}

export function buildRecentConversations(input: RecentConversationInput): RecentConversation[] {
  const items: RecentConversation[] = [];
  for (const [key, lastMessage] of Object.entries(input.lastMessages)) {
    const timestamp = input.lastMessageAt[key] || 0;
    const unread = input.unreadCounts[key] || 0;
    if (key.startsWith("group:")) {
      const groupId = key.slice(6);
      const group = input.groups.find((item) => String(item.groupId) === groupId);
      if (!group) continue;
      items.push({
        key,
        type: "group",
        id: groupId,
        name: group.groupName || "群聊",
        avatar: group.groupAvatar,
        lastMessage,
        time: input.lastTimes[key] || "",
        timestamp,
        unread,
      });
    } else {
      const peer = input.peerProfiles.get(key) || {
        friendId: key,
        friendName: key,
        friendAvatar: "",
      };
      items.push({
        key,
        type: "private",
        id: peer.friendId,
        name: peer.friendName || "未知用户",
        avatar: peer.friendAvatar,
        lastMessage,
        time: input.lastTimes[key] || "",
        timestamp,
        unread,
      });
    }
  }
  return items.sort((a, b) => b.timestamp - a.timestamp);
}

export function buildConversationItems(messages: ChatMessage[]): ConversationItem[] {
  const items: ConversationItem[] = [];
  let lastDay = "";
  for (const msg of messages) {
    const label = dayLabel(msg.timestamp);
    if (label && label !== lastDay) {
      items.push({ kind: "sep", key: `sep-${label}-${msg.id}`, label });
      lastDay = label;
    }
    items.push({ kind: "msg", key: msg.id, msg });
  }
  return items;
}

export function senderNameFor(
  msg: ChatMessage,
  groupMemberNames: Record<string, string>,
): string {
  if (!msg.fromUserId) return "群成员";
  return groupMemberNames[msg.fromUserId] || msg.fromUserId;
}

export function msgAvatarSrcFor(
  msg: ChatMessage,
  activeChat: ActiveChat | null,
  groupMemberAvatars: Record<string, string>,
): string {
  if (activeChat?.type === "private") return activeChat.avatar || "";
  return (msg.fromUserId && groupMemberAvatars[msg.fromUserId]) || "";
}

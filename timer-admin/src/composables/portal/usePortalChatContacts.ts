import { ref, type Ref } from "vue";
import { getMySocial, getPortalProfile } from "@/api/portal";
import {
  getPortalChatHistory,
  getPortalMyGroups,
  getPortalUnreadCounts,
  type PortalChatHistoryItem,
  type PortalFriend,
  type PortalGroup,
} from "@/api/portalIm";
import { formatTime, groupKey, parseTimestamp } from "@/utils/portal/portalChat";

export function usePortalChatContacts(isClientLoggedIn: Ref<boolean>) {
  const friends = ref<PortalFriend[]>([]);
  const followers = ref<PortalFriend[]>([]);
  const groups = ref<PortalGroup[]>([]);
  const loadingFriends = ref(false);
  const loadingFollowers = ref(false);
  const loadingGroups = ref(false);
  const currentUserId = ref("");
  const unreadCounts = ref<Record<string, number>>({});
  const lastMessages = ref<Record<string, string>>({});
  const lastTimes = ref<Record<string, string>>({});
  const lastMessageAt = ref<Record<string, number>>({});
  let prefetchingRecent = false;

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

  const setLastMessage = (
    key: string,
    content: string,
    time: string,
    timestamp: number,
  ) => {
    lastMessages.value = { ...lastMessages.value, [key]: content };
    lastTimes.value = { ...lastTimes.value, [key]: time };
    lastMessageAt.value = { ...lastMessageAt.value, [key]: timestamp };
  };

  const loadProfile = () => {
    getPortalProfile()
      .then((res) => {
        if (res?.code === 200 && res.data?.portalUserId) {
          currentUserId.value = res.data.portalUserId;
        }
      })
      .catch(() => undefined);
  };

  interface SocialUserRow {
    userId?: string | number;
    userName?: string;
  }
  interface PortalGroupRow {
    groupId?: number | string;
    groupName?: string;
    groupAvatar?: string;
    avatar?: string;
    groupDesc?: string;
    description?: string;
    announcement?: string;
  }
  const mapFollowingUsers = (list: SocialUserRow[]): PortalFriend[] =>
    list
      .filter((item) => item?.userId !== undefined && item?.userId !== null)
      .map((item) => ({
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
    }).then((res) => {
      if (res?.code !== 200) return collected;
      const list = Array.isArray(res.data?.following) ? res.data.following : [];
      const next = [...collected, ...mapFollowingUsers(list)];
      const total = Number(res.data?.followingTotal || next.length);
      if (list.length === 0 || next.length >= total) return next;
      return loadFollowingPage(page + 1, next);
    });

  const loadFollowersPage = (
    page: number,
    collected: PortalFriend[],
  ): Promise<PortalFriend[]> =>
    getMySocial({
      followingPage: 1,
      followingPageSize: 1,
      followerPage: page,
      followerPageSize: 100,
    }).then((res) => {
      if (res?.code !== 200) return collected;
      const list = Array.isArray(res.data?.followers) ? res.data.followers : [];
      const next = [...collected, ...mapFollowingUsers(list)];
      const total = Number(res.data?.followersTotal || next.length);
      if (list.length === 0 || next.length >= total) return next;
      return loadFollowersPage(page + 1, next);
    });

  const loadFriends = () => {
    if (loadingFriends.value) return Promise.resolve();
    loadingFriends.value = true;
    return loadFollowingPage(1, [])
      .then((all) => {
        friends.value = all;
      })
      .catch(() => undefined)
      .finally(() => {
        loadingFriends.value = false;
      });
  };

  const loadFollowers = () => {
    if (loadingFollowers.value) return Promise.resolve();
    loadingFollowers.value = true;
    return loadFollowersPage(1, [])
      .then((all) => {
        followers.value = all;
      })
      .catch(() => undefined)
      .finally(() => {
        loadingFollowers.value = false;
      });
  };

  const loadGroups = () => {
    if (loadingGroups.value) return Promise.resolve();
    loadingGroups.value = true;
    return getPortalMyGroups()
      .then((res) => {
        if (res?.code === 200) {
          const list = res.data?.groups || [];
          const items: PortalGroupRow[] = Array.isArray(list) ? list : [];
          groups.value = items
            .filter((item): item is PortalGroupRow & { groupId: number | string } => item?.groupId !== undefined && item?.groupId !== null)
            .map((item) => ({
              groupId: item.groupId,
              groupName: item.groupName || "未命名群组",
              groupAvatar: item.groupAvatar || item.avatar || "",
              groupDesc: item.groupDesc || item.description || "",
              announcement: item.announcement || "",
            }));
        }
      })
      .catch(() => undefined)
      .finally(() => {
        loadingGroups.value = false;
      });
  };

  const prefetchRecentChats = () => {
    if (prefetchingRecent) return;
    const targetMap = new Map<string, { key: string; type: "private" | "group"; id: string }>();
    friends.value.forEach((friend) =>
      targetMap.set(friend.friendId, {
        key: friend.friendId,
        type: "private",
        id: friend.friendId,
      }),
    );
    followers.value.forEach((follower) =>
      targetMap.set(follower.friendId, {
        key: follower.friendId,
        type: "private",
        id: follower.friendId,
      }),
    );
    groups.value.forEach((group) =>
      targetMap.set(groupKey(group), {
        key: groupKey(group),
        type: "group",
        id: String(group.groupId),
      }),
    );
    const targets = [...targetMap.values()];
    if (!targets.length) return;
    prefetchingRecent = true;
    const unreadRequest = getPortalUnreadCounts(
      targets.map((target) => ({ chatType: target.type, targetId: target.id })),
    )
      .then((res) => {
        if (res?.code !== 200 || !res.data || typeof res.data !== "object") return;
        const next = { ...unreadCounts.value };
        Object.entries(res.data as Record<string, unknown>).forEach(([key, value]) => {
          const count = Number(value) || 0;
          if (count > 0) next[key] = count;
          else delete next[key];
        });
        unreadCounts.value = next;
      })
      .catch(() => undefined);
    Promise.allSettled([
      ...targets.map((target) =>
        getPortalChatHistory({
          chatType: target.type,
          targetId: target.id,
          pageSize: 1,
        })
          .then((res) => {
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
      unreadRequest,
    ]).finally(() => {
      prefetchingRecent = false;
    });
  };

  const refreshLists = () => {
    if (!isClientLoggedIn.value) return;
    Promise.allSettled([loadFriends(), loadFollowers(), loadGroups()]).then(prefetchRecentChats);
  };

  return {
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
  };
}

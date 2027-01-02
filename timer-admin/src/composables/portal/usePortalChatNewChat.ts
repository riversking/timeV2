import { computed, ref, type Ref } from "vue";
import { ElMessage } from "element-plus";
import type { PortalFriend, PortalGroup } from "@/api/portalIm";
import type { RecentConversation } from "@/types/portal/portalChatTypes";
import { matchesKeyword } from "@/utils/portal/portalChat";

export function usePortalChatNewChat(options: {
  isClientLoggedIn: Ref<boolean>;
  openLoginDialog: () => void;
  friends: Ref<PortalFriend[]>;
  followers: Ref<PortalFriend[]>;
  groups: Ref<PortalGroup[]>;
  loadingFriends: Ref<boolean>;
  loadingFollowers: Ref<boolean>;
  loadingGroups: Ref<boolean>;
  refreshLists: () => void;
  openFriendChat: (friend: PortalFriend) => void;
  openGroupChat: (group: PortalGroup) => void;
  isConnected: Ref<boolean>;
  sendWsMessage: (topic: string, payload: unknown) => void;
}) {
  const showNewChat = ref(false);
  const newChatKeyword = ref("");
  const showCreateGroup = ref(false);
  const groupNameInput = ref("");
  const selectedGroupIds = ref<string[]>([]);
  const creatingGroup = ref(false);
  const contextMenu = ref<{
    x: number;
    y: number;
    conv: RecentConversation;
  } | null>(null);

  const normalizedNewChatKeyword = computed(() => newChatKeyword.value.trim().toLowerCase());

  const newChatFriends = computed(() => {
    const q = normalizedNewChatKeyword.value;
    if (!q) return options.friends.value;
    return options.friends.value.filter((friend) =>
      matchesKeyword([friend.friendName, friend.remark, friend.friendId], q),
    );
  });

  const newChatFollowers = computed(() => {
    const q = normalizedNewChatKeyword.value;
    const friendIds = new Set(options.friends.value.map((friend) => friend.friendId));
    return options.followers.value
      .filter((follower) => !friendIds.has(follower.friendId))
      .filter((follower) =>
        !q || matchesKeyword([follower.friendName, follower.friendId], q),
      );
  });

  const newChatGroups = computed(() => {
    const q = normalizedNewChatKeyword.value;
    if (!q) return options.groups.value;
    return options.groups.value.filter((group) =>
      matchesKeyword(
        [group.groupName, group.groupDesc, group.announcement, String(group.groupId)],
        q,
      ),
    );
  });

  const hasNewChatResults = computed(
    () =>
      newChatFriends.value.length > 0 ||
      newChatFollowers.value.length > 0 ||
      newChatGroups.value.length > 0,
  );

  const newChatLoading = computed(
    () => options.loadingFriends.value || options.loadingFollowers.value || options.loadingGroups.value,
  );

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
    if (!options.isConnected.value) {
      ElMessage.warning("聊天连接中，请稍候");
      return;
    }
    if (creatingGroup.value) return;
    creatingGroup.value = true;
    options.sendWsMessage("group", {
      action: "create",
      name,
      userIds: selectedGroupIds.value,
    });
  };

  const openNewChatModal = () => {
    if (!options.isClientLoggedIn.value) {
      options.openLoginDialog();
      return;
    }
    showNewChat.value = true;
    newChatKeyword.value = "";
    options.refreshLists();
  };

  const closeNewChatModal = () => {
    showNewChat.value = false;
    newChatKeyword.value = "";
  };

  const startPrivateChat = (peer: PortalFriend) => {
    closeNewChatModal();
    options.openFriendChat(peer);
  };

  const startGroupChat = (group: PortalGroup) => {
    closeNewChatModal();
    options.openGroupChat(group);
  };

  const openCreateGroupFromNewChat = () => {
    closeNewChatModal();
    openCreateGroupModal();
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

  return {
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
  };
}

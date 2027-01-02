import { computed, ref, type Ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { getGroupMembers, getMyGroups } from "@/api/im";
import type { Friend, Group, GroupMember } from "@/types/im/imTypes";

interface GroupNotificationPayload {
  action?: string;
  success?: boolean;
  message?: string;
  groupId?: number;
  announcement?: string;
  prevAnnouncement?: string;
}

export function useImGroups(options: {
  sendWsMessage: (topic: string, payload: unknown) => void;
  currentUserId: Ref<string>;
  friendList: Ref<Friend[]>;
  clearChatMessages: () => void;
  selectGroup: (group: Group) => void | Promise<void>;
}) {
  const groupList = ref<Group[]>([]);
  const groupListLoaded = ref(false);
  const selectedGroup = ref<Group | null>(null);
  const groupMembers = ref<GroupMember[]>([]);
  const memberTotal = ref(0);
  const memberPage = ref(1);
  const memberPageSize = 50;
  const memberLoading = ref(false);
  const showCreateGroupDialog = ref(false);
  const showChatSidebar = ref(false);
  const groupAnnounceText = ref("");
  const showInviteDialog = ref(false);
  const inviteSelectedIds = ref<Set<string>>(new Set());
  const invitingMembers = ref(false);

  const isGroupOwner = computed(() => {
    if (!selectedGroup.value) return false;
    return selectedGroup.value.ownerId === options.currentUserId.value;
  });

  const isGroupAdmin = computed(() => {
    if (!selectedGroup.value) return false;
    const me = groupMembers.value.find((m) => m.userId === options.currentUserId.value);
    return me ? me.role >= 2 : false;
  });

  const availableInviteFriends = computed(() => {
    const memberIds = new Set(groupMembers.value.map((m) => m.userId));
    return options.friendList.value.filter((f) => !memberIds.has(f.friendId));
  });

  const loadMyGroups = async () => {
    try {
      const res = await getMyGroups({});
      if (res.code === 200) {
        groupList.value = Array.isArray(res.data.groups) ? res.data.groups : [];
        groupListLoaded.value = true;
      }
    } catch {
      /* silent */
    }
  };

  const loadGroupMembers = async (groupId: number, page = 1, append = false) => {
    memberLoading.value = true;
    try {
      const res = await getGroupMembers({
        groupId,
        currentPage: page,
        pageSize: memberPageSize,
      });
      if (res.code === 200) {
        const list = Array.isArray(res.data.groupMembers)
          ? res.data.groupMembers
          : [];
        groupMembers.value = append
          ? [
              ...groupMembers.value,
              ...list.filter(
                (m: GroupMember) =>
                  !groupMembers.value.some((x) => x.userId === m.userId),
              ),
            ]
          : list;
        memberTotal.value = Number(res.data.total || list.length);
        memberPage.value = page;
      }
    } catch {
      /* silent */
    } finally {
      memberLoading.value = false;
    }
  };

  const loadMoreMembers = () => {
    if (!selectedGroup.value || memberLoading.value) return;
    loadGroupMembers(selectedGroup.value.groupId, memberPage.value + 1, true);
  };

  const openCreateGroupDialog = () => {
    showCreateGroupDialog.value = true;
  };

  const openInviteDialog = () => {
    inviteSelectedIds.value = new Set();
    showInviteDialog.value = true;
  };

  const toggleInviteSelect = (friendId: string) => {
    const next = new Set(inviteSelectedIds.value);
    next.has(friendId) ? next.delete(friendId) : next.add(friendId);
    inviteSelectedIds.value = next;
  };

  const handleInviteMembers = async () => {
    if (!selectedGroup.value || inviteSelectedIds.value.size === 0) return;
    invitingMembers.value = true;
    try {
      options.sendWsMessage("group", {
        action: "invite",
        groupId: selectedGroup.value.groupId,
        userIds: [...inviteSelectedIds.value],
      });
      showInviteDialog.value = false;
    } catch {
      ElMessage.error("邀请失败");
    } finally {
      invitingMembers.value = false;
    }
  };

  const handleKickMember = async (userId: string, username: string) => {
    const group = selectedGroup.value;
    if (!group) return;
    try {
      await ElMessageBox.confirm(`确定要将 ${username} 踢出群组？`, "踢出成员", {
        type: "warning",
      });
    } catch {
      return;
    }
    options.sendWsMessage("group", {
      action: "kick",
      groupId: group.groupId,
      targetUserId: userId,
    });
  };

  const handleLeaveGroup = async () => {
    const group = selectedGroup.value;
    if (!group) return;
    try {
      await ElMessageBox.confirm("确定要退出该群组？", "退出群组", {
        type: "warning",
      });
    } catch {
      return;
    }
    options.sendWsMessage("group", { action: "leave", groupId: group.groupId });
    selectedGroup.value = null;
    options.clearChatMessages();
  };

  const handleDismissGroup = async () => {
    const group = selectedGroup.value;
    if (!group) return;
    try {
      await ElMessageBox.confirm(
        "确定要解散该群组？所有成员将被移除。",
        "解散群组",
        { type: "error" },
      );
    } catch {
      return;
    }
    options.sendWsMessage("group", { action: "dismiss", groupId: group.groupId });
    selectedGroup.value = null;
    options.clearChatMessages();
  };

  const handleAnnounce = () => {
    if (!selectedGroup.value || !groupAnnounceText.value.trim()) return;
    const prevAnnouncement = selectedGroup.value.announcement;
    options.sendWsMessage("group", {
      action: "announce",
      groupId: selectedGroup.value.groupId,
      announcement: groupAnnounceText.value.trim(),
      prevAnnouncement,
    });
    selectedGroup.value.announcement = groupAnnounceText.value.trim();
    groupAnnounceText.value = "";
  };

  const handleGroupNotification = async (payload: GroupNotificationPayload) => {
    const group = selectedGroup.value;
    switch (payload.action) {
      case "group_created":
        loadMyGroups();
        break;
      case "group_dismissed":
        if (group !== null && group.groupId === payload.groupId) {
          selectedGroup.value = null;
          options.clearChatMessages();
        }
        loadMyGroups();
        break;
      case "group_left":
      case "kicked_from_group":
        loadMyGroups();
        break;
      case "members_invited":
        if (group !== null && group.groupId === payload.groupId)
          loadGroupMembers(payload.groupId);
        break;
      case "group_announce":
        if (group !== null && group.groupId === payload.groupId) {
          group.announcement = payload.announcement;
          groupAnnounceText.value = payload.announcement || "";
        }
        loadMyGroups();
        break;
      case "group_create_result":
        if (payload.success) {
          ElMessage.success(payload.message || "群组创建成功");
          await loadMyGroups();
          if (payload.groupId && groupList.value.length > 0) {
            const newGroup = groupList.value.find(
              (g) => g.groupId === payload.groupId,
            );
            if (newGroup) options.selectGroup(newGroup);
          }
        } else {
          ElMessage.error(payload.message || "创建群组失败");
        }
        break;
      case "group_leave_result":
        if (payload.success) {
          ElMessage.success(payload.message || "已退出群组");
          loadMyGroups();
        } else {
          ElMessage.error(payload.message || "退出群组失败");
        }
        break;
      case "group_dismiss_result":
        if (payload.success) {
          ElMessage.success(payload.message || "群组已解散");
          loadMyGroups();
        } else {
          ElMessage.error(payload.message || "解散群组失败");
        }
        break;
      case "group_kick_result":
        if (payload.success) {
          ElMessage.success(payload.message || "已踢出成员");
          if (group !== null) loadGroupMembers(group.groupId);
        } else {
          ElMessage.error(payload.message || "踢人失败");
        }
        break;
      case "group_invite_result":
        if (payload.success) {
          ElMessage.success(payload.message || "邀请已发送");
          if (group !== null) loadGroupMembers(group.groupId);
        } else {
          ElMessage.error(payload.message || "邀请失败");
        }
        break;
      case "group_announce_result":
        if (payload.success) {
          ElMessage.success(payload.message || "公告已发布");
          loadMyGroups();
          if (selectedGroup.value) {
            groupAnnounceText.value = selectedGroup.value.announcement || "";
          }
        } else {
          ElMessage.error(payload.message || "发布公告失败");
          if (selectedGroup.value && payload.prevAnnouncement !== undefined) {
            selectedGroup.value.announcement = payload.prevAnnouncement;
            groupAnnounceText.value = payload.prevAnnouncement || "";
          }
        }
        break;
    }
  };

  return {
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
  };
}

import { ref } from "vue";
import { ElMessage } from "element-plus";
import { getFriendPage, getFriendRequestPage } from "@/api/im";
import type { Friend } from "@/types/im/imTypes";

export function useImFriends(options: {
  sendWsMessage: (topic: string, payload: unknown) => void;
}) {
  const friendList = ref<Friend[]>([]);
  const friendListLoaded = ref(false);
  const showAddFriendDialog = ref(false);
  const addingFriend = ref(false);
  const friendRequests = ref<Friend[]>([]);
  const acceptingRequestId = ref<number | null>(null);
  const requestLastId = ref("");
  const requestLastCreateTime = ref("");
  const requestHasMore = ref(true);
  const requestLoadingMore = ref(false);

  const handleAddFriend = (formData: { userId: string; remark: string }) => {
    addingFriend.value = true;
    try {
      options.sendWsMessage("friend", {
        action: "request",
        to: formData.userId,
        msg: formData.remark,
      });
      const localRequest: Friend = {
        requestId: 0,
        friendId: formData.userId,
        friendName: formData.userId,
        friendAvatar: "",
        status: "等待中",
        remark: formData.remark,
      };
      friendRequests.value.unshift(localRequest);
      showAddFriendDialog.value = false;
    } catch {
      ElMessage.error("发送失败");
    } finally {
      addingFriend.value = false;
    }
  };

  const acceptFriendRequest = async (requestId: number) => {
    acceptingRequestId.value = requestId;
    try {
      options.sendWsMessage("friend", { action: "accept", requestId });
      const request = friendRequests.value.find((r) => r.requestId === requestId);
      if (request) request.status = "已同意";
      await new Promise((resolve) => setTimeout(resolve, 500));
      await loadFriendList();
      await loadFriendRequests();
    } catch {
      ElMessage.error("操作失败");
    } finally {
      acceptingRequestId.value = null;
    }
  };

  const loadFriendRequests = async (append = false) => {
    try {
      if (append) requestLoadingMore.value = true;
      const response = await getFriendRequestPage({
        pageSize: 20,
        lastId: append ? requestLastId.value : 0,
        lastCreateTime: append ? requestLastCreateTime.value : "",
      });
      if (response.code === 200) {
        const list =
          response.data?.friendRequests ||
          response.data?.list ||
          response.data ||
          [];
        const items = Array.isArray(list) ? list : [];
        if (append) {
          const existingIds = new Set(
            friendRequests.value.map((r) => r.requestId),
          );
          friendRequests.value = [
            ...friendRequests.value,
            ...items.filter((i: Friend) => !existingIds.has(i.requestId)),
          ];
        } else {
          friendRequests.value = items;
        }
        if (items.length > 0) {
          const lastItem = items[items.length - 1];
          requestLastId.value = lastItem.requestId || lastItem.id || "";
          requestLastCreateTime.value = lastItem.createTime || "";
          requestHasMore.value = items.length >= 20;
        } else {
          requestHasMore.value = false;
        }
      }
    } catch {
      /* silent */
    } finally {
      requestLoadingMore.value = false;
    }
  };

  const loadMoreFriendRequests = () => {
    if (!requestLoadingMore.value && requestHasMore.value)
      loadFriendRequests(true);
  };

  const loadFriendList = async () => {
    try {
      const response = await getFriendPage();
      if (response.code === 200) {
        const list =
          response.data?.friendList || response.data?.list || response.data || [];
        friendList.value = Array.isArray(list) ? list : [];
        friendListLoaded.value = true;
      }
    } catch {
      /* silent */
    }
  };

  return {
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
  };
}

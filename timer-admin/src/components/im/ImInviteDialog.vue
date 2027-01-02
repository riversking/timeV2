<template>
  <!-- 邀请入群对话框 -->
  <el-dialog
    v-model="visible"
    title="邀请好友入群"
    width="420px"
    :close-on-click-modal="false"
  >
    <div class="select-friends-title">
      选择好友
      <span style="color: #909399; font-size: 12px"
        >(已选 {{ inviteSelectedIds.size }} 人)</span
      >
    </div>
    <el-scrollbar max-height="300px">
      <div
        v-for="friend in availableInviteFriends"
        :key="friend.friendId"
        class="select-friend-item"
        :class="{ selected: inviteSelectedIds.has(friend.friendId) }"
        @click="toggleInviteSelect(friend.friendId)"
      >
        <el-checkbox :model-value="inviteSelectedIds.has(friend.friendId)" />
        <el-avatar size="small" :src="friend.friendAvatar">
          {{ friend.friendName?.charAt(0) }}
        </el-avatar>
        <span>{{ friend.friendName }}</span>
      </div>
      <div v-if="availableInviteFriends.length === 0" class="loading-text">
        暂无可邀请的好友
      </div>
    </el-scrollbar>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :disabled="inviteSelectedIds.size === 0"
        :loading="invitingMembers"
        @click="handleInviteMembers"
      >
        邀请
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import type { Friend } from "@/types/im/imTypes";

const visible = defineModel<boolean>("visible", { required: true });

const props = defineProps<{
  availableInviteFriends: Friend[];
  inviteSelectedIds: Set<string>;
  invitingMembers: boolean;
  toggleInviteSelect: (friendId: string) => void;
  handleInviteMembers: () => void;
}>();
</script>

<style scoped src="./ImInviteDialog.css"></style>

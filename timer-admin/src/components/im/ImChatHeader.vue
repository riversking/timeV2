<template>
        <div class="chat-header">
          <span v-if="selectedGroup">
            群聊 <b>{{ selectedGroup.groupName }}</b>
            <span style="color: #909399; font-size: 12px">
              ({{ memberCount }}人)
            </span>
          </span>
          <span v-else-if="selectedUser"
            >与 <b>{{ selectedUser.friendName }}</b> 聊天中</span
          >
          <span v-else style="color: #909399">请选择一个用户开始聊天</span>
          <div class="header-actions">
            <el-tag
              v-if="isConnected"
              type="success"
              size="small"
              effect="plain"
              >已连接</el-tag
            >
            <el-tag v-else type="danger" size="small" effect="plain"
              >连接中...</el-tag
            >
            <el-button
              v-if="selectedGroup"
              size="small"
              text
              @click="$emit('toggleSidebar')"
            >
              <el-icon :size="18"><MoreFilled /></el-icon>
            </el-button>
          </div>
        </div>
</template>

<script setup lang="ts">
import { MoreFilled } from "@element-plus/icons-vue";
import type { Friend, Group } from "@/types/im/imTypes";

const props = defineProps<{
  selectedGroup: Group | null;
  selectedUser: Friend | null;
  memberCount: number;
  isConnected: boolean;
}>();

const emit = defineEmits<{
  toggleSidebar: [];
}>();
</script>

<style scoped src="./ImChatHeader.css"></style>

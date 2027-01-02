<template>

            <div
              v-for="(msg, index) in chatMessages"
              :key="msg.id || index"
              class="message-row"
              :class="msg.type"
            >
              <div v-if="msg.type === 'user'" class="msg-content user-msg">
                <el-avatar size="small" style="background: #409eff"
                  >我</el-avatar
                >
                <span class="msg-text">{{ msg.content }}</span>
              </div>
              <div v-else class="msg-content ai-msg">
                <el-avatar
                  size="small"
                  :src="
                    msg.fromUserId
                      ? groupMembers.find((m) => m.userId === msg.fromUserId)
                          ?.avatar || selectedGroup?.avatar
                      : selectedGroup?.avatar || selectedUser?.friendAvatar
                  "
                  >{{
                    msg.fromUserId
                      ? groupMembers
                          .find((m) => m.userId === msg.fromUserId)
                          ?.username?.charAt(0) || "?"
                      : selectedGroup?.groupName?.charAt(0) ||
                        selectedUser?.friendName?.charAt(0) ||
                        "AI"
                  }}</el-avatar
                >
                <span class="msg-text">{{ msg.content }}</span>
              </div>
            </div>
</template>

<script setup lang="ts">
import type { ChatMessage, Friend, Group, GroupMember } from "@/types/im/imTypes";

const props = defineProps<{
  chatMessages: ChatMessage[];
  groupMembers: GroupMember[];
  selectedGroup: Group | null;
  selectedUser: Friend | null;
}>();
</script>

<style scoped src="./ImMessageList.css"></style>

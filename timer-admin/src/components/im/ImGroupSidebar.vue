<template>
          <!-- 群聊侧边栏 -->
          <div
            v-if="selectedGroup"
            class="chat-sidebar"
            :class="{ open: showChatSidebar }"
          >
            <div class="sidebar-header">
              <span class="sidebar-title">群设置</span>
              <el-button size="small" text @click="showChatSidebar = false">
                <el-icon><Close /></el-icon>
              </el-button>
            </div>
            <div class="sidebar-body">
              <!-- 群成员 -->
              <div class="sidebar-section">
                <div class="sidebar-section-title">
                  群成员 ({{ memberTotal || groupMembers.length }})
                </div>
                <div class="member-list">
                  <div
                    v-for="member in groupMembers"
                    :key="member.userId"
                    class="member-item"
                  >
                    <el-avatar size="small" :src="member.avatar">
                      {{ member.username?.charAt(0) }}
                    </el-avatar>
                    <span class="member-name">{{ member.username }}</span>
                    <el-tag
                      v-if="member.role === 3"
                      type="danger"
                      size="small"
                      effect="plain"
                      >群主</el-tag
                    >
                    <el-tag
                      v-else-if="member.role === 2"
                      type="warning"
                      size="small"
                      effect="plain"
                      >管理员</el-tag
                    >
                    <el-button
                      v-if="
                        isGroupAdmin &&
                        member.userId !== currentUserId &&
                        member.role <
                          (groupMembers.find((m) => m.userId === currentUserId)
                            ?.role || 0)
                      "
                      size="small"
                      type="danger"
                      text
                      @click="handleKickMember(member.userId, member.username)"
                    >
                      踢出
                    </el-button>
                  </div>
                </div>
              <div
                  v-if="groupMembers.length < memberTotal"
                  class="member-load-more"
                >
                  <el-button text :loading="memberLoading" @click="loadMoreMembers">
                    加载更多
                  </el-button>
                </div>
              </div>

              <!-- 群公告 -->
              <div class="sidebar-section">
                <div class="sidebar-section-title">群公告</div>
                <div v-if="selectedGroup.announcement" class="announce-text">
                  {{ selectedGroup.announcement }}
                </div>
                <div class="announce-input-row">
                  <el-input
                    v-model="groupAnnounceText"
                    :placeholder="
                      selectedGroup.announcement
                        ? '修改公告...'
                        : '输入群公告...'
                    "
                    size="small"
                    @keyup.enter="handleAnnounce"
                  />
                  <el-button size="small" type="primary" @click="handleAnnounce"
                    >发布</el-button
                  >
                </div>
              </div>

              <!-- 操作 -->
              <div class="sidebar-section">
                <div class="sidebar-section-title">操作</div>
                <div class="action-buttons">
                  <el-button size="small" @click="openInviteDialog">
                    <el-icon><Plus /></el-icon> 邀请
                  </el-button>
                  <el-button
                    v-if="!isGroupOwner"
                    size="small"
                    type="warning"
                    @click="handleLeaveGroup"
                  >
                    退出群聊
                  </el-button>
                  <el-button
                    v-if="isGroupOwner"
                    size="small"
                    type="danger"
                    @click="handleDismissGroup"
                  >
                    解散群聊
                  </el-button>
                </div>
              </div>
            </div>
          </div>
</template>

<script setup lang="ts">
import type { Group, GroupMember } from "@/types/im/imTypes";

const showChatSidebar = defineModel<boolean>("showChatSidebar", { required: true });
const groupAnnounceText = defineModel<string>("groupAnnounceText", { required: true });

const props = defineProps<{
  selectedGroup: Group;
  groupMembers: GroupMember[];
  memberTotal: number;
  memberLoading: boolean;
  isGroupAdmin: boolean;
  isGroupOwner: boolean;
  currentUserId: string;
  handleKickMember: (userId: string, username: string) => void;
  loadMoreMembers: () => void;
  handleAnnounce: () => void;
  openInviteDialog: () => void;
  handleLeaveGroup: () => void;
  handleDismissGroup: () => void;
}>();
</script>

<style scoped src="./ImGroupSidebar.css"></style>

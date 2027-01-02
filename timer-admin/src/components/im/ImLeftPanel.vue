<template>
      <!-- 左侧Tab区域 -->
      <div class="left-panel">
        <el-tabs
          v-model="activeTab"
          type="border-card"
          class="full-height-tabs"
        >
          <!-- 聊天记录Tab -->
          <el-tab-pane label="聊天记录" name="chat">
            <el-scrollbar style="height: 460px">
              <div v-if="chatHistoryList.length === 0" class="empty-tip">
                暂无聊天记录
              </div>
              <div
                v-for="item in chatHistoryList"
                :key="item.userId"
                :class="['user-item', { active: isActiveChat(item.userId) }]"
                @click="selectChatHistoryUser(item.userId)"
              >
                <el-avatar size="small" :src="item.avatar">{{
                  item.username?.charAt(0)
                }}</el-avatar>
                <div class="friend-info">
                  <div>{{ item.username }}</div>
                  <div class="remark">{{ item.lastMessage }}</div>
                </div>
                <el-badge
                  :value="item.unreadCount"
                  :hidden="item.unreadCount === 0"
                  :max="99"
                  class="status-badge"
                />
              </div>
            </el-scrollbar>
          </el-tab-pane>

          <!-- 通讯录Tab -->
          <el-tab-pane name="friends">
            <template #label>
              <span>通讯录</span>
              <el-badge
                v-if="pendingRequestCount > 0"
                :value="pendingRequestCount"
                :max="99"
                class="tab-badge"
              />
            </template>
            <div style="padding: 10px">
              <el-button
                type="primary"
                size="small"
                style="width: 100%"
                @click="$emit('openAddFriend')"
              >
                <el-icon><Plus /></el-icon> 添加好友
              </el-button>
            </div>
            <el-scrollbar ref="friendListScrollbar" style="height: 380px">
              <!-- 好友请求折叠按钮 -->
              <div
                class="request-toggle"
                @click="showRequestList = !showRequestList"
              >
                <div class="toggle-left">
                  <el-icon
                    class="toggle-arrow"
                    :class="{ expanded: showRequestList }"
                  >
                    <ArrowRight />
                  </el-icon>
                  <span>已请求好友</span>
                  <el-badge
                    v-if="pendingRequestCount > 0"
                    :value="pendingRequestCount"
                    :max="99"
                    class="toggle-badge"
                  />
                </div>
                <span class="toggle-count"
                  >共 {{ friendRequests.length }} 条</span
                >
              </div>

              <!-- 好友请求列表（可折叠） -->
              <div v-show="showRequestList" class="request-section">
                <div
                  v-for="request in friendRequests"
                  :key="request.requestId || request.friendId"
                  class="request-item"
                >
                  <div class="request-info">
                    <el-avatar size="small" :src="request.friendAvatar">
                      {{ request.friendName?.charAt(0) }}
                    </el-avatar>
                    <div class="request-detail">
                      <div class="request-username">
                        {{ request.friendName }}
                      </div>
                      <div class="request-msg">{{ request.remark }}</div>
                    </div>
                  </div>
                  <el-button
                    v-if="request.status === '待处理'"
                    type="primary"
                    size="small"
                    :loading="acceptingRequestId === request.requestId"
                    @click="acceptFriendRequest(request.requestId)"
                  >
                    同意
                  </el-button>
                  <el-tag
                    v-else-if="request.status === '已同意'"
                    type="success"
                    size="small"
                  >
                    已添加
                  </el-tag>
                  <el-tag
                    v-else-if="request.status === '已拒绝'"
                    type="info"
                    size="small"
                  >
                    已拒绝
                  </el-tag>
                  <el-tag
                    v-else-if="request.status === '等待中'"
                    type="warning"
                    size="small"
                  >
                    等待中
                  </el-tag>
                </div>

                <div
                  v-if="requestHasMore"
                  class="load-more"
                  @click="loadMoreFriendRequests"
                >
                  <span v-if="requestLoadingMore">
                    <el-icon class="is-loading"><Loading /></el-icon>
                    加载中...
                  </span>
                  <span v-else>加载更多</span>
                </div>
                <div v-if="friendRequests.length === 0" class="loading-text">
                  暂无好友请求
                </div>
              </div>

              <!-- 已添加好友列表（按字母分组 + 右侧字母索引） -->
              <div class="friend-section">
                <div class="section-title">
                  已添加好友 ({{ friendList.length }})
                </div>

                <div v-if="friendList.length === 0" class="loading-text">
                  暂无好友
                </div>

                <div v-else class="friend-index-layout">
                  <div class="friend-groups">
                    <div
                      v-for="group in groupedFriends"
                      :key="group.letter"
                      :id="`friend-group-${group.letter}`"
                      class="group-block"
                    >
                      <div class="group-letter">{{ group.letter }}</div>
                      <div
                        v-for="friend in group.items"
                        :key="friend.friendId"
                        :class="[
                          'user-item',
                          {
                            active: selectedUser?.friendId === friend.friendId,
                          },
                        ]"
                        @click="selectUser(friend)"
                      >
                        <el-avatar size="small" :src="friend.friendAvatar">{{
                          friend.friendName?.charAt(0)
                        }}</el-avatar>
                        <div class="friend-info">
                          <div>{{ friend.friendName }}</div>
                          <div v-if="friend.remark" class="remark">
                            {{ friend.remark }}
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>

                  <div
                    class="letter-index-bar"
                    @touchstart.prevent="handleLetterTouchStart"
                    @touchmove.prevent="handleLetterTouchMove"
                    @touchend="activeLetter = ''"
                  >
                    <div
                      v-for="letter in alphabetIndex"
                      :key="letter"
                      class="letter-index-item"
                      :class="{ active: letter === activeLetter }"
                      @click="scrollToLetter(letter)"
                      @mouseenter="activeLetter = letter"
                      @mouseleave="activeLetter = ''"
                    >
                      {{ letter }}
                    </div>
                  </div>
                </div>
              </div>

              <!-- 群组列表 -->
              <div class="friend-section" style="margin-top: 12px">
                <div
                  style="
                    display: flex;
                    align-items: center;
                    justify-content: space-between;
                    padding: 8px 12px;
                    background: #fafafa;
                    border-bottom: 1px solid #ebeef5;
                  "
                >
                  <span
                    style="font-size: 12px; color: #909399; font-weight: 500"
                  >
                    群组 ({{ groupList.length }})
                  </span>
                  <el-button
                    size="small"
                    text
                    type="primary"
                    @click="openCreateGroupDialog"
                  >
                    <el-icon><Plus /></el-icon> 创建
                  </el-button>
                </div>
                <div v-if="groupList.length === 0" class="loading-text">
                  暂无群组
                </div>
                <div
                  v-for="group in groupList"
                  :key="group.groupId"
                  :class="[
                    'user-item',
                    { active: selectedGroup?.groupId === group.groupId },
                  ]"
                  @click="selectGroup(group)"
                >
                  <el-avatar size="small" :src="group.avatar">
                    {{ group.groupName?.charAt(0) }}
                  </el-avatar>
                  <div class="friend-info">
                    <div>{{ group.groupName }}</div>
                    <div class="remark">
                      {{ group.announcement || group.description || "" }}
                    </div>
                  </div>
                </div>
              </div>
            </el-scrollbar>
          </el-tab-pane>
        </el-tabs>
      </div>
</template>

<script setup lang="ts">
import { computed, ref } from "vue";
import type { Friend, Group } from "@/types/im/imTypes";

interface ChatHistoryItem {
  userId: string;
  username?: string;
  avatar?: string;
  lastMessage?: string;
  unreadCount: number;
}

interface FriendGroup {
  letter: string;
  items: Friend[];
}

const activeTab = defineModel<string>("activeTab", { required: true });

const props = defineProps<{
  chatHistoryList: ChatHistoryItem[];
  isActiveChat: (id: string) => boolean;
  pendingRequestCount: number;
  friendRequests: Friend[];
  acceptingRequestId: number | null;
  requestHasMore: boolean;
  requestLoadingMore: boolean;
  friendList: Friend[];
  groupedFriends: FriendGroup[];
  selectedUser: Friend | null;
  groupList: Group[];
  selectedGroup: Group | null;
  selectChatHistoryUser: (id: string) => void;
  acceptFriendRequest: (requestId: number) => void;
  loadMoreFriendRequests: () => void;
  selectUser: (user: Friend) => void;
  selectGroup: (group: Group) => void;
  openCreateGroupDialog: () => void;
}>();

const emit = defineEmits<{
  openAddFriend: [];
}>();

const showRequestList = ref(false);
const activeLetter = ref("");
const friendListScrollbar = ref<{ setScrollTop?: (top: number) => void } | null>(null);
const alphabetIndex = computed(() => props.groupedFriends.map((g) => g.letter));

function scrollToLetter(letter: string) {
  activeLetter.value = letter;
  const el = document.getElementById(`friend-group-${letter}`);
  if (el) el.scrollIntoView({ behavior: "smooth", block: "start" });
  setTimeout(() => {
    activeLetter.value = "";
  }, 800);
}

const updateLetterFromTouch = (touch: Touch) => {
  const target = document.elementFromPoint(touch.clientX, touch.clientY);
  if (target) {
    const letter = (target as HTMLElement).textContent?.trim();
    if (letter && alphabetIndex.value.includes(letter)) scrollToLetter(letter);
  }
};

const handleLetterTouchStart = (e: TouchEvent) => updateLetterFromTouch(e.touches[0]);
const handleLetterTouchMove = (e: TouchEvent) => updateLetterFromTouch(e.touches[0]);
</script>

<style scoped src="./ImLeftPanel.css"></style>

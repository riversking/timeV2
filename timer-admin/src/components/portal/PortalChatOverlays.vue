<template>
    <!-- 发起聊天弹窗 -->
    <div v-if="showNewChat" class="pc-modal-mask" @click.self="emit('close-new-chat')">
      <div class="pc-modal new-chat-modal">
        <header class="pc-modal-head">
          <span>发起聊天</span>
          <div class="new-chat-head-actions">
            <button type="button" class="modal-link" @click="emit('open-create-group')">创建群组</button>
            <button type="button" class="modal-close" @click="emit('close-new-chat')">×</button>
          </div>
        </header>
        <div class="pc-modal-search">
          <input
            :value="keyword" @input="onKeywordInput"
            type="text"
            placeholder="搜索好友、粉丝或群组"
          />
        </div>
        <div class="pc-modal-body">
          <div v-if="newChatLoading && !hasNewChatResults" class="list-empty">加载中...</div>
          <div v-else-if="!hasNewChatResults" class="list-empty">暂无可聊天的联系人</div>
          <template v-if="newChatFriends.length">
            <div class="modal-field-label">好友 <em>{{ newChatFriends.length }}</em></div>
            <div class="modal-friend-list">
              <div
                v-for="friend in newChatFriends"
                :key="'friend-' + friend.friendId"
                class="modal-friend-row new-chat-row"
                @click="emit('start-private-chat', friend)"
              >
                <div class="avatar modal-friend-avatar" :class="avatarClass(friend.friendId)">
                  <img v-if="friend.friendAvatar" :src="friend.friendAvatar" alt="" />
                  <span v-else>{{ initial(friend.friendName) }}</span>
                </div>
                <span class="modal-friend-name">{{ friend.friendName || "未知用户" }}</span>
                <span class="new-chat-chevron">›</span>
              </div>
            </div>
          </template>
          <template v-if="newChatFollowers.length">
            <div class="modal-field-label">粉丝 <em>{{ newChatFollowers.length }}</em></div>
            <div class="modal-friend-list">
              <div
                v-for="follower in newChatFollowers"
                :key="'follower-' + follower.friendId"
                class="modal-friend-row new-chat-row"
                @click="emit('start-private-chat', follower)"
              >
                <div class="avatar modal-friend-avatar" :class="avatarClass(follower.friendId)">
                  <img v-if="follower.friendAvatar" :src="follower.friendAvatar" alt="" />
                  <span v-else>{{ initial(follower.friendName) }}</span>
                </div>
                <span class="modal-friend-name">{{ follower.friendName || "未知用户" }}</span>
                <span class="new-chat-chevron">›</span>
              </div>
            </div>
          </template>
          <template v-if="newChatGroups.length">
            <div class="modal-field-label">群组 <em>{{ newChatGroups.length }}</em></div>
            <div class="modal-friend-list">
              <div
                v-for="group in newChatGroups"
                :key="'group-' + group.groupId"
                class="modal-friend-row new-chat-row"
                @click="emit('start-group-chat', group)"
              >
                <div
                  class="avatar modal-friend-avatar group-avatar"
                  :class="avatarClass('g' + group.groupId)"
                >
                  <img v-if="group.groupAvatar" :src="group.groupAvatar" alt="" />
                  <span v-else>{{ initial(group.groupName) }}</span>
                </div>
                <span class="modal-friend-name">{{ group.groupName || "未命名群组" }}</span>
                <span class="new-chat-chevron">›</span>
              </div>
            </div>
          </template>
        </div>
      </div>
    </div>

    <!-- 最近聊天右键菜单 -->
    <div
      v-if="contextMenu"
      class="ctx-mask"
      @click="emit('close-context-menu')"
      @contextmenu.prevent="emit('close-context-menu')"
    ></div>
    <div
      v-if="contextMenu"
      class="ctx-menu"
      :style="{ left: contextMenu.x + 'px', top: contextMenu.y + 'px' }"
    >
      <button
        type="button"
        class="ctx-item"
        @click="emit('delete-chat-record', contextMenu.conv)"
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 6h18" />
          <path d="M8 6V4h8v2" />
          <path d="M19 6l-1 14H6L5 6" />
          <path d="M10 11v6M14 11v6" />
        </svg>
        删除聊天记录
      </button>
    </div>

    <!-- 创建群组弹窗 -->
    <div v-if="showCreateGroup" class="pc-modal-mask" @click.self="emit('close-create-group')">
      <div class="pc-modal">
        <header class="pc-modal-head">
          <span>创建群组</span>
          <button type="button" class="modal-close" @click="emit('close-create-group')">×</button>
        </header>
        <div class="pc-modal-body">
          <div class="modal-field-label">群名称</div>
          <input
            :value="groupName" @input="onGroupNameInput"
            class="modal-input"
            type="text"
            maxlength="50"
            placeholder="请输入群名称"
            @keyup.enter="emit('submit-create-group')"
          />
          <div class="modal-field-label">
            选择好友
            <span class="select-count">已选 {{ selectedGroupIds.length }} 人</span>
          </div>
          <div v-if="!friends.length" class="list-empty">暂无好友可选，请先关注球迷吧</div>
          <div v-else class="modal-friend-list">
            <div
              v-for="friend in friends"
              :key="friend.friendId"
              class="modal-friend-row"
              :class="{ selected: selectedGroupIds.includes(friend.friendId) }"
              role="button"
              tabindex="0"
              @click="emit('toggle-group-friend', friend.friendId)"
              @keydown.enter.prevent="emit('toggle-group-friend', friend.friendId)"
              @keydown.space.prevent="emit('toggle-group-friend', friend.friendId)"
            >
              <span class="fake-checkbox" :class="{ checked: selectedGroupIds.includes(friend.friendId) }">✓</span>
              <div class="avatar modal-friend-avatar" :class="avatarClass(friend.friendId)">
                <img v-if="friend.friendAvatar" :src="friend.friendAvatar" alt="" />
                <span v-else>{{ initial(friend.friendName) }}</span>
              </div>
              <span class="modal-friend-name">{{ friend.friendName || "未知用户" }}</span>
            </div>
          </div>
        </div>
        <footer class="pc-modal-foot modal-foot-actions">
          <button type="button" class="modal-cancel" @click="emit('close-create-group')">取消</button>
          <button
            type="button"
            class="modal-primary"
            :disabled="!groupName.trim() || !selectedGroupIds.length || creatingGroup"
            @click="emit('submit-create-group')"
          >
            {{ creatingGroup ? "创建中..." : "创建群组" }}
          </button>
        </footer>
      </div>
    </div>
</template>

<script setup lang="ts">
import { computed } from "vue";
import { avatarClass, initial } from "@/utils/portal/chatFormat";

interface OverlayFriend {
  friendId: string;
  friendName?: string;
  friendAvatar?: string;
}

interface OverlayGroup {
  groupId: number | string;
  groupName?: string;
  groupAvatar?: string;
}

interface OverlayConversation {
  key: string;
  type: "private" | "group";
  id: string;
  name: string;
  avatar?: string;
  lastMessage: string;
  time: string;
  timestamp: number;
  unread: number;
}

const props = defineProps<{
  showNewChat: boolean;
  keyword: string;
  newChatLoading: boolean;
  hasNewChatResults: boolean;
  newChatFriends: OverlayFriend[];
  newChatFollowers: OverlayFriend[];
  newChatGroups: OverlayGroup[];
  contextMenu: { x: number; y: number; conv: OverlayConversation } | null;
  showCreateGroup: boolean;
  groupName: string;
  selectedGroupIds: string[];
  creatingGroup: boolean;
  friends: OverlayFriend[];
}>();

const emit = defineEmits<{
  (e: "close-new-chat"): void;
  (e: "open-create-group"): void;
  (e: "start-private-chat", peer: OverlayFriend): void;
  (e: "start-group-chat", group: OverlayGroup): void;
  (e: "close-context-menu"): void;
  (e: "delete-chat-record", conv: OverlayConversation): void;
  (e: "close-create-group"): void;
  (e: "toggle-group-friend", friendId: string): void;
  (e: "submit-create-group"): void;
  (e: "keyword-change", value: string): void;
  (e: "group-name-change", value: string): void;
}>();

const keyword = computed(() => props.keyword);
const groupName = computed(() => props.groupName);

function onKeywordInput(event: Event) {
  emit("keyword-change", (event.target as HTMLInputElement).value);
}

function onGroupNameInput(event: Event) {
  emit("group-name-change", (event.target as HTMLInputElement).value);
}
</script>


<style scoped src="./PortalChatOverlays.css"></style>

<template>
    <!-- 我的关注 -->
    <el-dialog
      v-model="visible"
      title="我的关注"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="following.length" class="user-list">
        <div v-for="u in following" :key="u.userId" class="user-row">
          <span class="u-avatar">{{ (u.userName || "U").charAt(0).toUpperCase() }}</span>
          <div class="u-info">
            <b>{{ u.userName }}</b>
            <span>{{ u.userId }}</span>
          </div>
          <el-button size="small" plain :loading="followLoadingId === u.userId" @click="toggleFollow(u.userId, u.userName || u.userId, true)">
            取消关注
          </el-button>
        </div>
      </div>
      <div v-if="following.length < (followingTotal || 0)" class="load-more">
        <el-button text :loading="loading" @click="loadMore">加载更多</el-button>
      </div>
      <el-empty v-if="!following.length" description="还没有关注任何人" :image-size="70" />
    </el-dialog>
</template>

<script setup lang="ts">
import type { PortalSocialUser } from "@/types/portal/portalEntities";
const visible = defineModel<boolean>("visible", { required: true });

const props = defineProps<{
  following: PortalSocialUser[];
  followingTotal: number;
  loading: boolean;
  followLoadingId: string;
  toggleFollow: (userId: string, userName: string, unfollow: boolean) => void;
  loadMore: () => void;
}>();
</script>

<style scoped src="./ProfileFollowingDialog.css"></style>

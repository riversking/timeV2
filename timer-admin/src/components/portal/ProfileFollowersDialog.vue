<template>
    <!-- 我的粉丝 -->
    <el-dialog
      v-model="visible"
      title="我的粉丝"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="followers.length" class="user-list">
        <div v-for="u in followers" :key="u.userId" class="user-row">
          <span class="u-avatar">{{ (u.userName || "U").charAt(0).toUpperCase() }}</span>
          <div class="u-info">
            <b>{{ u.userName }}</b>
            <span>{{ u.userId }}</span>
          </div>
          <el-button
            size="small"
            :type="u.followed ? 'info' : 'primary'"
            :plain="!!u.followed"
            :loading="followLoadingId === u.userId"
            @click="toggleFollow(u.userId, u.userName || u.userId, !!u.followed)"
          >
            {{ u.followed ? "已关注" : "回关" }}
          </el-button>
        </div>
      </div>
      <div v-if="followers.length < (followersTotal || 0)" class="load-more">
        <el-button text :loading="loading" @click="loadMore">加载更多</el-button>
      </div>
      <el-empty v-if="!followers.length" description="还没有粉丝，去发现更多球迷吧" :image-size="70" />
    </el-dialog>
</template>

<script setup lang="ts">
import type { PortalSocialUser } from "@/types/portal/portalEntities";
const visible = defineModel<boolean>("visible", { required: true });

const props = defineProps<{
  followers: PortalSocialUser[];
  followersTotal: number;
  loading: boolean;
  followLoadingId: string;
  toggleFollow: (userId: string, userName: string, unfollow: boolean) => void;
  loadMore: () => void;
}>();
</script>

<style scoped src="./ProfileFollowersDialog.css"></style>

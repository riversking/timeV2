<template>
    <!-- 发现用户 -->
    <el-dialog
      v-model="visible"
      title="发现球迷"
      width="560px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div class="discover-search">
        <el-input
          v-model="keyword"
          placeholder="搜索用户名 / 昵称"
          clearable
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">搜索</el-button>
      </div>

      <div v-loading="loading" class="user-list discover-list">
        <div v-for="u in users" :key="u.portalUserId" class="user-row">
          <span class="u-avatar">{{ (u.nickname || u.username || "U").charAt(0).toUpperCase() }}</span>
          <div class="u-info">
            <b>{{ u.nickname || u.username }}</b>
            <span>@{{ u.username }}</span>
          </div>
          <el-button
            size="small"
            :type="isFollowing(u.portalUserId) ? 'info' : 'primary'"
            :plain="isFollowing(u.portalUserId)"
            :loading="followLoadingId === u.portalUserId"
            @click="toggleFollow(u.portalUserId, u.nickname || u.username || u.portalUserId, false)"
          >
            {{ isFollowing(u.portalUserId) ? "已关注" : "关注" }}
          </el-button>
        </div>
        <el-empty
          v-if="!loading && !users.length"
          description="没有找到其他球迷"
          :image-size="70"
        />
      </div>

      <el-pagination
        v-if="total > pageSize"
        v-model:current-page="discoverPage"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        small
        class="discover-pager"
        @current-change="loadPage"
      />
    </el-dialog>
</template>

<script setup lang="ts">
import type { DiscoverUser } from "@/types/portal/portalEntities";
const visible = defineModel<boolean>("visible", { required: true });
const keyword = defineModel<string>("keyword", { required: true });
const discoverPage = defineModel<number>("discoverPage", { required: true });

const props = defineProps<{
  loading: boolean;
  users: DiscoverUser[];
  total: number;
  pageSize: number;
  followLoadingId: string;
  isFollowing: (id: string) => boolean;
  toggleFollow: (userId: string, userName: string, forceUnfollow: boolean) => void;
  search: () => void;
  loadPage: (page: number) => void;
}>();
</script>

<style scoped src="./ProfileDiscoverDialog.css"></style>

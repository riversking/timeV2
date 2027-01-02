<template>
          <article
            class="moment-card"
            @click="$emit('open', moment)"
          >
            <header class="moment-head">
              <span class="avatar">{{ initial(moment.userName || moment.userId) }}</span>
              <div class="moment-meta">
                <span class="moment-author">{{ moment.userName || moment.userId }}</span>
                <span class="moment-sub">
                  <span class="moment-time">{{ relativeTime(moment.createTime) }}</span>
                  <span v-if="moment.status === 'PENDING_REVIEW'" class="moment-status pending">
                    审核中
                  </span>
                  <span
                    v-else-if="moment.status === 'REJECTED'"
                    class="moment-status rejected"
                    :title="moment.rejectReason || '审核未通过'"
                  >
                    未通过
                  </span>
                  <button
                    v-if="communityLabel(moment.teamId)"
                    class="moment-community"
                    @click.stop="$emit('openCommunity', moment.teamId)"
                  >
                    {{ communityLabel(moment.teamId) }}
                  </button>
                </span>
              </div>
              <button
                v-if="!isMine(moment)"
                class="author-follow"
                :class="{ followed: isFollowing(moment.userId) }"
                :disabled="socialUpdatingId === moment.userId"
                @click.stop="$emit('toggleFollow', moment.userId, moment.userName)"
              >
                {{ isFollowing(moment.userId) ? "已关注" : "+ 关注" }}
              </button>
              <el-popconfirm
                v-if="isMine(moment)"
                title="确定删除这条动态吗？"
                confirm-button-text="删除"
                cancel-button-text="取消"
                @confirm="$emit('delete', moment)"
              >
                <template #reference>
                  <button class="delete-btn" title="删除动态" @click.stop>
                    <el-icon :size="15"><Delete /></el-icon>
                  </button>
                </template>
              </el-popconfirm>
            </header>

            <p v-if="moment.content" class="moment-content">{{ moment.content }}</p>

            <div
              v-if="imageList(moment).length"
              class="moment-images"
              :class="{ single: imageList(moment).length === 1 }"
              @click.stop
            >
              <div
                v-for="(url, index) in feedImages(moment)"
                :key="`${url}-${index}`"
                class="moment-image-wrap"
              >
                <el-image
                  :src="url"
                  :preview-src-list="imageList(moment)"
                  :initial-index="index"
                  fit="cover"
                  lazy
                  class="moment-image"
                >
                  <template #error>
                    <div class="image-error">图片加载失败</div>
                  </template>
                </el-image>
                <span
                  v-if="index === 2 && imageList(moment).length > 3"
                  class="image-more"
                >
                  +{{ imageList(moment).length - 3 }}
                </span>
              </div>
            </div>

            <footer class="moment-actions" @click.stop>
              <button
                class="moment-action"
                title="分享"
                :aria-label="Number(moment.shareCount) > 0 ? `分享 ${moment.shareCount}` : '分享'"
                @click="$emit('share', moment)"
              >
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor"
                     stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <circle cx="18" cy="5" r="3" />
                  <circle cx="6" cy="12" r="3" />
                  <circle cx="18" cy="19" r="3" />
                  <path d="m8.6 10.5 6.8-4M8.6 13.5l6.8 4" />
                </svg>
                <span v-if="Number(moment.shareCount) > 0" class="action-count">{{ moment.shareCount }}</span>
              </button>
              <button
                class="moment-action"
                :class="{ active: moment.liked }"
                :disabled="likeUpdatingId === moment.id"
                :title="moment.liked ? '取消点赞' : '点赞'"
                :aria-label="Number(moment.likeCount) > 0 ? `${moment.liked ? '取消点赞' : '点赞'} ${moment.likeCount}` : moment.liked ? '取消点赞' : '点赞'"
                @click="$emit('like', moment)"
              >
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor"
                     stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="M7 10v11H4a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1h3Z" />
                  <path d="M7 10l4-7a2 2 0 0 1 2 2v4h5.2a2 2 0 0 1 2 2.4l-1.2 7A2 2 0 0 1 17 20H7" />
                </svg>
                <span v-if="Number(moment.likeCount) > 0" class="action-count">{{ moment.likeCount }}</span>
              </button>
              <button
                class="moment-action"
                title="评论"
                :aria-label="Number(moment.commentCount) > 0 ? `评论 ${moment.commentCount}` : '评论'"
                @click="$emit('comment', moment)"
              >
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor"
                     stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="M21 12a8 8 0 0 1-8 8H8l-5 3 1.5-5A8 8 0 1 1 21 12Z" />
                </svg>
                <span v-if="Number(moment.commentCount) > 0" class="action-count">{{ moment.commentCount }}</span>
              </button>
            </footer>
          </article>
</template>

<script setup lang="ts">
import { Delete } from "@element-plus/icons-vue";
import type { MomentItem } from "@/types/portal/portalMomentTypes";

const props = defineProps<{
  moment: MomentItem;
  likeUpdatingId: string | number | null;
  socialUpdatingId: string | null;
  relativeTime: (value?: string | null) => string;
  communityLabel: (teamId?: number) => string;
  isMine: (moment: MomentItem) => boolean;
  isFollowing: (userId: string) => boolean;
  imageList: (moment: MomentItem) => string[];
  feedImages: (moment: MomentItem) => string[];
}>();

const emit = defineEmits<{
  open: [moment: MomentItem];
  openCommunity: [teamId?: number];
  toggleFollow: [userId: string, userName: string];
  delete: [moment: MomentItem];
  share: [moment: MomentItem];
  like: [moment: MomentItem];
  comment: [moment: MomentItem];
}>();

function initial(name?: string | null) {
  return (name || "U").charAt(0).toUpperCase();
}
</script>

<style scoped src="./MomentFeedCard.css"></style>

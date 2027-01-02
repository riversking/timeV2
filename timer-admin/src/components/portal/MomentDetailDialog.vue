<template>
    <!-- 动态详情：完整内容 + 全部图片 + 分享人 + 评论（可回复他人评论） -->
    <el-dialog
      v-model="visible"
      width="720px"
      align-center
      append-to-body
      class="moment-detail-dialog"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="dialog-title">
          <span class="logo-dot"></span>
          动态详情
        </div>
      </template>

      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detailMoment">
          <header class="detail-head">
            <span class="avatar">{{ initial(detailMoment.userName || detailMoment.userId) }}</span>
            <div class="detail-meta">
              <span class="detail-author">{{ detailMoment.userName || detailMoment.userId }}</span>
              <span class="detail-sub">
                {{ relativeTime(detailMoment.createTime) }}
                <span v-if="communityLabel(detailMoment.teamId)" class="detail-community">
                  {{ communityLabel(detailMoment.teamId) }}
                </span>
              </span>
            </div>
            <button
              v-if="!isMine(detailMoment)"
              class="author-follow"
              :class="{ followed: isFollowing(detailMoment.userId) }"
              :disabled="socialUpdatingId === detailMoment.userId"
              @click="toggleUserFollow(detailMoment.userId, detailMoment.userName)"
            >
              {{ isFollowing(detailMoment.userId) ? "已关注" : "+ 关注" }}
            </button>
          </header>

          <p v-if="detailMoment.content" class="detail-content">{{ detailMoment.content }}</p>

          <div
            v-if="imageList(detailMoment).length"
            class="detail-images"
            :class="{ single: imageList(detailMoment).length === 1 }"
          >
            <el-image
              v-for="(url, index) in imageList(detailMoment)"
              :key="`${url}-${index}`"
              :src="url"
              :preview-src-list="imageList(detailMoment)"
              :initial-index="index"
              fit="cover"
              lazy
              class="detail-image"
            >
              <template #error>
                <div class="image-error">图片加载失败</div>
              </template>
            </el-image>
          </div>

          <div class="detail-stats">
            <span>点赞 {{ Number(detailMoment.likeCount || 0) }}</span>
            <span>评论 {{ Number(detailMoment.commentCount || 0) }}</span>
            <span>分享 {{ Number(detailMoment.shareCount || 0) }}</span>
          </div>

          <div class="detail-tabs" role="tablist">
            <button
              class="detail-tab"
              :class="{ active: detailTab === 'share' }"
              role="tab"
              :aria-selected="detailTab === 'share'"
              @click="detailTab = 'share'"
            >
              分享
              <span class="detail-tab-count">{{ Number(detailMoment.shareCount || 0) }}</span>
            </button>
            <button
              class="detail-tab"
              :class="{ active: detailTab === 'comment' }"
              role="tab"
              :aria-selected="detailTab === 'comment'"
              @click="detailTab = 'comment'"
            >
              评论
              <span class="detail-tab-count">{{ commentTotal }}</span>
            </button>
          </div>

          <div v-show="detailTab === 'share'" class="detail-tab-panel">
            <div v-if="detailShareUsers.length" class="sharer-list">
              <span
                v-for="user in detailShareUsers"
                :key="user.userId"
                class="sharer-chip"
              >
                <span class="sharer-avatar">{{ initial(user.userName || user.userId) }}</span>
                {{ user.userName || user.userId }}
              </span>
            </div>
            <p v-else class="detail-empty">还没有人分享</p>
          </div>

          <section v-show="detailTab === 'comment'" class="detail-comments">
            <div v-loading="commentLoading" class="comment-list">
              <div v-for="comment in comments" :key="comment.id" class="comment-thread">
                <div
                  class="comment-item"
                  :class="{ clickable: canReply(comment) }"
                  @click="startReply(comment)"
                >
                  <span class="avatar comment-avatar">
                    {{ initial(comment.userName || comment.userId) }}
                  </span>
                  <div class="comment-main">
                    <div class="comment-meta">
                      <span class="comment-author">{{ comment.userName || comment.userId }}</span>
                      <span class="comment-time">{{ relativeTime(comment.createTime) }}</span>
                    </div>
                    <p class="comment-text">
                      <span v-if="comment.replyToUserName" class="reply-prefix">
                        回复 @{{ comment.replyToUserName }}：
                      </span>{{ comment.content }}
                    </p>
                  </div>
                </div>

                <div v-if="comment.replies?.length" class="comment-replies">
                  <div
                    v-for="reply in comment.replies"
                    :key="reply.id"
                    class="comment-item comment-reply"
                    :class="{ clickable: canReply(reply) }"
                    @click.stop="startReply(reply)"
                  >
                    <span class="avatar comment-avatar reply-avatar">
                      {{ initial(reply.userName || reply.userId) }}
                    </span>
                    <div class="comment-main">
                      <div class="comment-meta">
                        <span class="comment-author">{{ reply.userName || reply.userId }}</span>
                        <span class="comment-time">{{ relativeTime(reply.createTime) }}</span>
                      </div>
                      <p class="comment-text">
                        <span v-if="reply.replyToUserName" class="reply-prefix">
                          回复 @{{ reply.replyToUserName }}：
                        </span>{{ reply.content }}
                      </p>
                    </div>
                  </div>
                </div>
              </div>
              <p v-if="!commentLoading && !comments.length" class="comment-empty">
                还没有评论，来说两句吧
              </p>
              <button
                v-if="comments.length < commentTopTotal"
                class="comment-more"
                :disabled="commentLoading"
                @click="loadCommentPage(false)"
              >
                加载更多
              </button>
            </div>

            <div class="detail-compose">
              <div v-if="replyTarget" class="reply-chip">
                <span>回复 @{{ replyTarget.userName || replyTarget.userId }}</span>
                <button class="reply-chip-close" title="取消回复" @click="cancelReply">×</button>
              </div>
              <div class="comment-compose">
                <el-input
                  ref="commentInputRef"
                  v-model="commentContent"
                  type="textarea"
                  :rows="2"
                  :maxlength="MAX_COMMENT"
                  show-word-limit
                  resize="none"
                  :placeholder="commentPlaceholder"
                  :disabled="!isClientLoggedIn"
                  @keydown.enter.exact.prevent="submitDetailComment"
                />
                <el-button
                  class="comment-submit"
                  type="primary"
                  :loading="commentSubmitting"
                  @click="submitDetailComment"
                >
                  {{ isClientLoggedIn ? "发送" : "登录" }}
                </el-button>
              </div>
            </div>
          </section>
        </template>
        <el-empty v-else-if="!detailLoading" description="动态加载失败，请稍后再试" />
      </div>
    </el-dialog>
</template>

<script setup lang="ts">
import { ref } from "vue";
import type { CommentItem, MomentItem, MomentShareUser } from "@/types/portal/portalMomentTypes";

const MAX_COMMENT = 500;

const visible = defineModel<boolean>("visible", { required: true });
const detailTab = defineModel<"share" | "comment">("detailTab", { required: true });
const commentContent = defineModel<string>("commentContent", { required: true });

const props = defineProps<{
  detailLoading: boolean;
  detailMoment: MomentItem | null;
  detailShareUsers: MomentShareUser[];
  comments: CommentItem[];
  commentTotal: number;
  commentTopTotal: number;
  commentLoading: boolean;
  commentSubmitting: boolean;
  replyTarget: CommentItem | null;
  commentPlaceholder: string;
  isClientLoggedIn: boolean;
  socialUpdatingId: string | null;
  relativeTime: (value?: string | null) => string;
  communityLabel: (teamId?: number) => string;
  isMine: (moment: MomentItem) => boolean;
  isFollowing: (userId: string) => boolean;
  toggleUserFollow: (userId: string, userName: string) => unknown;
  imageList: (moment: MomentItem) => string[];
  canReply: (comment: CommentItem) => boolean;
  startReply: (comment: CommentItem) => void;
  cancelReply: () => void;
  loadCommentPage: (reset: boolean) => void;
  submitDetailComment: () => void;
}>();

const commentInputRef = ref<{ focus: () => void } | null>(null);

function initial(name?: string | null) {
  return (name || "U").charAt(0).toUpperCase();
}

function focusCommentInput() {
  commentInputRef.value?.focus();
}

defineExpose({ focusCommentInput });
</script>

<style scoped src="./MomentDetailDialog.css"></style>

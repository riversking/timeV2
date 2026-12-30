<template>
  <div class="portal-moments">
    <div class="page-header">
      <div>
        <h1 class="page-title">球迷动态</h1>
        <p class="page-sub">分享你的 NBA 时刻</p>
      </div>
      <span v-if="total > 0" class="moment-count">共 {{ total }} 条</span>
    </div>

    <div class="moments-layout">
      <!-- 左侧：关注统计 / 社区 / 推荐 -->
      <aside class="left-rail">
        <section class="side-card follow-card">
          <div class="side-head">
            <h3>我的关注</h3>
            <span v-if="!isClientLoggedIn" class="side-more">登录后查看</span>
          </div>
          <div class="follow-stats">
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? myCommunityIds.length : "—" }}</span>
              <span class="follow-label">球队</span>
            </div>
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? followingTotal : "—" }}</span>
              <span class="follow-label">关注的人</span>
            </div>
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? followersCount : "—" }}</span>
              <span class="follow-label">粉丝</span>
            </div>
          </div>
        </section>

        <section class="side-card">
          <div class="side-head">
            <h3>球队社区</h3>
            <button v-if="activeCommunity" class="side-more side-reset" @click="exitCommunity">
              全部动态
            </button>
          </div>
          <div v-loading="teamsLoading" class="community-list scrollable">
            <div
              v-for="team in teams"
              :key="team.teamId"
              class="community-row"
              :class="{ active: isActiveCommunity(team.teamId) }"
              @click="openCommunity(team)"
            >
              <img :src="teamLogo(team)" class="team-logo" alt="" @error="onImgError" />
              <span class="community-name">{{ team.name }}</span>
              <button
                class="follow-toggle"
                :class="{ followed: isCommunityJoined(team.teamId) }"
                :disabled="communityUpdating === Number(team.teamId)"
                @click.stop="toggleCommunity(team)"
              >
                {{ isCommunityJoined(team.teamId) ? "已加入" : "+ 加入" }}
              </button>
            </div>
            <p v-if="!teamsLoading && !teams.length" class="side-empty">暂无球队数据</p>
          </div>
        </section>

        <section class="side-card">
          <div class="side-head">
            <h3>热门推荐</h3>
            <router-link to="/portal/news" class="side-more">更多 →</router-link>
          </div>
          <div v-loading="newsLoading" class="hot-list">
            <button
              v-for="(news, index) in hotNews"
              :key="news.link || index"
              class="hot-item"
              @click="openNews(news)"
            >
              <span class="hot-index" :class="{ top: index < 3 }">{{ index + 1 }}</span>
              <span class="hot-body">
                <span class="hot-title">{{ news.title }}</span>
                <span class="hot-time">{{ newsTime(news.published) }}</span>
              </span>
            </button>
            <p v-if="!newsLoading && !hotNews.length" class="side-empty">暂无推荐内容</p>
          </div>
        </section>
      </aside>

      <!-- 中间：动态流 -->
      <main class="moments-feed">
        <div v-if="activeCommunity" class="community-view">
          <img
            class="community-view-logo"
            :src="teamLogo(activeCommunity)"
            alt=""
            @error="onImgError"
          />
          <div class="community-view-main">
            <div class="community-view-title">{{ activeCommunity.name }}社区</div>
            <div class="community-view-sub">{{ total }} 篇文章</div>
          </div>
          <div class="community-view-actions">
            <button class="community-view-publish" @click="handlePublishEntry">发布到社区</button>
            <button
              class="follow-toggle"
              :class="{ followed: isCommunityJoined(activeCommunity.teamId) }"
              :disabled="communityUpdating === Number(activeCommunity.teamId)"
              @click="toggleCommunity(activeCommunity)"
            >
              {{ isCommunityJoined(activeCommunity.teamId) ? "已加入" : "+ 加入社区" }}
            </button>
            <button class="community-view-exit" @click="exitCommunity">全部动态</button>
          </div>
        </div>

        <div v-loading="loading" class="moment-list">
          <article
            v-for="moment in moments"
            :key="moment.id"
            class="moment-card"
            @click="openDetail(moment)"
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
                    @click.stop="openCommunityById(moment.teamId)"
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
                @click.stop="toggleUserFollow(moment.userId, moment.userName)"
              >
                {{ isFollowing(moment.userId) ? "已关注" : "+ 关注" }}
              </button>
              <el-popconfirm
                v-if="isMine(moment)"
                title="确定删除这条动态吗？"
                confirm-button-text="删除"
                cancel-button-text="取消"
                @confirm="handleDelete(moment)"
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
                aria-label="分享"
                @click="shareMoment(moment)"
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
                aria-label="点赞"
                @click="handleLike(moment)"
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
                aria-label="评论"
                @click="openQuickComment(moment)"
              >
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor"
                     stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="M21 12a8 8 0 0 1-8 8H8l-5 3 1.5-5A8 8 0 1 1 21 12Z" />
                </svg>
                <span v-if="Number(moment.commentCount) > 0" class="action-count">{{ moment.commentCount }}</span>
              </button>
            </footer>
          </article>
        </div>

        <el-empty
          v-if="!loading && !moments.length"
          :description="activeCommunity ? '该社区还没有文章，来发第一篇吧' : '还没有动态，来发第一条吧'"
        />

        <div v-if="moments.length" class="load-more">
          <el-button v-if="hasMore" :loading="loadingMore" @click="loadPage(false)">
            加载更多
          </el-button>
          <span v-else class="load-end">— 没有更多了 —</span>
        </div>
      </main>

      <!-- 右侧：身份与发布入口 -->
      <aside class="right-rail">
        <div class="user-card">
          <span class="avatar">{{ avatarText }}</span>
          <span class="user-name">{{ isClientLoggedIn ? clientUsername : "未登录" }}</span>
          <span class="user-hint">
            {{ isClientLoggedIn ? "分享你的 NBA 时刻" : "登录后参与互动" }}
          </span>
        </div>
        <el-button class="publish-entry" type="primary" @click="handlePublishEntry">
          <el-icon><EditPen /></el-icon>
          <span>{{ activeCommunity ? "发布到社区" : "发布动态" }}</span>
        </el-button>
        <p class="rail-tip">支持文字与图片链接，最多 9 张图片</p>
      </aside>
    </div>

    <!-- 发布弹窗 -->
    <el-dialog
      v-model="composeVisible"
      width="560px"
      align-center
      class="compose-dialog"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="dialog-title">
          <span class="logo-dot"></span>
          {{ activeCommunity ? `发布到${activeCommunity.name}社区` : "发布动态" }}
        </div>
      </template>

      <div v-if="activeCommunity" class="compose-community">
        <span class="compose-community-label">发布到</span>
        <span class="compose-team">
          <img
            v-if="teamLogo(activeCommunity)"
            :src="teamLogo(activeCommunity)"
            alt=""
            @error="onImgError"
          />
          {{ activeCommunity.name }}社区
        </span>
      </div>

      <el-input
        v-model="content"
        type="textarea"
        :rows="5"
        :maxlength="MAX_CONTENT"
        show-word-limit
        resize="none"
        placeholder="分享比赛感受、球员表现或你的篮球故事…"
        class="compose-input"
      />

      <div v-if="draftImages.length" class="draft-images">
        <div v-for="(url, index) in draftImages" :key="`${url}-${index}`" class="draft-image">
          <el-image :src="url" fit="cover">
            <template #error>
              <div class="image-error">加载失败</div>
            </template>
          </el-image>
          <button class="draft-remove" title="移除图片" @click="removeDraftImage(index)">
            <el-icon :size="12"><Close /></el-icon>
          </button>
        </div>
      </div>

      <div class="image-input-row">
        <el-input
          v-model="imageUrl"
          placeholder="粘贴图片链接（http/https）"
          clearable
          @keyup.enter="addImage"
        />
        <el-button :disabled="draftImages.length >= MAX_IMAGES" @click="addImage">
          添加图片
        </el-button>
      </div>

      <div class="compose-meta">
        <span>{{ draftImages.length }}/{{ MAX_IMAGES }} 张图片</span>
        <span>图片仅支持 http/https 外链</span>
      </div>

      <template #footer>
        <el-button @click="composeVisible = false">取消</el-button>
        <el-button
          class="publish-btn"
          type="primary"
          :loading="publishing"
          @click="handlePublish"
        >
          发布
        </el-button>
      </template>
    </el-dialog>

    <!-- 快捷评论：只写评论，不展示评论列表 -->
    <el-dialog
      v-model="quickCommentVisible"
      width="480px"
      align-center
      append-to-body
      class="comment-dialog"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="dialog-title">
          <span class="logo-dot"></span>
          写评论
        </div>
      </template>

      <div v-if="quickCommentMoment" class="quick-moment">
        <span class="avatar quick-avatar">
          {{ initial(quickCommentMoment.userName || quickCommentMoment.userId) }}
        </span>
        <div class="quick-moment-main">
          <span class="quick-author">{{ quickCommentMoment.userName || quickCommentMoment.userId }}</span>
          <span class="quick-content">{{ quickCommentMoment.content || "分享了一条动态" }}</span>
        </div>
      </div>

      <el-input
        v-model="quickCommentContent"
        type="textarea"
        :rows="3"
        :maxlength="MAX_COMMENT"
        show-word-limit
        resize="none"
        placeholder="写下你的评论…"
        class="compose-input"
      />

      <template #footer>
        <el-button @click="quickCommentVisible = false">取消</el-button>
        <el-button
          class="comment-submit"
          type="primary"
          :loading="quickCommentSubmitting"
          @click="submitQuickComment"
        >
          发送
        </el-button>
      </template>
    </el-dialog>

    <!-- 动态详情：完整内容 + 全部图片 + 分享人 + 评论（可回复他人评论） -->
    <el-dialog
      v-model="detailVisible"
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

    <!-- 热门推荐新闻详情 -->
    <NewsDetailDialog v-model="newsDetailVisible" :news="currentNews" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onBeforeUnmount, onMounted, watch } from "vue";
import { ElMessage } from "element-plus";
import { Close, Delete, EditPen } from "@element-plus/icons-vue";
import {
  publishMoment,
  getMomentPage,
  getMomentDetail,
  deleteMoment,
  toggleMomentLike,
  getMomentComments,
  addMomentComment,
  recordMomentShare,
  getNews,
  getMySocial,
  joinCommunity,
  leaveCommunity,
  followUser,
  unfollowUser,
} from "@/api/portal";
import { useClientAuth } from "@/composables/useClientAuth";
import { useTeams } from "@/composables/useTeams";
import NewsDetailDialog from "@/components/NewsDetailDialog.vue";
import { formatRelativeTime as relativeTime, formatMonthDay as newsTime } from "@/utils/format";

const PAGE_SIZE = 10;
const COMMENT_PAGE_SIZE = 10;
const MAX_IMAGES = 9;
const MAX_CONTENT = 1000;
const MAX_COMMENT = 500;

interface MomentItem {
  id: string | number;
  content: string;
  images?: string[];
  userId: string;
  userName: string;
  createTime: string;
  teamId?: number;
  likeCount?: number;
  commentCount?: number;
  shareCount?: number;
  liked?: boolean;
  status?: string;
  rejectReason?: string;
}

interface CommentItem {
  id: string | number;
  momentId: string | number;
  userId: string;
  userName: string;
  content: string;
  createTime: string;
  parentId?: number;
  replyToUserId?: string;
  replyToUserName?: string;
  replies?: CommentItem[];
}

interface MomentShareUser {
  userId: string;
  userName: string;
}

interface PortalTeam {
  teamId: number;
  name: string;
  nbaDotComTeamId?: number;
}

interface SocialUser {
  userId: string;
  userName: string;
}

const teamLogo = (team: PortalTeam) =>
  team?.nbaDotComTeamId
    ? `https://cdn.nba.com/logos/nba/${team.nbaDotComTeamId}/global/L/logo.svg`
    : "";

const { clientUsername, isClientLoggedIn, openLoginDialog } = useClientAuth();

const moments = ref<MomentItem[]>([]);
const total = ref(0);
const currentPage = ref(0);
const loading = ref(false);
const loadingMore = ref(false);
const publishing = ref(false);

const composeVisible = ref(false);
const content = ref("");
const imageUrl = ref("");
const draftImages = ref<string[]>([]);
const pendingCompose = ref(false);
const likeUpdatingId = ref<string | number | null>(null);

const quickCommentVisible = ref(false);
const quickCommentMoment = ref<MomentItem | null>(null);
const quickCommentContent = ref("");
const quickCommentSubmitting = ref(false);

const detailVisible = ref(false);
const detailMoment = ref<MomentItem | null>(null);
const detailShareUsers = ref<MomentShareUser[]>([]);
const detailLoading = ref(false);
const detailTab = ref<"share" | "comment">("comment");
const replyTarget = ref<CommentItem | null>(null);
const commentInputRef = ref<{ focus: () => void } | null>(null);

const comments = ref<CommentItem[]>([]);
const commentTotal = ref(0);
const commentTopTotal = ref(0);
const commentPageNum = ref(0);
const commentLoading = ref(false);
const commentContent = ref("");
const commentSubmitting = ref(false);

const { teams, loadTeams: loadSharedTeams } = useTeams();
const teamsLoading = ref(false);
const myCommunityIds = ref<number[]>([]);
const communityUpdating = ref<number | null>(null);
const pendingJoinTeamId = ref<number | null>(null);
const activeCommunity = ref<PortalTeam | null>(null);

const following = ref<SocialUser[]>([]);
const followingTotal = ref(0);
const followersCount = ref(0);
const socialUpdatingId = ref<string | null>(null);
const pendingFollowUser = ref<SocialUser | null>(null);

const hotNews = ref<any[]>([]);
const newsLoading = ref(false);
const newsDetailVisible = ref(false);
const currentNews = ref<any>(null);

const hasMore = computed(() => moments.value.length < total.value);
const avatarText = computed(() => initial(clientUsername.value));
const commentPlaceholder = computed(() => {
  if (replyTarget.value) {
    return `回复 @${replyTarget.value.userName || replyTarget.value.userId}`;
  }
  return "写下你的评论…";
});

function initial(name?: string | null) {
  return (name || "U").charAt(0).toUpperCase();
}

function imageList(moment: MomentItem) {
  return moment.images || [];
}

/** 动态流最多展示 3 张，其余在详情页铺开 */
function feedImages(moment: MomentItem) {
  return imageList(moment).slice(0, 3);
}

function isMine(moment: MomentItem) {
  return !!clientUsername.value && moment.userId === clientUsername.value;
}

/** 追加页做 id 去重：发布新动态后旧页边界会整体后移，直接拼接会重复 */
function appendMoments(batch: MomentItem[]) {
  const seen = new Set(moments.value.map((item) => String(item.id)));
  moments.value = [...moments.value, ...batch.filter((item) => !seen.has(String(item.id)))];
}

async function loadPage(reset: boolean) {
  if (reset) loading.value = true;
  else loadingMore.value = true;
  const nextPage = reset ? 1 : currentPage.value + 1;
  try {
    const res = await getMomentPage({
      currentPage: nextPage,
      pageSize: PAGE_SIZE,
      teamId: activeCommunity.value ? Number(activeCommunity.value.teamId) : 0,
      viewerId: clientUsername.value || undefined,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载动态失败");
      return;
    }
    const batch: MomentItem[] = res.data?.moments || [];
    total.value = Number(res.data?.total || 0);
    if (reset) {
      moments.value = batch;
    } else if (batch.length) {
      appendMoments(batch);
    } else {
      total.value = moments.value.length;
    }
    currentPage.value = nextPage;
  } catch (error) {
    console.error("加载动态失败:", error);
    ElMessage.error("加载动态失败，请稍后重试");
  } finally {
    loading.value = false;
    loadingMore.value = false;
  }
}

function handlePublishEntry() {
  if (!isClientLoggedIn.value) {
    pendingCompose.value = true;
    openLoginDialog();
    return;
  }
  openCompose();
}

function openCompose() {
  composeVisible.value = true;
}

function addImage() {
  const url = imageUrl.value.trim();
  if (!url) return;
  if (draftImages.value.length >= MAX_IMAGES) {
    ElMessage.warning(`最多添加 ${MAX_IMAGES} 张图片`);
    return;
  }
  if (!/^https?:\/\//i.test(url)) {
    ElMessage.warning("图片链接需以 http:// 或 https:// 开头");
    return;
  }
  try {
    new URL(url);
  } catch {
    ElMessage.warning("图片链接格式不正确");
    return;
  }
  if (draftImages.value.includes(url)) {
    ElMessage.warning("该图片已添加");
    return;
  }
  draftImages.value.push(url);
  imageUrl.value = "";
}

function removeDraftImage(index: number) {
  draftImages.value.splice(index, 1);
}

async function handlePublish() {
  if (!isClientLoggedIn.value) {
    composeVisible.value = false;
    pendingCompose.value = true;
    openLoginDialog();
    return;
  }
  const text = content.value.trim();
  if (!text && !draftImages.value.length) {
    ElMessage.warning("请输入内容或添加图片");
    return;
  }
  publishing.value = true;
  try {
    const teamId = activeCommunity.value ? Number(activeCommunity.value.teamId) : 0;
    const res = await publishMoment({ content: text, images: [...draftImages.value], teamId });
    if (res.code !== 200 || !res.data?.moment) {
      ElMessage.error(res.message || "发布失败");
      return;
    }
    moments.value = [res.data.moment, ...moments.value];
    total.value += 1;
    content.value = "";
    draftImages.value = [];
    imageUrl.value = "";
    composeVisible.value = false;
    ElMessage.success(
      res.data.moment.status === "PENDING_REVIEW"
        ? "已提交审核，通过后对其他人可见"
        : teamId
          ? "已发布到社区"
          : "发布成功",
    );
  } catch (error) {
    console.error("发布动态失败:", error);
    ElMessage.error("发布失败，请稍后重试");
  } finally {
    publishing.value = false;
  }
}

async function handleDelete(moment: MomentItem) {
  try {
    const res = await deleteMoment({ momentId: Number(moment.id) });
    if (res.code !== 200) {
      ElMessage.error(res.message || "删除失败");
      return;
    }
    moments.value = moments.value.filter((item) => item.id !== moment.id);
    total.value = Math.max(0, total.value - 1);
    ElMessage.success("已删除");
  } catch (error) {
    console.error("删除动态失败:", error);
    ElMessage.error("删除失败，请稍后重试");
  }
}

async function handleLike(moment: MomentItem) {
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  if (likeUpdatingId.value !== null) return;
  likeUpdatingId.value = moment.id;
  const previousLiked = !!moment.liked;
  const previousCount = Number(moment.likeCount || 0);
  moment.liked = !previousLiked;
  moment.likeCount = Math.max(0, previousCount + (moment.liked ? 1 : -1));
  try {
    const res = await toggleMomentLike({ momentId: Number(moment.id) });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      moment.liked = previousLiked;
      moment.likeCount = previousCount;
      return;
    }
    moment.liked = !!res.data?.liked;
    moment.likeCount = Number(res.data?.likeCount || 0);
  } catch (error) {
    console.error("点赞操作失败:", error);
    moment.liked = previousLiked;
    moment.likeCount = previousCount;
    ElMessage.error("操作失败，请稍后重试");
  } finally {
    likeUpdatingId.value = null;
  }
}

function openQuickComment(moment: MomentItem) {
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  quickCommentMoment.value = moment;
  quickCommentContent.value = "";
  quickCommentVisible.value = true;
}

async function submitQuickComment() {
  const moment = quickCommentMoment.value;
  if (!moment) return;
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  const text = quickCommentContent.value.trim();
  if (!text) {
    ElMessage.warning("请输入评论内容");
    return;
  }
  if (quickCommentSubmitting.value) return;
  quickCommentSubmitting.value = true;
  try {
    const res = await addMomentComment({ momentId: Number(moment.id), content: text });
    if (res.code !== 200 || !res.data?.comment) {
      ElMessage.error(res.message || "评论失败");
      return;
    }
    applyCommentCount(Number(moment.id), Number(res.data.commentCount || 0));
    quickCommentContent.value = "";
    quickCommentVisible.value = false;
    ElMessage.success("评论成功");
  } catch (error) {
    console.error("发表评论失败:", error);
    ElMessage.error("评论失败，请稍后重试");
  } finally {
    quickCommentSubmitting.value = false;
  }
}

async function openDetail(moment: MomentItem) {
  detailMoment.value = moment;
  detailShareUsers.value = [];
  detailVisible.value = true;
  detailLoading.value = true;
  detailTab.value = "comment";
  replyTarget.value = null;
  commentContent.value = "";
  comments.value = [];
  commentTotal.value = Number(moment.commentCount || 0);
  commentTopTotal.value = 0;
  commentPageNum.value = 0;
  try {
    const res = await getMomentDetail({
      momentId: Number(moment.id),
      viewerId: clientUsername.value || undefined,
    });
    if (res.code === 200 && res.data?.moment) {
      detailMoment.value = res.data.moment;
      detailShareUsers.value = res.data.shareUsers || [];
      syncMomentCounters(res.data.moment);
    } else {
      ElMessage.error(res.message || "加载动态详情失败");
    }
  } catch (error) {
    console.error("加载动态详情失败:", error);
    ElMessage.error("加载动态详情失败，请稍后重试");
  } finally {
    detailLoading.value = false;
  }
  await loadCommentPage(true);
}

/** 别人的评论才可点击回复 */
function canReply(comment: CommentItem) {
  return comment.userId !== clientUsername.value;
}

function startReply(comment: CommentItem) {
  if (!canReply(comment)) return;
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  replyTarget.value = comment;
  nextTick(() => commentInputRef.value?.focus());
}

function cancelReply() {
  replyTarget.value = null;
}

async function loadCommentPage(reset: boolean) {
  const moment = detailMoment.value;
  if (!moment || commentLoading.value) return;
  commentLoading.value = true;
  const nextPage = reset ? 1 : commentPageNum.value + 1;
  try {
    const res = await getMomentComments({
      momentId: Number(moment.id),
      currentPage: nextPage,
      pageSize: COMMENT_PAGE_SIZE,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载评论失败");
      return;
    }
    const batch: CommentItem[] = res.data?.comments || [];
    commentTotal.value = Number(res.data?.total ?? commentTotal.value);
    commentTopTotal.value = Number(res.data?.topLevelTotal ?? batch.length);
    if (reset) {
      comments.value = batch;
    } else {
      const seen = new Set(comments.value.map((item) => String(item.id)));
      comments.value = [...comments.value, ...batch.filter((item) => !seen.has(String(item.id)))];
    }
    commentPageNum.value = nextPage;
  } catch (error) {
    console.error("加载评论失败:", error);
    ElMessage.error("加载评论失败，请稍后重试");
  } finally {
    commentLoading.value = false;
  }
}

async function submitDetailComment() {
  const moment = detailMoment.value;
  if (!moment) return;
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    return;
  }
  const text = commentContent.value.trim();
  if (!text) {
    ElMessage.warning("请输入评论内容");
    return;
  }
  if (commentSubmitting.value) return;
  commentSubmitting.value = true;
  try {
    const res = await addMomentComment({
      momentId: Number(moment.id),
      content: text,
      parentId: replyTarget.value ? Number(replyTarget.value.id) : undefined,
    });
    if (res.code !== 200 || !res.data?.comment) {
      ElMessage.error(res.message || "评论失败");
      return;
    }
    const saved: CommentItem = res.data.comment;
    if (replyTarget.value) {
      const root = comments.value.find((item) => Number(item.id) === Number(saved.parentId || 0));
      if (root) {
        root.replies = [...(root.replies || []), saved];
      } else {
        await loadCommentPage(true);
      }
    } else {
      comments.value = [saved, ...comments.value];
      commentTopTotal.value += 1;
    }
    commentTotal.value = Number(res.data.commentCount || commentTotal.value + 1);
    commentContent.value = "";
    replyTarget.value = null;
    applyCommentCount(Number(moment.id), commentTotal.value);
    ElMessage.success("评论成功");
  } catch (error) {
    console.error("发表评论失败:", error);
    ElMessage.error("评论失败，请稍后重试");
  } finally {
    commentSubmitting.value = false;
  }
}

function applyCommentCount(momentId: number, count: number) {
  if (detailMoment.value && Number(detailMoment.value.id) === momentId) {
    detailMoment.value.commentCount = count;
  }
  const target = moments.value.find((item) => Number(item.id) === momentId);
  if (target) target.commentCount = count;
}

function applyShareCount(momentId: number, count: number) {
  if (detailMoment.value && Number(detailMoment.value.id) === momentId) {
    detailMoment.value.shareCount = count;
  }
  const target = moments.value.find((item) => Number(item.id) === momentId);
  if (target) target.shareCount = count;
}

/** 详情接口返回的是最新服务端状态，回填列表避免两处计数漂移 */
function syncMomentCounters(source: MomentItem) {
  const target = moments.value.find((item) => Number(item.id) === Number(source.id));
  if (!target) return;
  target.likeCount = Number(source.likeCount || 0);
  target.commentCount = Number(source.commentCount || 0);
  target.shareCount = Number(source.shareCount || 0);
  target.liked = !!source.liked;
}

async function shareMoment(moment: MomentItem) {
  const url = window.location.href;
  const title = moment.userName ? `${moment.userName}的 NBA 动态` : "NBA 球迷动态";
  const text = moment.content?.trim() || "来看看这条 NBA 动态";
  let shared = false;
  try {
    if (typeof navigator.share === "function") {
      await navigator.share({ title, text, url });
      shared = true;
    } else if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(`${text} ${url}`);
      ElMessage.success("链接已复制");
      shared = true;
    } else {
      ElMessage.info(url);
    }
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") return;
    ElMessage.error("分享失败，请稍后重试");
    return;
  }
  if (shared) {
    await recordShare(moment);
  }
}

async function recordShare(moment: MomentItem) {
  if (!isClientLoggedIn.value) return;
  try {
    const res = await recordMomentShare({ momentId: Number(moment.id) });
    if (res.code !== 200) {
      console.error("记录分享失败:", res.message);
      return;
    }
    applyShareCount(Number(moment.id), Number(res.data?.shareCount || 0));
  } catch (error) {
    console.error("记录分享失败:", error);
  }
}

function isActiveCommunity(teamId: number | string) {
  return Number(activeCommunity.value?.teamId) === Number(teamId);
}

function openCommunity(team: PortalTeam) {
  if (isActiveCommunity(team.teamId)) return;
  activeCommunity.value = team;
  moments.value = [];
  currentPage.value = 0;
  total.value = 0;
  loadPage(true);
}

function exitCommunity() {
  if (!activeCommunity.value) return;
  activeCommunity.value = null;
  moments.value = [];
  currentPage.value = 0;
  total.value = 0;
  loadPage(true);
}

function communityLabel(teamId?: number) {
  const id = Number(teamId || 0);
  if (!id) return "";
  const team = teams.value.find((item) => Number(item.teamId) === id);
  return team ? `${team.name}社区` : "";
}

function openCommunityById(teamId?: number) {
  const id = Number(teamId || 0);
  const team = teams.value.find((item) => Number(item.teamId) === id);
  if (team) openCommunity(team);
}

async function loadTeams() {
  teamsLoading.value = true;
  try {
    await loadSharedTeams();
  } catch (error) {
    console.error("加载球队社区失败:", error);
  } finally {
    teamsLoading.value = false;
  }
}

function isCommunityJoined(teamId: number | string) {
  return myCommunityIds.value.includes(Number(teamId));
}

function isFollowing(userId: string) {
  return following.value.some((user) => user.userId === userId);
}

function resetSocial() {
  myCommunityIds.value = [];
  following.value = [];
  followingTotal.value = 0;
  followersCount.value = 0;
}

async function loadSocial() {
  if (!isClientLoggedIn.value) {
    resetSocial();
    return;
  }
  try {
    const res = await getMySocial();
    if (res.code === 200) {
      myCommunityIds.value = (res.data?.communityTeamIds || []).map(Number);
      following.value = res.data?.following || [];
      followingTotal.value = Number(res.data?.followingTotal ?? following.value.length);
      followersCount.value = Number(res.data?.followersTotal ?? (res.data?.followers || []).length);
    }
  } catch (error) {
    console.error("加载社交数据失败:", error);
  }
}

async function updateCommunity(team: PortalTeam, join: boolean) {
  const teamId = Number(team.teamId);
  if (communityUpdating.value !== null) return;
  communityUpdating.value = teamId;
  try {
    const res = join ? await joinCommunity({ teamId }) : await leaveCommunity({ teamId });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    myCommunityIds.value = join
      ? Array.from(new Set([...myCommunityIds.value, teamId]))
      : myCommunityIds.value.filter((id) => id !== teamId);
    ElMessage.success(join ? `已加入${team.name}社区` : `已退出${team.name}社区`);
  } catch (error) {
    console.error("社区操作失败:", error);
    ElMessage.error("操作失败，请稍后重试");
  } finally {
    communityUpdating.value = null;
  }
}

async function toggleCommunity(team: PortalTeam) {
  if (!isClientLoggedIn.value) {
    pendingJoinTeamId.value = Number(team.teamId);
    ElMessage.warning("加入社区需要登录");
    openLoginDialog();
    return;
  }
  await updateCommunity(team, !isCommunityJoined(team.teamId));
}

async function joinPendingTeam() {
  const teamId = pendingJoinTeamId.value;
  pendingJoinTeamId.value = null;
  if (teamId === null || isCommunityJoined(teamId)) return;
  const team = teams.value.find((item) => Number(item.teamId) === teamId);
  if (team) {
    await updateCommunity(team, true);
  }
}

async function toggleUserFollow(userId: string, userName: string) {
  if (!userId || userId === clientUsername.value) return;
  if (!isClientLoggedIn.value) {
    pendingFollowUser.value = { userId, userName };
    ElMessage.warning("关注用户需要登录");
    openLoginDialog();
    return;
  }
  if (socialUpdatingId.value) return;
  socialUpdatingId.value = userId;
  const currentlyFollowing = isFollowing(userId);
  try {
    const res = currentlyFollowing
      ? await unfollowUser({ targetUserId: userId })
      : await followUser({ targetUserId: userId, targetUserName: userName || userId });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    following.value = currentlyFollowing
      ? following.value.filter((user) => user.userId !== userId)
      : [{ userId, userName: userName || userId }, ...following.value];
    followingTotal.value = currentlyFollowing
      ? Math.max(0, followingTotal.value - 1)
      : followingTotal.value + 1;
    ElMessage.success(currentlyFollowing ? "已取消关注" : "已关注");
    window.dispatchEvent(new CustomEvent("portal-social-updated"));
  } catch (error) {
    console.error("关注操作失败:", error);
    ElMessage.error("操作失败，请稍后重试");
  } finally {
    socialUpdatingId.value = null;
  }
}

// 登录成功后恢复社交数据并接续未完成的发布/加入社区/关注操作
watch(isClientLoggedIn, async (logged) => {
  if (!logged) {
    resetSocial();
    pendingJoinTeamId.value = null;
    pendingFollowUser.value = null;
    quickCommentVisible.value = false;
    detailVisible.value = false;
    replyTarget.value = null;
    await loadPage(true);
    return;
  }
  await loadSocial();
  await loadPage(true);
  if (pendingCompose.value) {
    pendingCompose.value = false;
    openCompose();
  }
  if (pendingJoinTeamId.value !== null) {
    await joinPendingTeam();
  }
  if (pendingFollowUser.value) {
    const target = pendingFollowUser.value;
    pendingFollowUser.value = null;
    if (!isFollowing(target.userId)) {
      await toggleUserFollow(target.userId, target.userName);
    }
  }
});

async function loadHotNews() {
  newsLoading.value = true;
  try {
    const res = await getNews({ limit: 5 });
    if (res.code === 200) {
      hotNews.value = (res.data?.news || []).slice(0, 5);
    }
  } catch (error) {
    console.error("加载热门推荐失败:", error);
  } finally {
    newsLoading.value = false;
  }
}

function openNews(news: any) {
  currentNews.value = news;
  newsDetailVisible.value = true;
}

function onImgError(e: Event) {
  (e.target as HTMLImageElement).style.visibility = "hidden";
}

async function refreshSocialCounts() {
  if (!isClientLoggedIn.value || document.visibilityState !== "visible") return;
  try {
    const res = await getMySocial({
      followingPage: 1,
      followingPageSize: 1,
      followerPage: 1,
      followerPageSize: 1,
    });
    if (res.code !== 200) return;
    const data = res.data || {};
    followingTotal.value = Number(data.followingTotal ?? 0);
    followersCount.value = Number(data.followersTotal ?? 0);
  } catch {
    /* 静默 */
  }
}

const onSocialVisible = () => {
  if (document.visibilityState === "visible") refreshSocialCounts();
};

onMounted(() => {
  loadPage(true);
  loadHotNews();
  loadTeams();
  if (isClientLoggedIn.value) {
    loadSocial();
  }
  document.addEventListener("visibilitychange", onSocialVisible);
  window.addEventListener("focus", refreshSocialCounts);
  window.addEventListener("portal-social-updated", refreshSocialCounts);
});

onBeforeUnmount(() => {
  document.removeEventListener("visibilitychange", onSocialVisible);
  window.removeEventListener("focus", refreshSocialCounts);
  window.removeEventListener("portal-social-updated", refreshSocialCounts);
});
</script>

<style scoped>
.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 20px;
  gap: 20px;
  flex-wrap: wrap;
}

.page-title {
  margin: 0 0 6px;
  font-size: 26px;
  font-weight: 800;
  color: #f1f5f9;
}

.page-sub {
  margin: 0;
  font-size: 13px;
  color: #94a3b8;
}

.moment-count {
  font-size: 12px;
  color: #94a3b8;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  padding: 3px 10px;
}

/* 三栏布局 */
.moments-layout {
  display: grid;
  grid-template-columns: 292px minmax(0, 1fr) 190px;
  grid-template-areas: "widgets feed compose";
  gap: 18px;
  align-items: start;
}

/* 左侧：关注 / 社区 / 推荐 */
.left-rail {
  grid-area: widgets;
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.user-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 18px 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 6px;
}

.avatar {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 50%;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-name {
  max-width: 100%;
  font-size: 14px;
  font-weight: 600;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-hint {
  font-size: 11.5px;
  color: #64748b;
}

.publish-entry {
  width: 100%;
  height: 42px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(135deg, #f97316, #ea580c);
  font-size: 14px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  box-shadow: 0 8px 20px rgba(249, 115, 22, 0.25);
}

.publish-entry:hover {
  background: linear-gradient(135deg, #fb923c, #f97316);
}

.rail-tip {
  margin: 0;
  padding: 0 4px;
  font-size: 11px;
  line-height: 1.6;
  color: #64748b;
}

/* 中间动态流 */
.moments-feed {
  grid-area: feed;
  min-width: 0;
}

.community-view {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 14px;
  padding: 16px 18px;
  border-radius: 14px;
  border: 1px solid rgba(249, 115, 22, 0.28);
  background: linear-gradient(135deg, rgba(249, 115, 22, 0.14), rgba(30, 41, 59, 0.8) 55%);
}

.community-view-logo {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  object-fit: contain;
}

.community-view-main {
  flex: 1;
  min-width: 0;
}

.community-view-title {
  font-size: 17px;
  font-weight: 800;
  color: #f1f5f9;
}

.community-view-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #94a3b8;
}

.community-view-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.community-view-publish {
  border: none;
  border-radius: 12px;
  padding: 7px 12px;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s;
}

.community-view-publish:hover {
  background: linear-gradient(135deg, #fb923c, #f97316);
}

.community-view-exit {
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 12px;
  padding: 6px 11px;
  background: transparent;
  color: #94a3b8;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}

.community-view-exit:hover {
  color: #fb923c;
  border-color: rgba(249, 115, 22, 0.45);
}

.moment-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 120px;
}

.moment-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 16px 18px;
  transition: border-color 0.2s ease;
  cursor: pointer;
}

.moment-card:hover {
  border-color: rgba(249, 115, 22, 0.35);
}

.moment-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.moment-head .avatar {
  width: 40px;
  height: 40px;
  font-size: 15px;
}

.moment-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.moment-author {
  font-size: 14px;
  font-weight: 600;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.moment-time {
  font-size: 12px;
  color: #64748b;
}

.moment-status {
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 700;
}

.moment-status.pending {
  color: #fdba74;
  background: rgba(249, 115, 22, 0.16);
}

.moment-status.rejected {
  color: #f87171;
  background: rgba(239, 68, 68, 0.16);
}

.moment-sub {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.moment-community {
  border: 1px solid rgba(249, 115, 22, 0.35);
  border-radius: 10px;
  padding: 1px 7px;
  background: rgba(249, 115, 22, 0.1);
  color: #fb923c;
  font-size: 11px;
  line-height: 1.5;
  cursor: pointer;
  transition: all 0.2s;
}

.moment-community:hover {
  background: rgba(249, 115, 22, 0.2);
}

.delete-btn {
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #64748b;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.2s;
}

.delete-btn:hover {
  color: #f87171;
  background: rgba(248, 113, 113, 0.12);
}

.moment-content {
  margin: 12px 0 0;
  font-size: 14.5px;
  line-height: 1.7;
  color: #e2e8f0;
  white-space: pre-wrap;
  word-break: break-word;
}

.moment-images {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
  margin-top: 12px;
}

.moment-images.single {
  grid-template-columns: minmax(0, 300px);
}

.moment-image-wrap {
  position: relative;
  min-width: 0;
}

.moment-image {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 8px;
  overflow: hidden;
  background: #0f172a;
  cursor: zoom-in;
  display: block;
}

.image-more {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: rgba(15, 23, 42, 0.55);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.5px;
  pointer-events: none;
}

.moment-images.single .moment-image {
  aspect-ratio: 4 / 3;
}

.moment-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
}

.moment-action {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-width: 0;
  height: 32px;
  padding: 0;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #94a3b8;
  font-size: 12px;
  cursor: pointer;
  transition: color 0.2s, background 0.2s;
}

.moment-action:hover:not(:disabled) {
  color: #fb923c;
  background: rgba(249, 115, 22, 0.1);
}

.moment-action.active {
  color: #fb923c;
}

.moment-action:disabled {
  opacity: 0.6;
  cursor: default;
}

.action-count {
  font-variant-numeric: tabular-nums;
}

.image-error {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
}

.moment-image .image-error {
  color: #64748b;
  background: #0f172a;
}

.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px 0 4px;
}

.load-more :deep(.el-button) {
  background: rgba(255, 255, 255, 0.06);
  border-color: rgba(255, 255, 255, 0.12);
  color: #cbd5e1;
}

.load-more :deep(.el-button:hover:not(.is-disabled)) {
  border-color: rgba(249, 115, 22, 0.6);
  color: #fb923c;
  background: rgba(249, 115, 22, 0.12);
}

.load-end {
  font-size: 12.5px;
  color: #64748b;
  letter-spacing: 1px;
}

/* 右侧：发布入口 */
.right-rail {
  grid-area: compose;
  position: sticky;
  top: 84px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.side-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 14px 16px;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.side-head h3 {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 700;
  color: #e2e8f0;
}

.side-head h3::before {
  content: "";
  width: 3px;
  height: 12px;
  border-radius: 2px;
  background: linear-gradient(180deg, #fb923c, #ea580c);
}

.follow-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.follow-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 8px 4px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.04);
}

.follow-value {
  font-size: 18px;
  font-weight: 800;
  line-height: 1.2;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
}

.follow-label {
  font-size: 11px;
  color: #94a3b8;
  white-space: nowrap;
}

.side-count {
  font-size: 11px;
  color: #94a3b8;
  background: rgba(255, 255, 255, 0.06);
  border-radius: 10px;
  padding: 1px 7px;
}

.side-more {
  font-size: 11.5px;
  color: #94a3b8;
  text-decoration: none;
  white-space: nowrap;
}

.side-more:hover {
  color: #fb923c;
}

.side-empty {
  margin: 0;
  padding: 4px 0 2px;
  font-size: 12px;
  line-height: 1.7;
  color: #64748b;
}

.side-reset {
  border: none;
  background: transparent;
  padding: 0;
  cursor: pointer;
  font-size: 11.5px;
}

.community-list.scrollable {
  max-height: 330px;
  overflow-y: auto;
  padding-right: 2px;
}

.community-list.scrollable::-webkit-scrollbar {
  width: 4px;
}

.community-list.scrollable::-webkit-scrollbar-thumb {
  background: rgba(148, 163, 184, 0.3);
  border-radius: 2px;
}

.team-logo {
  width: 24px;
  height: 24px;
  flex-shrink: 0;
  object-fit: contain;
}

.community-list {
  display: flex;
  flex-direction: column;
}

.community-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 6px 4px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}

.community-row:hover {
  background: rgba(255, 255, 255, 0.05);
}

.community-row.active {
  background: rgba(249, 115, 22, 0.12);
  box-shadow: inset 0 0 0 1px rgba(249, 115, 22, 0.35);
}

.community-name {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  color: #cbd5e1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.follow-toggle {
  flex-shrink: 0;
  border: 1px solid rgba(249, 115, 22, 0.5);
  background: rgba(249, 115, 22, 0.08);
  color: #fb923c;
  font-size: 11px;
  line-height: 1;
  padding: 5px 8px;
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s;
}

.follow-toggle:hover {
  background: rgba(249, 115, 22, 0.18);
}

.follow-toggle.followed {
  border-color: rgba(255, 255, 255, 0.12);
  background: rgba(255, 255, 255, 0.04);
  color: #94a3b8;
}

.follow-toggle:disabled {
  opacity: 0.6;
  cursor: default;
}

.author-follow {
  flex-shrink: 0;
  padding: 6px 10px;
  border: 1px solid rgba(249, 115, 22, 0.45);
  border-radius: 12px;
  background: rgba(249, 115, 22, 0.08);
  color: #fb923c;
  font-size: 11.5px;
  line-height: 1;
  cursor: pointer;
  transition: all 0.2s;
}

.author-follow:hover:not(:disabled) {
  background: rgba(249, 115, 22, 0.18);
}

.author-follow.followed {
  border-color: rgba(255, 255, 255, 0.12);
  background: rgba(255, 255, 255, 0.04);
  color: #94a3b8;
}

.author-follow:disabled {
  opacity: 0.6;
  cursor: default;
}

.hot-list {
  min-height: 60px;
}

.hot-item {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  width: 100%;
  padding: 7px 2px;
  border: none;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.hot-item:last-child {
  border-bottom: none;
}

.hot-item:hover .hot-title {
  color: #fb923c;
}

.hot-index {
  flex-shrink: 0;
  width: 16px;
  font-size: 12px;
  font-weight: 700;
  color: #64748b;
  line-height: 1.5;
}

.hot-index.top {
  color: #f97316;
}

.hot-body {
  display: block;
  min-width: 0;
}

.hot-title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 12.5px;
  line-height: 1.5;
  color: #cbd5e1;
  transition: color 0.2s;
}

.hot-time {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  color: #64748b;
}

/* 发布弹窗 */
.dialog-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 700;
  color: #1e293b;
}

.logo-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: linear-gradient(135deg, #f97316, #ea580c);
  box-shadow: 0 0 8px rgba(249, 115, 22, 0.7);
}

.compose-community {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.compose-community-label {
  flex-shrink: 0;
  font-size: 13px;
  color: #64748b;
}

.compose-team {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid rgba(249, 115, 22, 0.3);
  background: rgba(249, 115, 22, 0.08);
  color: #ea580c;
  font-size: 13px;
  font-weight: 600;
}

.compose-team img {
  width: 18px;
  height: 18px;
  object-fit: contain;
}

/* 快捷评论弹窗 */
.quick-moment {
  display: flex;
  gap: 10px;
  margin-bottom: 12px;
  padding: 12px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #f8fafc;
}

.quick-avatar {
  width: 34px;
  height: 34px;
  font-size: 13px;
}

.quick-moment-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.quick-author {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.quick-content {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 12.5px;
  line-height: 1.6;
  color: #64748b;
  word-break: break-word;
}

/* 动态详情 */
.detail-body {
  min-height: 220px;
}

.detail-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.detail-head .avatar {
  width: 42px;
  height: 42px;
  font-size: 15px;
}

.detail-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.detail-author {
  font-size: 14.5px;
  font-weight: 600;
  color: #1e293b;
}

.detail-sub {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #94a3b8;
}

.detail-community {
  padding: 0 7px;
  border: 1px solid rgba(249, 115, 22, 0.3);
  border-radius: 10px;
  background: rgba(249, 115, 22, 0.1);
  color: #ea580c;
  font-size: 11px;
  line-height: 1.6;
}

.detail-content {
  margin: 14px 0 0;
  font-size: 14.5px;
  line-height: 1.75;
  color: #334155;
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-images {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-top: 12px;
}

.detail-images.single {
  grid-template-columns: minmax(0, 340px);
}

.detail-image {
  display: block;
  width: 100%;
  aspect-ratio: 1;
  border-radius: 8px;
  overflow: hidden;
  background: #f1f5f9;
  cursor: zoom-in;
}

.detail-images.single .detail-image {
  aspect-ratio: 4 / 3;
}

.detail-image .image-error {
  color: #94a3b8;
  background: #f1f5f9;
}

.detail-stats {
  display: flex;
  align-items: center;
  gap: 18px;
  margin-top: 14px;
  padding: 9px 12px;
  border-radius: 10px;
  background: #f8fafc;
  font-size: 12.5px;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}

.detail-tabs {
  display: flex;
  gap: 24px;
  margin-top: 16px;
  padding: 0 2px;
  border-bottom: 1px solid #f1f5f9;
}

.detail-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 0 10px;
  border: none;
  background: transparent;
  color: #64748b;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.detail-tab::after {
  content: "";
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 1px;
  background: transparent;
  transition: background 0.2s;
}

.detail-tab:hover {
  color: #1e293b;
}

.detail-tab.active {
  color: #ea580c;
}

.detail-tab.active::after {
  background: #ea580c;
}

.detail-tab-count {
  min-width: 18px;
  padding: 0 6px;
  border-radius: 9px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 11px;
  font-weight: 600;
  line-height: 18px;
  text-align: center;
}

.detail-tab.active .detail-tab-count {
  background: rgba(249, 115, 22, 0.12);
  color: #ea580c;
}

.detail-tab-panel {
  padding-top: 14px;
}

.detail-empty {
  margin: 0;
  color: #94a3b8;
  font-size: 13px;
}

.sharer-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.sharer-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px 3px 3px;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  background: #fff;
  font-size: 12px;
  color: #475569;
}

.sharer-avatar {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.detail-comments {
  padding-top: 14px;
}

.comment-item.clickable {
  cursor: pointer;
  border-radius: 8px;
  transition: background 0.2s;
}

.comment-item.clickable:hover {
  background: #f8fafc;
}

.reply-prefix {
  color: #ea580c;
}

.detail-compose {
  margin-top: 12px;
}

.detail-compose .comment-compose {
  margin-top: 10px;
  padding-top: 0;
  border-top: none;
}

.reply-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 10px;
  border-radius: 14px;
  background: rgba(249, 115, 22, 0.1);
  color: #ea580c;
  font-size: 12px;
}

.reply-chip-close {
  padding: 0;
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 15px;
  line-height: 1;
  cursor: pointer;
}

.reply-chip-close:hover {
  color: #f87171;
}

.comment-list {
  max-height: 380px;
  min-height: 120px;
  overflow-y: auto;
  padding-right: 4px;
}

.comment-thread {
  border-bottom: 1px solid #f1f5f9;
}

.comment-thread:last-child {
  border-bottom: none;
}

.comment-item {
  display: flex;
  gap: 10px;
  padding: 10px 0;
}

.comment-replies {
  margin: 0 0 10px 42px;
  padding-left: 10px;
  border-left: 2px solid #f1f5f9;
}

.comment-reply {
  padding: 6px 0;
}

.reply-avatar {
  width: 24px;
  height: 24px;
  font-size: 10px;
}

.comment-reply .comment-author {
  font-size: 12px;
}

.comment-reply .comment-text {
  font-size: 12px;
}

.comment-avatar {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  font-size: 12px;
}

.comment-main {
  flex: 1;
  min-width: 0;
}

.comment-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.comment-author {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.comment-time {
  font-size: 11px;
  color: #94a3b8;
}

.comment-text {
  margin: 4px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: #475569;
  white-space: pre-wrap;
  word-break: break-word;
}

.comment-empty {
  margin: 0;
  padding: 32px 0;
  text-align: center;
  font-size: 13px;
  color: #94a3b8;
}

.comment-more {
  display: block;
  margin: 10px auto 0;
  border: none;
  background: transparent;
  color: #ea580c;
  font-size: 12px;
  cursor: pointer;
}

.comment-compose {
  display: flex;
  gap: 10px;
  align-items: flex-end;
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid #f1f5f9;
}

.comment-compose :deep(.el-textarea) {
  flex: 1;
}

.comment-submit {
  flex-shrink: 0;
}

.compose-input :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.65;
}

.draft-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.draft-image {
  position: relative;
  width: 76px;
  height: 76px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
}

.draft-image :deep(.el-image) {
  width: 100%;
  height: 100%;
  display: block;
}

.draft-image .image-error {
  color: #94a3b8;
  background: #f8fafc;
}

.draft-remove {
  position: absolute;
  top: 3px;
  right: 3px;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 50%;
  background: rgba(15, 23, 42, 0.75);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.2s;
}

.draft-remove:hover {
  background: rgba(239, 68, 68, 0.9);
}

.image-input-row {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}

.image-input-row :deep(.el-button) {
  flex-shrink: 0;
}

.compose-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
  font-size: 12px;
  color: #94a3b8;
}

.publish-btn {
  background: linear-gradient(135deg, #f97316, #ea580c);
  border: none;
}

.publish-btn:hover {
  background: linear-gradient(135deg, #fb923c, #f97316);
}

/* 响应式 */
@media (max-width: 1080px) {
  .moments-layout {
    grid-template-columns: minmax(0, 1fr) 170px;
    grid-template-areas:
      "feed compose"
      "widgets widgets";
  }

  .left-rail {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
  }

  .follow-card {
    grid-column: 1 / -1;
  }
}

@media (max-width: 760px) {
  .moments-layout {
    grid-template-columns: 1fr;
    grid-template-areas:
      "compose"
      "feed"
      "widgets";
  }

  .right-rail {
    position: static;
    flex-direction: row;
    align-items: center;
  }

  .user-card {
    flex: 1;
    flex-direction: row;
    text-align: left;
    padding: 10px 14px;
    gap: 10px;
  }

  .user-hint,
  .rail-tip {
    display: none;
  }

  .publish-entry {
    width: auto;
    min-width: 132px;
    flex-shrink: 0;
  }

  .left-rail {
    grid-template-columns: 1fr;
  }

  .community-view {
    flex-wrap: wrap;
    gap: 10px;
  }

  .community-view-actions {
    width: 100%;
    justify-content: flex-start;
  }
}

@media (max-width: 700px) {
  .image-input-row {
    flex-direction: column;
  }

  .moment-images {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .detail-images {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>

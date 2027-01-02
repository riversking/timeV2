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
      <MomentLeftRail
        :is-client-logged-in="isClientLoggedIn"
        :my-community-ids="myCommunityIds"
        :following-total="followingTotal"
        :followers-count="followersCount"
        :teams="teams"
        :teams-loading="teamsLoading"
        :active-community="activeCommunity"
        :community-updating="communityUpdating"
        :hot-news="hotNews"
        :news-loading="newsLoading"
        :team-logo="teamLogo"
        :is-active-community="isActiveCommunity"
        :is-community-joined="isCommunityJoined"
        @exit-community="exitCommunity"
        @open-community="openCommunity"
        @toggle-community="toggleCommunity"
        @img-error="onImgError"
        @open-news="openNews"
      />
      <!-- 中间：动态流 -->
      <div class="moments-feed">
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
          <MomentFeedCard
            v-for="moment in moments"
            :key="moment.id"
            :moment="moment"
            :like-updating-id="likeUpdatingId"
            :social-updating-id="socialUpdatingId"
            :relative-time="relativeTime"
            :community-label="communityLabel"
            :is-mine="isMine"
            :is-following="isFollowing"
            :image-list="imageList"
            :feed-images="feedImages"
            @open="openDetail"
            @open-community="openCommunityById"
            @toggle-follow="toggleUserFollow"
            @delete="handleDelete"
            @share="shareMoment"
            @like="handleLike"
            @comment="openQuickComment"
          />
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
      </div>

      <!-- 右侧：身份与发布入口 -->
      <aside class="right-rail" aria-label="个人与发布">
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

    <MomentComposeDialog
      v-model="composeVisible"
      v-model:content="content"
      v-model:image-url="imageUrl"
      :active-community="activeCommunity"
      :draft-images="draftImages"
      :publishing="publishing"
      @add-image="addImage"
      @remove-image="removeDraftImage"
      @publish="handlePublish"
    />

    <MomentQuickCommentDialog
      v-model:visible="quickCommentVisible"
      v-model:content="quickCommentContent"
      :moment="quickCommentMoment"
      :submitting="quickCommentSubmitting"
      @submit="submitQuickComment"
    />

    <MomentDetailDialog
      ref="detailDialogRef"
      v-model:visible="detailVisible"
      v-model:detail-tab="detailTab"
      v-model:comment-content="commentContent"
      :detail-loading="detailLoading"
      :detail-moment="detailMoment"
      :detail-share-users="detailShareUsers"
      :comments="comments"
      :comment-total="commentTotal"
      :comment-top-total="commentTopTotal"
      :comment-loading="commentLoading"
      :comment-submitting="commentSubmitting"
      :reply-target="replyTarget"
      :comment-placeholder="commentPlaceholder"
      :is-client-logged-in="isClientLoggedIn"
      :social-updating-id="socialUpdatingId"
      :relative-time="relativeTime"
      :community-label="communityLabel"
      :is-mine="isMine"
      :is-following="isFollowing"
      :toggle-user-follow="toggleUserFollow"
      :image-list="imageList"
      :can-reply="canReply"
      :start-reply="startReply"
      :cancel-reply="cancelReply"
      :load-comment-page="loadCommentPage"
      :submit-detail-comment="submitDetailComment"
    />

    <!-- 热门推荐新闻详情 -->
    <NewsDetailDialog v-model="newsDetailVisible" :news="currentNews" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted, watch } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { ElMessage } from "element-plus";
import { Delete, EditPen } from "@element-plus/icons-vue";
import {
  publishMoment,
  getMomentPage,
  deleteMoment,
  toggleMomentLike,
} from "@/api/portal";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { usePortalMomentInteractions } from "@/composables/portal/usePortalMomentInteractions";
import { usePortalMomentSocial } from "@/composables/portal/usePortalMomentSocial";
import NewsDetailDialog from "@/components/portal/NewsDetailDialog.vue";
import MomentComposeDialog from "@/components/portal/MomentComposeDialog.vue";
import MomentFeedCard from "@/components/portal/MomentFeedCard.vue";
import MomentLeftRail from "@/components/portal/MomentLeftRail.vue";
import MomentQuickCommentDialog from "@/components/portal/MomentQuickCommentDialog.vue";
import MomentDetailDialog from "@/components/portal/MomentDetailDialog.vue";
import type { CommentItem, MomentItem, MomentShareUser, PortalTeam, SocialUser } from "@/types/portal/portalMomentTypes";
import { formatRelativeTime as relativeTime, formatMonthDay as newsTime } from "@/utils/format";

const PAGE_SIZE = 10;
const COMMENT_PAGE_SIZE = 10;
const MAX_IMAGES = 9;
const MAX_CONTENT = 1000;
const MAX_COMMENT = 500;

const teamLogo = (team: PortalTeam) =>
  team?.nbaDotComTeamId
    ? nbaTeamLogoUrl(team)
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

const detailDialogRef = ref<InstanceType<typeof MomentDetailDialog> | null>(null);

const {
  quickCommentVisible,
  quickCommentMoment,
  quickCommentContent,
  quickCommentSubmitting,
  detailVisible,
  detailMoment,
  detailShareUsers,
  detailLoading,
  detailTab,
  replyTarget,
  comments,
  commentTotal,
  commentTopTotal,
  commentLoading,
  commentContent,
  commentSubmitting,
  openQuickComment,
  submitQuickComment,
  openDetail,
  canReply,
  startReply,
  cancelReply,
  loadCommentPage,
  submitDetailComment,
  shareMoment,
} = usePortalMomentInteractions({
  moments,
  focusCommentInput: () => detailDialogRef.value?.focusCommentInput(),
});

const {
  teams,
  teamsLoading,
  myCommunityIds,
  communityUpdating,
  pendingJoinTeamId,
  activeCommunity,
  followingTotal,
  followersCount,
  socialUpdatingId,
  pendingFollowUser,
  hotNews,
  newsLoading,
  newsDetailVisible,
  currentNews,
  loadTeams,
  isCommunityJoined,
  isFollowing,
  resetSocial,
  loadSocial,
  toggleCommunity,
  joinPendingTeam,
  toggleUserFollow,
  openNews,
} = usePortalMomentSocial();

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

let momentsRequestSeq = 0;

async function loadPage(reset: boolean) {
  const seq = ++momentsRequestSeq;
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
    if (seq !== momentsRequestSeq) return;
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
    if (seq !== momentsRequestSeq) return;
    console.error("加载动态失败:", error);
    ElMessage.error("加载动态失败，请稍后重试");
  } finally {
    if (seq === momentsRequestSeq) {
      loading.value = false;
      loadingMore.value = false;
    }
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
  if (!/^https:\/\//i.test(url)) {
    ElMessage.warning("图片链接需以 https:// 开头");
    return;
  }
  if (!URL.canParse(url)) {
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

function onImgError(e: Event) {
  (e.target as HTMLImageElement).style.visibility = "hidden";
}

onMounted(() => {
  loadPage(true);
});
</script>

<style scoped src="./PortalMoments.css"></style>

<template>
  <div v-loading="loading" class="profile-page">
    <!-- 球衣 Hero -->
    <section class="hero">
      <svg class="hero-court" viewBox="0 0 1200 320" preserveAspectRatio="xMidYMid slice">
        <g class="court-line">
          <path d="M 760 320 L 760 60 A 260 260 0 0 1 1280 60 L 1280 320" />
          <rect x="860" y="200" width="280" height="120" />
          <circle cx="1000" cy="200" r="52" />
          <circle cx="1000" cy="196" r="10" />
          <path d="M 920 320 A 80 80 0 0 1 1080 320" />
          <line x1="640" y1="320" x2="640" y2="0" />
        </g>
      </svg>
      <div class="hero-glow"></div>
      <button class="discover-btn" @click="openDiscover">
        <span class="plus">+</span> 发现用户
      </button>

      <div class="hero-main">
        <button type="button" class="jersey" title="选择球衣号码" @click="openJerseyPicker">
          <span class="jersey-edit">编辑</span>
          <div class="jersey-num">{{ jerseyNumber }}</div>
          <div class="jersey-label">PORTAL<br />PLAYER</div>
        </button>

        <div class="identity">
          <div class="avatar-ring">
            <img
              v-if="profile?.avatar"
              :src="profile.avatar"
              class="avatar-img"
              alt="头像"
              @error="avatarError = true"
            />
            <span v-else class="avatar-text">{{ initial }}</span>
          </div>
          <div class="identity-text">
            <h1>{{ displayName }}</h1>
            <div class="handle">@{{ profile?.username || clientUsername }}</div>
            <div class="meta">
              <span v-if="profile?.createTime" class="chip">加入于 {{ profile.createTime.slice(0, 10) }}</span>
              <span class="chip accent">NBA 球迷</span>
            </div>
          </div>
        </div>
      </div>

      <div class="hero-stats">
        <button type="button" class="stat clickable" title="查看我的关注" @click="openFollowing">
          <b>{{ social.followingTotal ?? social.following.length }}</b>
          <span>关注</span>
        </button>
        <button type="button" class="stat clickable" title="查看我的粉丝" @click="openFollowers">
          <b>{{ social.followersTotal ?? social.followers.length }}</b>
          <span>粉丝</span>
        </button>
        <button type="button" class="stat clickable" title="查看我的球队社区" @click="teamsVisible = true">
          <b>{{ myTeams.length }}</b>
          <span>球队社区</span>
        </button>
        <button type="button" class="stat clickable" title="查看我的动态" @click="scrollToFeed">
          <b>{{ momentTotal }}</b>
          <span>动态</span>
        </button>
      </div>
    </section>

    <div class="content-grid">
      <!-- 我的动态 -->
      <section ref="feedRef" class="panel feed" :class="{ flash: feedFlash }">
        <div class="panel-title">
          <i></i>我的动态
          <span class="sub">共 {{ momentTotal }} 条</span>
        </div>

        <div v-if="moments.length" class="moment-list">
          <article v-for="m in moments" :key="m.id" class="moment-card">
            <div class="moment-head">
              <span class="m-avatar">{{ initial }}</span>
              <span class="m-name">{{ displayName }}</span>
              <span class="m-time">{{ m.createTime }}</span>
            </div>
            <p v-if="m.content" class="m-content">{{ m.content }}</p>
            <div v-if="imagesOf(m).length" class="m-images">
              <img
                v-for="(img, i) in imagesOf(m).slice(0, 3)"
                :key="i"
                :src="img"
                class="m-image"
                loading="lazy"
                alt="动态图片"
              />
              <span v-if="imagesOf(m).length > 3" class="m-more">+{{ imagesOf(m).length - 3 }}</span>
            </div>
            <div class="m-foot">
              <span class="m-act">❤ {{ m.likeCount }}</span>
              <span class="m-act">💬 {{ m.commentCount }}</span>
              <span class="m-act">↗ {{ m.shareCount }}</span>
              <span v-if="teamName(m.teamId)" class="m-team team-link" @click.stop="openTeam(m.teamId)">{{ teamName(m.teamId) }}</span>
            </div>
          </article>

          <el-pagination
            v-if="momentTotal > pageSize"
            v-model:current-page="page"
            :page-size="pageSize"
            :total="momentTotal"
            layout="prev, pager, next"
            small
            class="feed-pager"
            @current-change="loadMoments"
          />
        </div>

        <el-empty
          v-else-if="!loading"
          description="还没有发布动态，去球迷广场分享你的 NBA 时刻吧"
          :image-size="90"
        />
      </section>

      <!-- 右侧栏 -->
      <aside class="side">
        <section class="panel">
          <div class="panel-title"><i></i>我的球队</div>
          <div v-if="myTeams.length" class="team-list">
            <div
              v-for="t in myTeams"
              :key="t.teamId"
              class="team-chip clickable"
              :style="{ borderColor: (t.primaryColor || '#fb923c') + '66' }"
              @click="openTeam(t.teamId)"
            >
              <img
                v-if="logoOf(t)"
                :src="logoOf(t)"
                class="team-logo"
                alt=""
                @error="onImgError"
              />
              <span>{{ t.name }}</span>
            </div>
          </div>
          <p v-else class="empty-tip">还没有加入球队社区</p>
        </section>

        <section class="panel">
          <div class="panel-title"><i></i>球迷球探报告</div>
          <div class="report">
            <div v-for="row in report" :key="row.label" class="report-row">
              <div class="report-label">
                <span>{{ row.label }}</span>
                <b>{{ row.value }}</b>
              </div>
              <div class="report-track">
                <div class="report-bar" :style="{ width: row.value + '%' }"></div>
              </div>
            </div>
          </div>
        </section>
      </aside>
    </div>

    <ProfileFollowingDialog
      v-model:visible="followingVisible"
      :following="social.following"
      :following-total="social.followingTotal || 0"
      :loading="followingLoading"
      :follow-loading-id="followLoadingId"
      :toggle-follow="toggleFollow"
      :load-more="loadMoreFollowing"
    />
    <ProfileDiscoverDialog
      v-model:visible="discoverVisible"
      v-model:keyword="discoverKeyword"
      v-model:discover-page="discoverPage"
      :loading="discoverLoading"
      :users="discoverUsers"
      :total="discoverTotal"
      :page-size="discoverPageSize"
      :follow-loading-id="followLoadingId"
      :is-following="isFollowing"
      :toggle-follow="toggleFollow"
      :search="searchDiscover"
      :load-page="loadDiscover"
    />
    <ProfileFollowersDialog
      v-model:visible="followersVisible"
      :followers="social.followers"
      :followers-total="social.followersTotal || 0"
      :loading="followersLoading"
      :follow-loading-id="followLoadingId"
      :toggle-follow="toggleFollow"
      :load-more="loadMoreFollowers"
    />
    <ProfileTeamsDialog
      v-model:visible="teamsVisible"
      :teams="myTeams"
      :logo-of="logoOf"
      :on-img-error="onImgError"
      :go-teams="goTeams"
    />
    <ProfileJerseyDialog
      v-model:visible="jerseyVisible"
      v-model:picked-number="pickedNumber"
      :saving="jerseySaving"
      :save="saveJersey"
    />

  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import {
  discoverPortalUsers,
  followUser,
  getMySocial,
  getMomentPage,
  getPortalProfile,
  unfollowUser,
  updatePortalJersey,
} from "@/api/portal";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { useTeams } from "@/composables/portal/useTeams";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import type { SportsTeam } from "@/types/portal/portalSports";
import type { MomentItem } from "@/types/portal/portalMomentTypes";
import type { DiscoverUser, PortalProfileInfo, PortalSocialState } from "@/types/portal/portalEntities";

const router = useRouter();
const { openTeam } = usePortalDetail();
const { clientUsername, isClientLoggedIn, openLoginDialog } = useClientAuth();

const loading = ref(false);
const avatarError = ref(false);
const profile = ref<PortalProfileInfo | null>(null);
const social = ref<PortalSocialState>({
  communityTeamIds: [],
  following: [],
  followers: [],
  followingTotal: 0,
  followersTotal: 0,
});
const socialPageSize = 20;
const followingPage = ref(1);
const followersPage = ref(1);
const followingLoading = ref(false);
const followersLoading = ref(false);
const { teams, loadTeams } = useTeams();
const moments = ref<MomentItem[]>([]);
const momentTotal = ref(0);
const page = ref(1);
const pageSize = 5;

/* 关注列表 / 发现用户 */
const followingVisible = ref(false);
const followersVisible = ref(false);
const teamsVisible = ref(false);
const feedRef = ref<HTMLElement | null>(null);
const feedFlash = ref(false);
const discoverVisible = ref(false);
const discoverKeyword = ref("");
const discoverUsers = ref<DiscoverUser[]>([]);
const discoverTotal = ref(0);
const discoverPage = ref(1);
const discoverPageSize = 8;
const discoverLoading = ref(false);
const followLoadingId = ref("");

const followingIds = computed(
  () => new Set((social.value.following || []).map((u) => u.userId)),
);
const isFollowing = (userId: string) => followingIds.value.has(userId);

const displayName = computed(
  () => profile.value?.nickname || profile.value?.username || clientUsername.value || "球迷",
);
const initial = computed(() => (displayName.value || "U").charAt(0).toUpperCase());

/* 球衣号码：优先使用用户选择的号码，未选择时按用户ID稳定派生 */
const jerseyNumber = computed(() => {
  if (profile.value?.jerseyCustomized) {
    return String(profile.value.jerseyNumber);
  }
  const src = profile.value?.portalUserId || "U";
  let hash = 9;
  for (const ch of src) {
    hash = (hash * 31 + ch.charCodeAt(0)) % 997;
  }
  return String((hash % 99) + 1);
});

const jerseyVisible = ref(false);
const jerseySaving = ref(false);
const pickedNumber = ref(0);

const openJerseyPicker = () => {
  pickedNumber.value = Number(jerseyNumber.value) || 0;
  jerseyVisible.value = true;
};

const saveJersey = async () => {
  jerseySaving.value = true;
  try {
    const res = await updatePortalJersey(pickedNumber.value);
    if (res.code !== 200) {
      ElMessage.error(res.message || "保存失败");
      return;
    }
    profile.value = {
      ...profile.value,
      jerseyNumber: pickedNumber.value,
      jerseyCustomized: true,
    };
    jerseyVisible.value = false;
    ElMessage.success("球衣号码已更新");
  } catch (error) {
    ElMessage.error("保存失败");
  } finally {
    jerseySaving.value = false;
  }
};

const myTeams = computed(() => {
  const ids: number[] = social.value.communityTeamIds || [];
  return ids
    .map((id) => teams.value.find((t) => Number(t.teamId) === Number(id)))
    .filter((team): team is NonNullable<typeof team> => Boolean(team));
});

const report = computed(() => {
  const followers = social.value.followers?.length || 0;
  const following = social.value.following?.length || 0;
  return [
    { label: "社交影响力", value: Math.min(100, followers * 12 + following * 4) },
    { label: "社区活跃度", value: Math.min(100, myTeams.value.length * 22) },
    { label: "内容产出", value: Math.min(100, momentTotal.value * 12) },
  ];
});

const imagesOf = (m: MomentItem) => (Array.isArray(m.images) ? m.images : []);
const logoOf = (t: SportsTeam) =>
  t?.nbaDotComTeamId
    ? nbaTeamLogoUrl(t)
    : "";
const teamName = (teamId?: number) =>
  teamId ? teams.value.find((t) => Number(t.teamId) === Number(teamId))?.name || "" : "";
const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

const openFollowing = async () => {
  if (!social.value.following.length) {
    await loadSocialPage("following", 1, false);
  }
  followingVisible.value = true;
};

const openFollowers = async () => {
  if (!social.value.followers.length) {
    await loadSocialPage("followers", 1, false);
  }
  followersVisible.value = true;
};

const loadMoreFollowing = () => loadSocialPage("following", followingPage.value + 1, true);
const loadMoreFollowers = () => loadSocialPage("followers", followersPage.value + 1, true);

const loadSocialPage = async (
  kind: "following" | "followers",
  targetPage: number,
  append: boolean,
) => {
  const loading = kind === "following" ? followingLoading : followersLoading;
  loading.value = true;
  try {
    const res = await getMySocial({
      followingPage: kind === "following" ? targetPage : followingPage.value,
      followingPageSize: socialPageSize,
      followerPage: kind === "followers" ? targetPage : followersPage.value,
      followerPageSize: socialPageSize,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载失败");
      return;
    }
    const data = res.data || {};
    if (kind === "following") {
      const list = Array.isArray(data.following) ? data.following : [];
      social.value.following = append ? [...social.value.following, ...list] : list;
      social.value.followingTotal = Number(data.followingTotal ?? 0);
      social.value.followersTotal = Number(data.followersTotal ?? 0);
      followingPage.value = targetPage;
    } else {
      const list = Array.isArray(data.followers) ? data.followers : [];
      social.value.followers = append ? [...social.value.followers, ...list] : list;
      social.value.followersTotal = Number(data.followersTotal ?? 0);
      social.value.followingTotal = Number(data.followingTotal ?? 0);
      followersPage.value = targetPage;
    }
    social.value.communityTeamIds = data.communityTeamIds ?? social.value.communityTeamIds;
  } catch {
    ElMessage.error("加载失败");
  } finally {
    loading.value = false;
  }
};

const scrollToFeed = () => {
  feedRef.value?.scrollIntoView({ behavior: "smooth", block: "start" });
  feedFlash.value = true;
  window.setTimeout(() => {
    feedFlash.value = false;
  }, 1200);
};

const goTeams = () => {
  teamsVisible.value = false;
  router.push("/portal/teams");
};

const refreshSocial = async () => {
  followingPage.value = 1;
  followersPage.value = 1;
  await Promise.all([
    loadSocialPage("following", 1, false),
    loadSocialPage("followers", 1, false),
  ]);
};

const refreshSocialCounts = async () => {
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
    const followingTotal = Number(data.followingTotal ?? 0);
    const followersTotal = Number(data.followersTotal ?? 0);
    if (
      Number(social.value.followingTotal || 0) !== followingTotal ||
      Number(social.value.followersTotal || 0) !== followersTotal
    ) {
      social.value.followingTotal = followingTotal;
      social.value.followersTotal = followersTotal;
    }
  } catch {
    /* 静默 */
  }
};

const onSocialVisible = () => {
  if (document.visibilityState === "visible") refreshSocialCounts();
};

const openDiscover = () => {
  discoverVisible.value = true;
  discoverKeyword.value = "";
  loadDiscover(1);
};

const searchDiscover = () => loadDiscover(1);

const loadDiscover = async (targetPage = discoverPage.value) => {
  discoverLoading.value = true;
  try {
    const res = await discoverPortalUsers({
      currentPage: targetPage,
      pageSize: discoverPageSize,
      keyword: discoverKeyword.value || undefined,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载用户失败");
      return;
    }
    discoverUsers.value = (res.data?.users || []) as DiscoverUser[];
    discoverTotal.value = res.data?.total || 0;
    discoverPage.value = targetPage;
  } catch (error) {
    ElMessage.error("加载用户失败");
  } finally {
    discoverLoading.value = false;
  }
};

const toggleFollow = async (targetId: string, targetName: string, forceUnfollow = false) => {
  if (!targetId || followLoadingId.value) {
    return;
  }
  followLoadingId.value = targetId;
  try {
    const following = forceUnfollow || isFollowing(targetId);
    const res = following
      ? await unfollowUser({ targetUserId: targetId })
      : await followUser({ targetUserId: targetId, targetUserName: targetName || targetId });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    ElMessage.success(following ? "已取消关注" : "关注成功");
    await refreshSocial();
    window.dispatchEvent(new CustomEvent("portal-social-updated"));
  } catch (error) {
    ElMessage.error("操作失败");
  } finally {
    followLoadingId.value = "";
  }
};

const loadMoments = async (targetPage = page.value) => {
  if (!profile.value?.portalUserId) return;
  try {
    const res = await getMomentPage({
      currentPage: targetPage,
      pageSize,
      userId: profile.value.portalUserId,
      viewerId: profile.value.portalUserId,
    });
    if (res.code === 200) {
      moments.value = (res.data?.moments || []) as MomentItem[];
      momentTotal.value = res.data?.total || 0;
      page.value = targetPage;
    }
  } catch (error) {
    console.error("加载我的动态失败:", error);
  }
};

const load = async () => {
  if (!isClientLoggedIn.value) {
    openLoginDialog();
    router.replace("/portal");
    return;
  }
  loading.value = true;
  try {
    const [profileRes, socialRes, teamList] = await Promise.all([
      getPortalProfile(),
      getMySocial(),
      loadTeams(),
    ]);
    if (profileRes.code !== 200) {
      ElMessage.error(profileRes.message || "加载个人资料失败");
      return;
    }
    profile.value = profileRes.data as PortalProfileInfo;
    if (socialRes.code === 200) {
      const socialData = socialRes.data || {};
      social.value = {
        ...socialData,
        followers: socialData.followers || [],
        following: socialData.following || [],
        followingTotal: Number(socialData.followingTotal ?? 0),
        followersTotal: Number(socialData.followersTotal ?? 0),
      };
    }
    if (teamList) {
      teams.value = teamList;
    }
    await loadMoments(1);
  } catch (error) {
    console.error("加载个人主页失败:", error);
    ElMessage.error("加载个人主页失败");
  } finally {
    loading.value = false;
  }
};

onMounted(() => {
  load();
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

<style scoped src="./PortalProfile.css"></style>

<style>
/* 弹窗 teleport 到 body，主题样式需全局生效 */
.portal-user-dialog {
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 14px;
}

.portal-user-dialog .el-dialog__title {
  color: var(--portal-text);
  font-weight: 700;
}

.portal-user-dialog .el-dialog__headerbtn .el-dialog__close {
  color: var(--portal-text-secondary);
}

.portal-user-dialog .el-dialog__body {
  padding-top: 8px;
}

.portal-user-dialog .el-empty__description p {
  color: var(--portal-text-muted);
}
</style>

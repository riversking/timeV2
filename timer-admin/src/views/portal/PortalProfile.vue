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
        <div class="jersey" title="选择球衣号码" @click="openJerseyPicker">
          <span class="jersey-edit">编辑</span>
          <div class="jersey-num">{{ jerseyNumber }}</div>
          <div class="jersey-label">PORTAL<br />PLAYER</div>
        </div>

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
        <div class="stat clickable" title="查看我的关注" @click="openFollowing">
          <b>{{ social.followingTotal ?? social.following.length }}</b>
          <span>关注</span>
        </div>
        <div class="stat clickable" title="查看我的粉丝" @click="openFollowers">
          <b>{{ social.followersTotal ?? social.followers.length }}</b>
          <span>粉丝</span>
        </div>
        <div class="stat clickable" title="查看我的球队社区" @click="teamsVisible = true">
          <b>{{ myTeams.length }}</b>
          <span>球队社区</span>
        </div>
        <div class="stat clickable" title="查看我的动态" @click="scrollToFeed">
          <b>{{ momentTotal }}</b>
          <span>动态</span>
        </div>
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

    <!-- 我的关注 -->
    <el-dialog
      v-model="followingVisible"
      title="我的关注"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="social.following.length" class="user-list">
        <div v-for="u in social.following" :key="u.userId" class="user-row">
          <span class="u-avatar">{{ (u.userName || "U").charAt(0).toUpperCase() }}</span>
          <div class="u-info">
            <b>{{ u.userName }}</b>
            <span>{{ u.userId }}</span>
          </div>
          <el-button size="small" plain :loading="followLoadingId === u.userId" @click="toggleFollow(u.userId, u.userName, true)">
            取消关注
          </el-button>
        </div>
      </div>
      <div v-if="social.following.length < (social.followingTotal || 0)" class="load-more">
        <el-button text :loading="followingLoading" @click="loadMoreFollowing">加载更多</el-button>
      </div>
      <el-empty v-if="!social.following.length" description="还没有关注任何人" :image-size="70" />
    </el-dialog>

    <!-- 发现用户 -->
    <el-dialog
      v-model="discoverVisible"
      title="发现球迷"
      width="560px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div class="discover-search">
        <el-input
          v-model="discoverKeyword"
          placeholder="搜索用户名 / 昵称"
          clearable
          @keyup.enter="searchDiscover"
        />
        <el-button type="primary" @click="searchDiscover">搜索</el-button>
      </div>

      <div v-loading="discoverLoading" class="user-list discover-list">
        <div v-for="u in discoverUsers" :key="u.portalUserId" class="user-row">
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
            @click="toggleFollow(u.portalUserId, u.nickname || u.username, false)"
          >
            {{ isFollowing(u.portalUserId) ? "已关注" : "关注" }}
          </el-button>
        </div>
        <el-empty
          v-if="!discoverLoading && !discoverUsers.length"
          description="没有找到其他球迷"
          :image-size="70"
        />
      </div>

      <el-pagination
        v-if="discoverTotal > discoverPageSize"
        v-model:current-page="discoverPage"
        :page-size="discoverPageSize"
        :total="discoverTotal"
        layout="prev, pager, next"
        small
        class="discover-pager"
        @current-change="loadDiscover"
      />
    </el-dialog>

    <!-- 我的粉丝 -->
    <el-dialog
      v-model="followersVisible"
      title="我的粉丝"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="social.followers.length" class="user-list">
        <div v-for="u in social.followers" :key="u.userId" class="user-row">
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
            @click="toggleFollow(u.userId, u.userName, !!u.followed)"
          >
            {{ u.followed ? "已关注" : "回关" }}
          </el-button>
        </div>
      </div>
      <div v-if="social.followers.length < (social.followersTotal || 0)" class="load-more">
        <el-button text :loading="followersLoading" @click="loadMoreFollowers">加载更多</el-button>
      </div>
      <el-empty v-if="!social.followers.length" description="还没有粉丝，去发现更多球迷吧" :image-size="70" />
    </el-dialog>

    <!-- 我的球队社区 -->
    <el-dialog
      v-model="teamsVisible"
      title="我的球队社区"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="myTeams.length" class="user-list">
        <div v-for="t in myTeams" :key="t.teamId" class="user-row">
          <img v-if="logoOf(t)" :src="logoOf(t)" class="u-team-logo" alt="" @error="onImgError" />
          <div class="u-info">
            <b>{{ t.name }}</b>
            <span>{{ t.city }} · 已加入</span>
          </div>
          <el-button size="small" plain @click="goTeams">查看</el-button>
        </div>
      </div>
      <el-empty v-else description="还没有加入球队社区" :image-size="70" />
    </el-dialog>
  <!-- 球衣号码选择 -->
    <el-dialog
      v-model="jerseyVisible"
      title="选择球衣号码"
      width="520px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div class="jersey-grid">
        <div
          v-for="n in 100"
          :key="n"
          class="jersey-cell"
          :class="{ active: pickedNumber === n - 1 }"
          @click="pickedNumber = n - 1"
        >
          {{ n - 1 }}
        </div>
      </div>
      <template #footer>
        <el-button @click="jerseyVisible = false">取消</el-button>
        <el-button type="primary" :loading="jerseySaving" @click="saveJersey">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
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
import { useClientAuth } from "@/composables/useClientAuth";
import { useTeams } from "@/composables/useTeams";
import { usePortalDetail } from "@/composables/usePortalDetail";

const router = useRouter();
const { openTeam } = usePortalDetail();
const { clientUsername, isClientLoggedIn, openLoginDialog } = useClientAuth();

const loading = ref(false);
const avatarError = ref(false);
const profile = ref<any>(null);
const social = ref<any>({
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
const moments = ref<any[]>([]);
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
const discoverUsers = ref<any[]>([]);
const discoverTotal = ref(0);
const discoverPage = ref(1);
const discoverPageSize = 8;
const discoverLoading = ref(false);
const followLoadingId = ref("");

const followingIds = computed(
  () => new Set((social.value.following || []).map((u: any) => u.userId)),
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
    .filter(Boolean);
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

const imagesOf = (m: any) => (Array.isArray(m.images) ? m.images : []);
const logoOf = (t: any) =>
  t?.nbaDotComTeamId
    ? `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg`
    : "";
const teamName = (teamId: number) =>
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
    discoverUsers.value = res.data?.users || [];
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
      moments.value = res.data?.moments || [];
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
    profile.value = profileRes.data;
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

<style scoped>
.clickable,
.team-link {
  cursor: pointer;
}

.profile-page {
  max-width: 1100px;
  margin: 0 auto;
  padding-bottom: 10px;
}

/* ── Hero ── */
.hero {
  position: relative;
  overflow: hidden;
  border-radius: 20px;
  padding: 28px 30px 0;
  margin-bottom: 20px;
  background:
    radial-gradient(circle at 88% 8%, rgba(249, 115, 22, 0.28), transparent 45%),
    radial-gradient(circle at 8% 100%, rgba(37, 99, 235, 0.22), transparent 45%),
    linear-gradient(120deg, #0b1220, #16233a 55%, #0f172a);
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.hero-court {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  opacity: 0.22;
}

.court-line {
  fill: none;
  stroke: rgba(148, 163, 184, 0.55);
  stroke-width: 1.5;
  vector-effect: non-scaling-stroke;
}

.hero-glow {
  position: absolute;
  right: -80px;
  top: -90px;
  width: 320px;
  height: 320px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(249, 115, 22, 0.35), transparent 65%);
  filter: blur(6px);
  pointer-events: none;
}

.hero-main {
  position: relative;
  display: flex;
  align-items: center;
  gap: 26px;
}

/* 球衣卡 */
.jersey {
  position: relative;
  width: 104px;
  height: 118px;
  border-radius: 14px 14px 22px 22px;
  background: linear-gradient(160deg, #f97316, #c2410c 70%);
  box-shadow: 0 12px 28px rgba(234, 88, 12, 0.35), inset 0 0 0 1px rgba(255, 255, 255, 0.25);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  transform: perspective(600px) rotateY(-8deg);
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
}

.jersey:hover {
  transform: perspective(600px) rotateY(-4deg) translateY(-2px);
  box-shadow: 0 16px 34px rgba(234, 88, 12, 0.48), inset 0 0 0 1px rgba(255, 255, 255, 0.32);
}

.jersey-edit {
  position: absolute;
  top: 6px;
  right: 8px;
  font-size: 10px;
  color: rgba(255, 255, 255, 0.8);
  border: 1px solid rgba(255, 255, 255, 0.35);
  border-radius: 8px;
  padding: 0 5px;
  opacity: 0.75;
}

.jersey:hover .jersey-edit {
  opacity: 1;
  background: rgba(0, 0, 0, 0.2);
}

.jersey::before {
  content: "";
  position: absolute;
}

.jersey-num {
  font-size: 40px;
  font-weight: 900;
  color: #fff;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  text-shadow: 0 2px 10px rgba(0, 0, 0, 0.35);
}

.jersey-label {
  font-size: 9px;
  letter-spacing: 2px;
  text-align: center;
  color: rgba(255, 255, 255, 0.85);
  font-weight: 700;
  line-height: 1.35;
}

.identity {
  display: flex;
  align-items: center;
  gap: 18px;
  min-width: 0;
}

.avatar-ring {
  width: 84px;
  height: 84px;
  border-radius: 50%;
  padding: 3px;
  background: linear-gradient(135deg, #fb923c, #2563eb);
  box-shadow: 0 0 0 4px rgba(249, 115, 22, 0.12), 0 8px 24px rgba(0, 0, 0, 0.4);
  flex-shrink: 0;
}

.avatar-img,
.avatar-text {
  width: 100%;
  height: 100%;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #0f172a;
  color: #f8fafc;
  font-size: 32px;
  font-weight: 900;
  object-fit: cover;
}

.identity-text h1 {
  margin: 0 0 4px;
  font-size: 26px;
  font-weight: 900;
  color: #f8fafc;
  letter-spacing: 0.5px;
}

.handle {
  font-size: 13px;
  color: #94a3b8;
  margin-bottom: 10px;
}

.meta {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.chip {
  font-size: 11.5px;
  color: #cbd5e1;
  border: 1px solid rgba(148, 163, 184, 0.35);
  border-radius: 999px;
  padding: 2px 10px;
}

.chip.accent {
  color: #fb923c;
  border-color: rgba(249, 115, 22, 0.5);
  background: rgba(249, 115, 22, 0.1);
}

/* Hero 数据条 */
.hero-stats {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  margin-top: 24px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 14px 6px 16px;
}

.stat + .stat {
  border-left: 1px solid rgba(255, 255, 255, 0.06);
}

.stat b {
  font-size: 24px;
  font-weight: 900;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
  line-height: 1.1;
}

.stat span {
  font-size: 12px;
  color: #94a3b8;
}

/* ── 内容区 ── */
.content-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.65fr) minmax(260px, 1fr);
  gap: 18px;
  align-items: start;
}

.panel {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 16px;
  padding: 16px 18px;
  margin-bottom: 18px;
}

.panel-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 15px;
  font-weight: 800;
  color: #f1f5f9;
  margin-bottom: 14px;
}

.panel-title i {
  width: 4px;
  height: 15px;
  border-radius: 2px;
  background: linear-gradient(180deg, #fb923c, #ea580c);
}

.panel-title .sub {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: #64748b;
}

/* 动态卡 */
.moment-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.moment-card {
  border: 1px solid rgba(255, 255, 255, 0.07);
  background: rgba(15, 23, 42, 0.55);
  border-radius: 12px;
  padding: 12px 14px;
  transition: border-color 0.2s, transform 0.2s;
}

.moment-card:hover {
  border-color: rgba(249, 115, 22, 0.4);
  transform: translateY(-1px);
}

.moment-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.m-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 12px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
}

.m-name {
  font-size: 13px;
  font-weight: 700;
  color: #e2e8f0;
}

.m-time {
  margin-left: auto;
  font-size: 12px;
  color: #64748b;
}

.m-content {
  margin: 0 0 8px;
  font-size: 13.5px;
  line-height: 1.65;
  color: #cbd5e1;
  white-space: pre-wrap;
  word-break: break-word;
}

.m-images {
  display: flex;
  gap: 8px;
  position: relative;
}

.m-image {
  width: 88px;
  height: 88px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.m-more {
  position: absolute;
  right: 8px;
  bottom: 8px;
  font-size: 12px;
  color: #e2e8f0;
  background: rgba(15, 23, 42, 0.75);
  border-radius: 8px;
  padding: 1px 7px;
}

.m-foot {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 10px;
  font-size: 12px;
  color: #94a3b8;
}

.m-act {
  font-variant-numeric: tabular-nums;
}

.m-team {
  margin-left: auto;
  color: #fb923c;
  font-size: 11.5px;
  border: 1px solid rgba(249, 115, 22, 0.4);
  border-radius: 999px;
  padding: 1px 8px;
}

.feed-pager {
  justify-content: center;
  margin-top: 6px;
}

/* 球队 */
.team-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.team-chip {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 6px 10px;
  border-radius: 999px;
  border: 1px solid rgba(249, 115, 22, 0.35);
  background: rgba(15, 23, 42, 0.6);
  font-size: 12.5px;
  color: #e2e8f0;
}

.team-logo {
  width: 20px;
  height: 20px;
  object-fit: contain;
}

.empty-tip {
  margin: 4px 0;
  font-size: 12.5px;
  color: #64748b;
}

/* 球探报告 */
.report {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.report-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.report-label {
  display: flex;
  justify-content: space-between;
  font-size: 12.5px;
  color: #94a3b8;
}

.report-label b {
  color: #fb923c;
  font-variant-numeric: tabular-nums;
}

.report-track {
  height: 7px;
  border-radius: 999px;
  background: rgba(148, 163, 184, 0.16);
  overflow: hidden;
}

.report-bar {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #ea580c, #fb923c);
  box-shadow: 0 0 10px rgba(249, 115, 22, 0.45);
  transition: width 0.6s ease;
}

/* 发现用户按钮 */
.discover-btn {
  position: absolute;
  top: 18px;
  right: 22px;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  border-radius: 999px;
  border: 1px solid rgba(249, 115, 22, 0.55);
  background: rgba(249, 115, 22, 0.12);
  color: #fb923c;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.2s;
}

.discover-btn:hover {
  background: rgba(249, 115, 22, 0.25);
  box-shadow: 0 0 16px rgba(249, 115, 22, 0.35);
}

.discover-btn .plus {
  font-size: 15px;
  font-weight: 900;
}

.stat.clickable {
  cursor: pointer;
  border-radius: 10px;
  transition: background 0.2s;
}

.stat.clickable:hover {
  background: rgba(249, 115, 22, 0.08);
}

/* 关注/发现用户弹窗内容 */
.user-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 360px;
  overflow-y: auto;
}

.discover-list {
  min-height: 120px;
}

.load-more {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

.user-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.07);
}

.u-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  flex-shrink: 0;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
}

.u-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  flex: 1;
}

.u-info b {
  color: #e2e8f0;
  font-size: 13.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.u-info span {
  color: #64748b;
  font-size: 12px;
}

.discover-search {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.discover-pager {
  justify-content: center;
  margin-top: 12px;
}

.u-team-logo {
  width: 34px;
  height: 34px;
  object-fit: contain;
  flex-shrink: 0;
}

/* 点击“动态”滚动到动态区并高亮 */
.feed.flash {
  animation: feed-flash 1.2s ease;
}

@keyframes feed-flash {
  0% {
    box-shadow: 0 0 0 1px rgba(249, 115, 22, 0.85), 0 0 22px rgba(249, 115, 22, 0.35);
  }
  100% {
    box-shadow: 0 0 0 1px rgba(249, 115, 22, 0);
  }
}

/* 球衣号码选择 */
.jersey-grid {
  display: grid;
  grid-template-columns: repeat(10, 1fr);
  gap: 8px;
  max-height: 340px;
  overflow-y: auto;
  padding: 2px;
}

.jersey-cell {
  height: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: rgba(15, 23, 42, 0.65);
  border: 1px solid rgba(255, 255, 255, 0.08);
  color: #cbd5e1;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition: all 0.15s;
}

.jersey-cell:hover {
  border-color: rgba(249, 115, 22, 0.5);
  color: #fb923c;
}

.jersey-cell.active {
  background: linear-gradient(135deg, #f97316, #ea580c);
  border-color: #fb923c;
  color: #fff;
  font-weight: 800;
  box-shadow: 0 0 14px rgba(249, 115, 22, 0.45);
}

@media (max-width: 860px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
  .hero {
    padding: 20px 18px 0;
  }
  .hero-main {
    gap: 16px;
  }
  .jersey {
    width: 84px;
    height: 100px;
  }
  .jersey-num {
    font-size: 32px;
  }
  .avatar-ring {
    width: 64px;
    height: 64px;
  }
  .avatar-text {
    font-size: 24px;
  }
  .identity-text h1 {
    font-size: 20px;
  }
}
</style>

<style>
/* 弹窗 teleport 到 body，主题样式需全局生效 */
.portal-user-dialog {
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 14px;
}

.portal-user-dialog .el-dialog__title {
  color: #f1f5f9;
  font-weight: 700;
}

.portal-user-dialog .el-dialog__headerbtn .el-dialog__close {
  color: #94a3b8;
}

.portal-user-dialog .el-dialog__body {
  padding-top: 8px;
}

.portal-user-dialog .el-empty__description p {
  color: #64748b;
}
</style>

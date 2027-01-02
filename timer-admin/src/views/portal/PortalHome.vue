<template>
  <div class="portal-home">
    <!-- Hero 区 -->
    <section class="hero">
      <div class="hero-inner">
        <h1 class="hero-title">NBA 数据中心</h1>
        <p class="hero-sub">球员 · 球队 · 赛程 · 热点资讯，一站掌握</p>
        <div class="hero-stats">
          <div class="stat">
            <span class="num">{{ playerTotal }}</span>
            <span class="label">球员</span>
          </div>
          <div class="divider"></div>
          <div class="stat">
            <span class="num">{{ teamTotal }}</span>
            <span class="label">球队</span>
          </div>
          <div class="divider"></div>
          <div class="stat">
            <span class="num">{{ gameTotal }}</span>
            <span class="label">场赛程</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 最近的比赛 + 新闻资讯 两栏布局 -->
    <section class="section news-recent-layout">
      <!-- 左侧：最近的比赛 -->
      <aside class="recent-side">
        <div class="section-header">
          <h2 class="section-title">最近的比赛</h2>
          <router-link to="/portal/schedule" class="more-link">全部赛程 →</router-link>
        </div>
        <div v-loading="loadingRecent" class="recent-list">
          <div
            v-for="g in recentGames"
            :key="g.gameId"
            class="recent-item"
            role="button"
            tabindex="0"
            @click="goGameDetail(g)"
            @keydown.enter.prevent="goGameDetail(g)"
            @keydown.space.prevent="goGameDetail(g)"
          >
            <div class="recent-top">
              <span class="recent-date">{{ formatDay(g.day) }}</span>
              <span v-if="g.channel" class="recent-channel">{{ g.channel }}</span>
            </div>
            <div class="recent-match">
              <span class="team away team-link" @click.stop="openTeamByKey(g.awayTeam)">{{ g.awayTeam }}</span>
              <span class="at">@</span>
              <span class="team home team-link" @click.stop="openTeamByKey(g.homeTeam)">{{ g.homeTeam }}</span>
            </div>
            <div class="recent-bottom">
              <template v-if="hasScore(g)">
                <span class="score" :class="{ win: (g.awayTeamScore ?? 0) > (g.homeTeamScore ?? 0) }">{{ g.awayTeamScore }}</span>
                <span class="score-sep">-</span>
                <span class="score" :class="{ win: (g.homeTeamScore ?? 0) > (g.awayTeamScore ?? 0) }">{{ g.homeTeamScore }}</span>
                <span v-if="g.isLive" class="live-flag">LIVE</span>
              </template>
              <span v-else class="recent-time">{{ formatGameTime(g.dateTime) }}</span>
            </div>
          </div>
          <el-empty
            v-if="!loadingRecent && !recentGames.length"
            description="暂无比赛"
            :image-size="60"
          />
        </div>
      </aside>

      <!-- 右侧：新闻资讯 -->
      <div class="news-main">
        <div class="section-header">
          <h2 class="section-title">新闻资讯</h2>
          <div class="news-header-right">
            <span class="source-tag">来源 ESPN</span>
            <router-link to="/portal/news" class="more-link">更多资讯 →</router-link>
          </div>
        </div>
        <div v-loading="loadingNews" class="news-grid">
          <div
            v-for="n in news"
            :key="n.link"
            class="news-card"
            role="button"
            tabindex="0"
            @click="openDetail(n)"
            @keydown.enter.prevent="openDetail(n)"
            @keydown.space.prevent="openDetail(n)"
          >
            <div class="news-img-box">
              <img
                v-if="n.imageUrl"
                :src="n.imageUrl"
                :alt="n.title || '新闻图片'"
                class="news-img"
                loading="lazy"
                @error="onImgError"
              />
              <div v-else class="news-img-placeholder">🏀</div>
            </div>
            <div class="news-body">
              <h3 class="news-title">{{ n.title }}</h3>
              <p class="news-desc">{{ n.description }}</p>
              <div class="news-time">{{ formatTime(n.published) }}</div>
            </div>
          </div>
        </div>
        <el-empty
          v-if="!loadingNews && !news.length"
          description="暂无新闻，稍后再来看看"
        />
      </div>
    </section>

    <!-- 球员速览 -->
    <section class="section">
      <div class="section-header">
        <h2 class="section-title">球员速览</h2>
        <router-link to="/portal/players" class="more-link">查看全部 →</router-link>
      </div>
      <div v-loading="loadingPlayers" class="player-grid">
        <div
          v-for="p in players"
          :key="p.playerId"
          class="player-card"
          role="button"
          tabindex="0"
          @click="handlePlayerClick(p)"
          @keydown.enter.prevent="handlePlayerClick(p)"
          @keydown.space.prevent="handlePlayerClick(p)"
        >
          <div class="photo-box">
            <img
              v-if="p.photoUrl"
              :src="p.photoUrl"
              :alt="`${p.firstName || ''} ${p.lastName || ''} 头像`"
              class="player-photo"
              loading="lazy"
              @error="onImgError"
            />
            <div v-else class="photo-fallback">{{ (p.lastName || "?").charAt(0) }}</div>
          </div>
          <div class="player-name">{{ p.firstName }} {{ p.lastName }}</div>
          <div class="player-meta">
            <span class="team-tag team-link" @click.stop="openTeamByKey(p.team)">{{ p.team }}</span>
            <span>#{{ p.jersey }} · {{ p.position }}</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 新闻详情弹窗（站内渲染，不跳转） -->
    <NewsDetailDialog v-model="detailVisible" :news="currentNews" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch, onMounted } from "vue";
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import { getPlayerPage, getGamePage, getNews, getRecentGames } from "@/api/portal";
import NewsDetailDialog from "@/components/portal/NewsDetailDialog.vue";
import { formatDateTime as formatTime } from "@/utils/format";
import { useScoreStream } from "@/composables/portal/useScoreStream";
import { useTeams } from "@/composables/portal/useTeams";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import type { ScheduleGame } from "@/types/portal/portalSports";
import type { NewsItem, PortalPlayer } from "@/types/portal/portalEntities";

const router = useRouter();
const { isClientLoggedIn, openLoginDialog } = useClientAuth();

// 门控暂存：未登录点球员卡 → 登录成功后自动跳转球员页打开详情
const pendingPlayerId = ref<number | null>(null);

const players = ref<PortalPlayer[]>([]);
const news = ref<NewsItem[]>([]);
const recentGames = ref<ScheduleGame[]>([]);
const loadingPlayers = ref(false);
const loadingNews = ref(false);
const loadingRecent = ref(false);

// 新闻详情弹窗：点击新闻卡片站内渲染，不跳转 ESPN
const detailVisible = ref(false);
const currentNews = ref<NewsItem | null>(null);

const openDetail = (n: NewsItem) => {
  currentNews.value = n;
  detailVisible.value = true;
};

const playerTotal = ref(0);
const teamTotal = ref(0);
const { teams, loadTeams: loadSharedTeams } = useTeams();
const teamIdMap = computed<Record<string, number>>(() =>
  Object.fromEntries(
    teams.value
      .filter((t) => t.key !== undefined)
      .map((t) => [t.key as string, t.teamId]),
  ),
);
const openTeamByKey = (key?: string) => {
  if (!key) return;
  const teamId = teamIdMap.value[key];
  if (teamId) {
    router.push({ name: "PortalTeamDetail", params: { teamId: String(teamId) } });
  }
};
const gameTotal = ref(0);

const loadPlayers = async () => {
  loadingPlayers.value = true;
  try {
    const res = await getPlayerPage({ currentPage: 1, pageSize: 8 });
    if (res.code === 200) {
      players.value = (res.data?.players || []) as PortalPlayer[];
      playerTotal.value = res.data?.total || 0;
    }
  } catch (error) {
    console.error("加载球员失败:", error);
  } finally {
    loadingPlayers.value = false;
  }
};

const loadTeams = async () => {
  try {
    const list = await loadSharedTeams();
    teamTotal.value = list.length;
  } catch (error) {
    console.error("加载球队统计失败:", error);
  }
};

const loadGames = async () => {
  try {
    const res = await getGamePage({ currentPage: 1, pageSize: 1 });
    if (res.code === 200) {
      gameTotal.value = res.data?.total || 0;
    }
  } catch (error) {
    console.error("加载赛程统计失败:", error);
  }
};

const loadNews = async () => {
  loadingNews.value = true;
  try {
    const res = await getNews({ limit: 9 });
    if (res.code === 200) {
      news.value = (res.data?.news || []) as NewsItem[];
    }
  } catch (error) {
    console.error("加载新闻失败:", error);
  } finally {
    loadingNews.value = false;
  }
};

const loadRecentGames = async () => {
  loadingRecent.value = true;
  try {
    const res = await getRecentGames();
    if (res.code === 200) {
      recentGames.value = (res.data?.games || []) as ScheduleGame[];
    }
  } catch (error) {
    console.error("加载最近比赛失败:", error);
  } finally {
    loadingRecent.value = false;
  }
};

/** 已完场或已产生比分时展示比分 */
const hasScore = (g: ScheduleGame) => {
  if (g.isClosed) {
    return true;
  }
  return (g.awayTeamScore || 0) + (g.homeTeamScore || 0) > 0;
};

// 比分实时推送：更新对应比赛卡片（比分 / 完场 / LIVE 标记）
useScoreStream({
  onScoreUpdate: (data) => {
    const game = recentGames.value.find((g) => g.gameId === data.gameId);
    if (!game) {
      return;
    }
    game.awayTeamScore = data.awayTeamScore;
    game.homeTeamScore = data.homeTeamScore;
    game.isClosed = data.isClosed;
    game.isLive = !data.isClosed;
  },
});

/** 首页球员卡点击：详情门控——未登录先提示登录，已登录跳到球员页并打开详情 */
const handlePlayerClick = (p: PortalPlayer) => {
  const playerId = Number(p.playerId ?? p.id);
  if (!Number.isFinite(playerId) || playerId <= 0) return;
  if (!isClientLoggedIn.value) {
    ElMessage.warning("查看球员详情需要登录");
    pendingPlayerId.value = playerId;
    openLoginDialog();
    return;
  }
  goPlayerDetail(playerId);
};

const goPlayerDetail = (playerId: number) => {
  router.push({ path: "/portal/players", query: { focus: String(playerId) } });
};

/** 最近的比赛点击 → 比赛详情页（每节比分 + 球员数据） */
const goGameDetail = (g: ScheduleGame) => {
  if (g.gameId === undefined) return;
  router.push(`/portal/game/${g.gameId}`);
};

// 登录成功后自动衔接暂存的球员详情
watch(isClientLoggedIn, (loggedIn) => {
  if (loggedIn && pendingPlayerId.value) {
    const id = pendingPlayerId.value;
    pendingPlayerId.value = null;
    goPlayerDetail(id);
  }
});

const onImgError = (e: Event) => {
  const img = e.target as HTMLImageElement;
  img.style.visibility = "hidden";
};

/** 比赛日 "2026-10-20" → "10-20" */
const formatDay = (day?: string) => {
  if (!day || day.length < 10) return day || "-";
  return day.slice(5, 10);
};

/** 比赛时间 "2026-10-20 15:00:00" → "10-20 15:00" */
const formatGameTime = (dt?: string) => {
  if (!dt) return "-";
  const m = dt.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
  if (!m) return dt;
  return `${m[2]}-${m[3]} ${m[4]}:${m[5]}`;
};

onMounted(() => {
  loadPlayers();
  loadTeams();
  loadGames();
  loadNews();
  loadRecentGames();
});
</script>

<style scoped src="./PortalHome.css"></style>

<style>
.recent-item:focus-visible,
.news-card:focus-visible,
.player-card:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}
</style>

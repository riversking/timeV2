<template>
  <div v-loading="loading" class="team-detail-page">
    <div class="detail-nav">
      <button class="back-btn" @click="goBack">
        <el-icon :size="14"><ArrowLeft /></el-icon>
        <span>返回</span>
      </button>
      <span class="nav-title">球队详情</span>
    </div>

    <template v-if="team">
      <!-- 球队头图 -->
      <section
        class="team-hero"
        :style="{
          '--team-primary': primaryColor,
          '--team-secondary': secondaryColor,
        }"
      >
        <div class="hero-noise"></div>
        <div class="hero-content">
          <div class="hero-logo">
            <img v-if="teamLogo(team)" :src="teamLogo(team)" alt="team logo" @error="onImgError" />
            <span v-else class="hero-logo-fallback">{{ team.key }}</span>
          </div>
          <div class="hero-info">
            <div class="hero-kicker">{{ conferenceLabel(team.conference) }} · {{ team.division || "NBA" }}</div>
            <h1 class="hero-name">
              {{ team.city }} <b>{{ team.name }}</b>
            </h1>
            <div class="hero-meta">
              <span class="hero-chip">{{ team.key }}</span>
              <span v-if="team.headCoach" class="hero-chip">主教练 {{ team.headCoach }}</span>
              <span v-if="standing" class="hero-chip">{{ rankText }}</span>
            </div>
          </div>
          <div v-if="standing" class="hero-record">
            <div class="hero-record-top">
              <b class="record-wins">{{ standing.wins }}<small>胜</small></b>
              <b class="record-losses">{{ standing.losses }}<small>负</small></b>
            </div>
            <div
              class="hero-record-bar"
              role="img"
              :aria-label="`${standing.wins} 胜 ${standing.losses} 负`"
            >
              <i class="record-win" :style="{ width: `${winPercent}%` }"></i>
              <i
                class="record-loss"
                :style="{ width: recordTotal ? `${100 - winPercent}%` : '0%' }"
              ></i>
            </div>
            <em v-if="seasonText" class="hero-record-season">{{ seasonText }}</em>
          </div>
          <div class="hero-actions">
            <button
              class="join-btn"
              :class="{ joined: joined }"
              :disabled="joinUpdating"
              @click="toggleJoin"
            >
              {{ joined ? "已加入社区" : "加入社区" }}
            </button>
          </div>
        </div>
      </section>

      <!-- Tab 导航 -->
      <nav class="tab-bar">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          class="tab-btn"
          :class="{ active: activeTab === tab.key }"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
        </button>
      </nav>

      <!-- 赛程 -->
      <section v-if="activeTab === 'schedule'" class="tab-panel">
        <div class="panel-block">
          <div class="block-title"><i></i>近期比赛</div>
          <div v-if="pastGames.length" class="game-list">
            <div
              v-for="g in pastGames"
              :key="g.gameId"
              class="game-row"
              @click="openGame(g.gameId)"
            >
              <div class="game-date">
                <b>{{ shortDay(g.day) }}</b>
                <span>{{ weekday(g.day) }}</span>
              </div>
              <div class="game-opponent">
                <img v-if="opponentLogo(g)" :src="opponentLogo(g)" class="opp-logo" alt="" @error="onImgError" />
                <span v-else class="opp-fallback">{{ opponentKey(g) }}</span>
                <span class="opp-name">{{ opponentName(g) }}</span>
                <span class="venue-tag">{{ isHome(g) ? "主" : "客" }}</span>
              </div>
              <div class="game-score" :class="resultClass(g)">
                {{ scoreText(g) }}
              </div>
              <span class="game-status">{{ statusLabel(g) }}</span>
            </div>
          </div>
          <el-empty v-else description="暂无近期比赛" :image-size="70" />
        </div>

        <div class="panel-block">
          <div class="block-title"><i></i>未来赛程</div>
          <div v-if="futureGames.length" class="game-list">
            <div
              v-for="g in futureGames"
              :key="g.gameId"
              class="game-row"
              @click="openGame(g.gameId)"
            >
              <div class="game-date">
                <b>{{ shortDay(g.day) }}</b>
                <span>{{ weekday(g.day) }}</span>
              </div>
              <div class="game-opponent">
                <img v-if="opponentLogo(g)" :src="opponentLogo(g)" class="opp-logo" alt="" @error="onImgError" />
                <span v-else class="opp-fallback">{{ opponentKey(g) }}</span>
                <span class="opp-name">{{ opponentName(g) }}</span>
                <span class="venue-tag">{{ isHome(g) ? "主" : "客" }}</span>
              </div>
              <div class="game-time">{{ clockText(g) }}</div>
              <span class="game-status">{{ statusLabel(g) }}</span>
            </div>
          </div>
          <el-empty v-else description="暂无未来赛程" :image-size="70" />
        </div>
      </section>

      <!-- 阵容 -->
      <section v-else-if="activeTab === 'roster'" class="tab-panel">
        <div class="panel-block">
          <div class="block-title">
            <i></i>球队阵容
            <span class="block-sub">{{ roster.length }} 人</span>
          </div>
          <div v-if="roster.length" class="roster-grid">
            <div
              v-for="p in roster"
              :key="p.playerId || p.id"
              class="player-card clickable"
              @click="openPlayer(p.playerId || p.id)"
            >
              <div class="player-photo">
                <img v-if="p.photoUrl" :src="p.photoUrl" alt="" loading="lazy" @error="onImgError" />
                <span v-else class="player-initial">{{ (p.lastName || p.firstName || "?").charAt(0) }}</span>
                <span class="jersey-badge">{{ p.jersey }}</span>
              </div>
              <div class="player-name">{{ p.firstName }} {{ p.lastName }}</div>
              <div class="player-meta">
                <span>{{ positionLabel(p.position) }}</span>
                <span v-if="heightText(p.height)">{{ heightText(p.height) }}</span>
                <span v-if="p.weight">{{ p.weight }} 磅</span>
              </div>
              <div v-if="p.experience" class="player-exp">{{ p.experience }} 年经验</div>
            </div>
          </div>
          <el-empty v-else description="暂无阵容数据" :image-size="70" />
        </div>
      </section>

      <!-- 数据 -->
      <section v-else class="tab-panel">
        <div v-if="standing" class="stat-cards">
          <div class="stat-card">
            <span>战绩</span>
            <b>{{ standing.wins }}-{{ standing.losses }}</b>
            <em>胜率 {{ pctText }}</em>
          </div>
          <div class="stat-card">
            <span>场均得分</span>
            <b>{{ toFixed(standing.pointsPerGameFor) }}</b>
            <em>联盟进攻</em>
          </div>
          <div class="stat-card">
            <span>场均失分</span>
            <b>{{ toFixed(standing.pointsPerGameAgainst) }}</b>
            <em>联盟防守</em>
          </div>
          <div class="stat-card">
            <span>近 10 场</span>
            <b>{{ standing.lastTenWins }}-{{ standing.lastTenLosses }}</b>
            <em>{{ standing.streakDescription || "—" }}</em>
          </div>
        </div>

        <div class="panel-block">
          <div class="block-title">
            <i></i>球队数据
            <div class="mode-toggle">
              <button
                class="mode-btn"
                :class="{ active: statsMode === 'avg' }"
                @click="statsMode = 'avg'"
              >
                场均
              </button>
              <button
                class="mode-btn"
                :class="{ active: statsMode === 'total' }"
                @click="statsMode = 'total'"
              >
                总计
              </button>
            </div>
          </div>
          <div v-if="teamStats?.lines?.length" class="stats-chart">
            <div v-for="line in teamStats.lines" :key="line.key" class="chart-row">
              <div class="chart-label">
                <i class="chart-rank" :class="{ elite: (line.rank ?? 0) <= 5 }">#{{ line.rank }}</i>
                <span>{{ line.label }}</span>
              </div>
              <div class="chart-track">
                <div class="chart-bar" :style="{ width: barWidth(line) + '%' }"></div>
                <div
                  v-if="statsMode === 'avg' && Number(line.leagueAvg) > 0"
                  class="chart-marker"
                  :style="{ left: leagueMarker(line) + '%' }"
                  :title="`联盟平均 ${statLeagueAvg(line)}`"
                ></div>
              </div>
              <div class="chart-value">
                <b>{{ statValue(line) }}</b>
                <span v-if="statsMode === 'avg'">平均 {{ statLeagueAvg(line) }}</span>
                <span v-else>联盟最高 {{ statLeagueMax(line) }}</span>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无球队数据" :image-size="70" />
        </div>

        <div class="panel-block">
          <div class="block-title"><i></i>球队数据王</div>
          <template v-if="leaderGroups.some((g) => g.players.length)">
            <div class="leader-tabs">
              <button
                v-for="group in leaderGroups"
                :key="group.statType"
                class="leader-tab-btn"
                :class="{ active: activeLeaderTab === group.statType }"
                @click="activeLeaderTab = group.statType"
              >
                {{ group.label.replace("场均", "") }}
              </button>
            </div>

            <div v-if="champion" class="leader-panel">
              <div class="leader-champion clickable" @click="openPlayer(champion.playerId)">
                <span class="champion-crown">TOP 1</span>
                <div class="champion-avatar">
                  <span class="leader-initial">{{ (champion.name || "?").charAt(0) }}</span>
                  <img
                    v-if="champion.photoUrl"
                    :src="champion.photoUrl"
                    alt=""
                    @error="onImgError"
                  />
                </div>
                <div class="champion-info">
                  <div class="champion-name">{{ champion.name }}</div>
                  <div class="champion-meta">
                    {{ champion.position || "-" }} · {{ champion.games }} 场
                  </div>
                </div>
                <div class="champion-value">
                  <b>{{ toFixed(champion.value) }}</b>
                  <span>{{ activeLeaderGroup?.label }}</span>
                </div>
              </div>

              <div class="leader-list">
                <div v-for="p in challengers" :key="p.playerId" class="leader-row clickable" @click="openPlayer(p.playerId)">
                  <span class="leader-rank">{{ p.rank }}</span>
                  <div class="leader-avatar">
                    <span class="leader-initial">{{ (p.name || "?").charAt(0) }}</span>
                    <img
                      v-if="p.photoUrl"
                      :src="p.photoUrl"
                      alt=""
                      @error="onImgError"
                    />
                  </div>
                  <div class="leader-info">
                    <span class="leader-name">{{ p.name }}</span>
                    <span class="leader-meta">{{ p.position || "-" }} · {{ p.games }} 场</span>
                  </div>
                  <b class="leader-value">{{ toFixed(p.value) }}</b>
                </div>
                <div v-if="!challengers.length" class="leader-empty">暂无更多球员</div>
              </div>
            </div>
            <el-empty v-else description="暂无数据" :image-size="60" />
          </template>
          <el-empty v-else description="暂无数据榜" :image-size="70" />
        </div>
      </section>
    </template>

    <el-empty v-else-if="!loading" description="球队不存在" :image-size="80" />
    <PortalPlayerDialog v-model="playerVisible" :player-id="activePlayerId" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import { ArrowLeft } from "@element-plus/icons-vue";
import {
  getGamePage,
  getMySocial,
  getPlayerPage,
  getTeamDetail,
  getTeamSeasonStats,
  getTeamStandings,
  joinCommunity,
  leaveCommunity,
} from "@/api/portal";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { useTeams } from "@/composables/portal/useTeams";
import type { ScheduleGame, StandingRow, StatLine, SportsTeam } from "@/types/portal/portalSports";
import type { RosterPlayer, TeamDetail, TeamLeaderGroup, TeamSeasonStats, TeamStatLine } from "@/types/portal/portalEntities";
import { teamLogo as logoForTeam, conferenceLabel, positionLabel, heightText, toFixed, statValue as formatStatValue, statLeagueAvg, statLeagueMax, barWidth as computeBarWidth, leagueMarker, today, shortDay, weekday, clockText, opponentKey as computeOpponentKey, ourScore as computeOurScore, oppScore as computeOppScore, scoreText as computeScoreText, resultClass as computeResultClass, statusLabel } from "@/utils/portal/portalTeamDetail";

const route = useRoute();
const router = useRouter();
const { playerVisible, activePlayerId, openPlayer } = usePortalDetail();
const { isClientLoggedIn, openLoginDialog } = useClientAuth();

const teamId = Number(route.params.teamId);
const loading = ref(true);
const team = ref<TeamDetail | null>(null);
const { teams, loadTeams } = useTeams();
const standing = ref<StandingRow | null>(null);
const pastGames = ref<ScheduleGame[]>([]);
const futureGames = ref<ScheduleGame[]>([]);
const roster = ref<RosterPlayer[]>([]);
const teamStats = ref<TeamSeasonStats | null>(null);
const statsMode = ref<"avg" | "total">("avg");
const joined = ref(false);
const joinUpdating = ref(false);

const activeTab = ref<"schedule" | "roster" | "stats">("schedule");
const tabs = [
  { key: "schedule" as const, label: "赛程" },
  { key: "roster" as const, label: "阵容" },
  { key: "stats" as const, label: "数据" },
];

const primaryColor = computed(() =>
  team.value?.primaryColor ? `#${team.value.primaryColor}` : "#f97316",
);
const secondaryColor = computed(() =>
  team.value?.secondaryColor ? `#${team.value.secondaryColor}` : "#1e293b",
);

const pctText = computed(() =>
  standing.value ? `${(Number(standing.value.winPct || 0) * 100).toFixed(1)}%` : "-",
);
const recordTotal = computed(
  () => Number(standing.value?.wins || 0) + Number(standing.value?.losses || 0),
);
const winPercent = computed(() => {
  if (!recordTotal.value) return 0;
  return Math.round((Number(standing.value?.wins || 0) / recordTotal.value) * 1000) / 10;
});
const seasonText = ref("");
const rankText = computed(() => {
  if (!standing.value) return "";
  const conf = conferenceLabel(team.value?.conference);
  return `${conf}第 ${standing.value.conferenceRank || "-"} · 分区第 ${standing.value.divisionRank || "-"}`;
});

const leaderGroups = computed<TeamLeaderGroup[]>(() => teamStats.value?.leaders || []);
const activeLeaderTab = ref("");
const activeLeaderGroup = computed(
  () =>
    leaderGroups.value.find((group) => group.statType === activeLeaderTab.value) ||
    leaderGroups.value[0],
);
const champion = computed(() => activeLeaderGroup.value?.players?.[0] || null);
const challengers = computed(() => (activeLeaderGroup.value?.players || []).slice(1));

const teamLogo = (t: TeamDetail | SportsTeam | null | undefined) => logoForTeam(t);

const statValue = (line: StatLine) => formatStatValue(line, statsMode.value);
const barWidth = (line: StatLine) => computeBarWidth(line, statsMode.value);

const computeHome = (g: ScheduleGame) => g.homeTeam === team.value?.key;
const isHome = (g: ScheduleGame) => computeHome(g);
const opponentKey = (g: ScheduleGame) => computeOpponentKey(g, team.value?.key || "");
const opponentTeam = (g: ScheduleGame) =>
  teams.value.find((t) => t.key === opponentKey(g)) || null;
const opponentLogo = (g: ScheduleGame) => teamLogo(opponentTeam(g));
const opponentName = (g: ScheduleGame) => {
  const t = opponentTeam(g);
  return t ? `${t.city} ${t.name}` : opponentKey(g);
};

const ourScore = (g: ScheduleGame) => computeOurScore(g, team.value?.key || "");
const oppScore = (g: ScheduleGame) => computeOppScore(g, team.value?.key || "");
const scoreText = (g: ScheduleGame) => computeScoreText(g, team.value?.key || "");
const resultClass = (g: ScheduleGame) => computeResultClass(g, team.value?.key || "");

const openGame = (gameId?: number | string) => {
  if (gameId === undefined || gameId === null || gameId === "") return;
  router.push(`/portal/game/${gameId}`);
};

const goBack = () => {
  if (window.history.state?.back) {
    router.back();
  } else {
    router.push("/portal/teams");
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

const loadSchedule = async (season: number) => {
  const day = today();
  const base = { season, teamId, pageSize: 8, anchorDay: day };
  const [pastRes, futureRes] = await Promise.all([
    getGamePage({ ...base, currentPage: 1, timelineMode: "backward" }),
    getGamePage({ ...base, currentPage: 1, timelineMode: "forward" }),
  ]);
  const past: ScheduleGame[] = pastRes.code === 200 ? pastRes.data?.games || [] : [];
  // backward 服务端已反转为正序，展示时最新在前
  pastGames.value = [...past].reverse();
  futureGames.value = futureRes.code === 200 ? futureRes.data?.games || [] : [];
};


const seasonOf = (res: { code?: number; data?: { season?: number } } | null) =>
  res?.code === 200 ? Number(res.data?.season || 0) : 0;

const load = async () => {
  if (!isClientLoggedIn.value) {
    ElMessage.warning("查看球队详情需要登录");
    openLoginDialog();
    router.replace("/portal/teams");
    return;
  }
  if (!Number.isFinite(teamId)) {
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const [detailRes, teamList, standingsRes, socialRes] = await Promise.all([
      getTeamDetail({ teamId }),
      loadTeams(),
      getTeamStandings({ season: 0 }),
      getMySocial().catch(() => null),
    ]);
    if (detailRes.code !== 200 || !detailRes.data?.team) {
      ElMessage.error(detailRes.message || "获取球队详情失败");
      return;
    }
    team.value = detailRes.data.team as TeamDetail;
    teams.value = teamList || [];
    const standings: StandingRow[] = standingsRes.code === 200 ? standingsRes.data?.standings || [] : [];
    standing.value =
      standings.find((s) => Number(s.teamId) === Number(teamId)) || null;
    if (socialRes?.code === 200) {
      joined.value = (socialRes.data?.communityTeamIds || [])
        .map(Number)
        .includes(Number(teamId));
    }

    const season = seasonOf(standingsRes) || 0;
    seasonText.value = season
      ? `${String(season - 1).slice(-2)}-${String(season).slice(-2)}常规赛`
      : "";
    const [rosterRes, statsRes] = await Promise.all([
      getPlayerPage({ currentPage: 1, pageSize: 100, teamId }),
      getTeamSeasonStats({ teamId, season }),
      loadSchedule(season),
    ]);
    teamStats.value = statsRes.code === 200 ? (statsRes.data as TeamSeasonStats | null) : null;
    activeLeaderTab.value = (teamStats.value?.leaders || [])[0]?.statType || "";
    roster.value =
      rosterRes.code === 200
        ? [...((rosterRes.data?.players || []) as RosterPlayer[])].sort(
            (a, b) => (Number(a.jersey) || 99) - (Number(b.jersey) || 99),
          )
        : [];
  } catch (error) {
    console.error("加载球队详情失败:", error);
    ElMessage.error("加载球队详情失败");
  } finally {
    loading.value = false;
  }
};

const toggleJoin = async () => {
  if (joinUpdating.value) return;
  joinUpdating.value = true;
  try {
    const res = joined.value
      ? await leaveCommunity({ teamId })
      : await joinCommunity({ teamId });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    joined.value = !joined.value;
    ElMessage.success(joined.value ? "已加入社区" : "已退出社区");
  } catch (error) {
    ElMessage.error("操作失败，请稍后重试");
  } finally {
    joinUpdating.value = false;
  }
};

onMounted(load);
</script>

<style scoped src="./PortalTeamDetail.css"></style>
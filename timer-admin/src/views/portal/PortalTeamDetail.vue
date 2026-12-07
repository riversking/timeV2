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
                <i class="chart-rank" :class="{ elite: line.rank <= 5 }">#{{ line.rank }}</i>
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
          <template v-if="leaderGroups.some((g: any) => g.players.length)">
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
import { usePortalDetail } from "@/composables/usePortalDetail";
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
import { useClientAuth } from "@/composables/useClientAuth";
import { useTeams } from "@/composables/useTeams";

const route = useRoute();
const router = useRouter();
const { playerVisible, activePlayerId, openPlayer } = usePortalDetail();
const { isClientLoggedIn, openLoginDialog } = useClientAuth();

const teamId = Number(route.params.teamId);
const loading = ref(true);
const team = ref<any>(null);
const { teams, loadTeams } = useTeams();
const standing = ref<any>(null);
const pastGames = ref<any[]>([]);
const futureGames = ref<any[]>([]);
const roster = ref<any[]>([]);
const teamStats = ref<any>(null);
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

const leaderGroups = computed(() => teamStats.value?.leaders || []);
const activeLeaderTab = ref("");
const activeLeaderGroup = computed(
  () =>
    leaderGroups.value.find((group: any) => group.statType === activeLeaderTab.value) ||
    leaderGroups.value[0],
);
const champion = computed(() => activeLeaderGroup.value?.players?.[0] || null);
const challengers = computed(() => (activeLeaderGroup.value?.players || []).slice(1));

const teamLogo = (t: any) =>
  t?.nbaDotComTeamId
    ? `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg`
    : "";

const conferenceLabel = (conf: string) => {
  if (conf === "Eastern") return "东部";
  if (conf === "Western") return "西部";
  return conf || "-";
};

const positionLabel = (pos: string) => {
  const map: Record<string, string> = {
    PG: "控球后卫",
    SG: "得分后卫",
    SF: "小前锋",
    PF: "大前锋",
    C: "中锋",
    G: "后卫",
    F: "前锋",
  };
  return map[pos] || pos || "-";
};

const heightText = (height: number) => {
  if (!height || height <= 0) return "";
  // 数据源身高多为厘米（如 197），兼容旧数据为英寸（<100）的情况
  const inches = height > 100 ? Math.round(height / 2.54) : height;
  return `${Math.floor(inches / 12)}'${inches % 12}"`;
};

const toFixed = (value: unknown) => Number(value || 0).toFixed(1);

/* 数据表展示：命中率始终按百分比，其他按 场均/总计 切换 */
const statValue = (line: any) => {
  if (line.percentage) {
    return `${Number(line.value || 0).toFixed(1)}%`;
  }
  return statsMode.value === "total"
    ? Number(line.total || 0).toFixed(0)
    : Number(line.value || 0).toFixed(1);
};

const statLeagueAvg = (line: any) =>
  line.percentage
    ? `${Number(line.leagueAvg || 0).toFixed(1)}%`
    : Number(line.leagueAvg || 0).toFixed(1);

const statLeagueMax = (line: any) =>
  line.percentage
    ? `${Number(line.leagueMax || 0).toFixed(1)}%`
    : Number(line.leagueMaxTotal || 0).toFixed(0);

/* 柱状图：按联盟最高值归一，命中率与计数项分别使用对应口径 */
const barWidth = (line: any) => {
  const isTotal = statsMode.value === "total" && !line.percentage;
  const raw = isTotal ? Number(line.total || 0) : Number(line.value || 0);
  const max = isTotal ? Number(line.leagueMaxTotal || 0) : Number(line.leagueMax || 0);
  if (!max) return 0;
  return Math.max(3, Math.min(100, (raw / max) * 100));
};

const leagueMarker = (line: any) => {
  const max = Number(line.leagueMax || 0);
  if (!max) return 0;
  return Math.min(100, Math.max(0, (Number(line.leagueAvg || 0) / max) * 100));
};

const today = () => {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
};

const shortDay = (day: string) => (day ? day.slice(5) : "-");
const weekday = (day: string) => {
  if (!day) return "";
  const names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"];
  return names[new Date(`${day}T00:00:00`).getDay()] || "";
};
const clockText = (g: any) => {
  const dt = g.dateTime || "";
  const m = dt.match(/^\d{4}-\d{2}-\d{2}[T ](\d{2}):(\d{2})/);
  return m ? `${m[1]}:${m[2]}` : "-";
};

const isHome = (g: any) => g.homeTeam === team.value?.key;
const opponentKey = (g: any) => (isHome(g) ? g.awayTeam : g.homeTeam);
const opponentTeam = (g: any) =>
  teams.value.find((t) => t.key === opponentKey(g)) || null;
const opponentLogo = (g: any) => teamLogo(opponentTeam(g));
const opponentName = (g: any) => {
  const t = opponentTeam(g);
  return t ? `${t.city} ${t.name}` : opponentKey(g);
};

const ourScore = (g: any) => (isHome(g) ? g.homeTeamScore : g.awayTeamScore);
const oppScore = (g: any) => (isHome(g) ? g.awayTeamScore : g.homeTeamScore);
const scoreText = (g: any) => `${ourScore(g) || 0} - ${oppScore(g) || 0}`;
const resultClass = (g: any) => {
  if (!g.isClosed) return "";
  return (ourScore(g) || 0) >= (oppScore(g) || 0) ? "win" : "lose";
};
const statusLabel = (g: any) => {
  if (g.isClosed || g.status === "Final") return "已结束";
  if (g.status === "InProgress") return "进行中";
  if (!g.status || g.status === "Scheduled") return "未开赛";
  return g.status;
};

const openGame = (gameId: number) => {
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
  const past = pastRes.code === 200 ? pastRes.data?.games || [] : [];
  // backward 服务端已反转为正序，展示时最新在前
  pastGames.value = [...past].reverse();
  futureGames.value = futureRes.code === 200 ? futureRes.data?.games || [] : [];
};


const seasonOf = (res: any) => (res?.code === 200 ? res.data?.season : 0);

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
    team.value = detailRes.data.team;
    teams.value = teamList || [];
    const standings = standingsRes.code === 200 ? standingsRes.data?.standings || [] : [];
    standing.value =
      standings.find((s: any) => Number(s.teamId) === Number(teamId)) || null;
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
    teamStats.value = statsRes.code === 200 ? statsRes.data : null;
    activeLeaderTab.value = (teamStats.value?.leaders || [])[0]?.statType || "";
    roster.value =
      rosterRes.code === 200
        ? [...(rosterRes.data?.players || [])].sort(
            (a: any, b: any) => (Number(a.jersey) || 99) - (Number(b.jersey) || 99),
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

<style scoped>
.team-detail-page {
  max-width: 1100px;
  margin: 0 auto;
}

.detail-nav {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 16px;
  border-radius: 20px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(30, 41, 59, 0.75);
  color: #cbd5e1;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.back-btn:hover {
  color: #fb923c;
  border-color: rgba(249, 115, 22, 0.45);
}

.nav-title {
  font-size: 17px;
  font-weight: 700;
  color: #f1f5f9;
}

/* 球队头图 */
.team-hero {
  position: relative;
  overflow: hidden;
  border-radius: 20px;
  padding: 26px 28px;
  margin-bottom: 16px;
  background:
    radial-gradient(circle at 88% 10%, color-mix(in srgb, var(--team-primary) 55%, transparent), transparent 55%),
    linear-gradient(120deg, #0b1220, #16233a 60%, #0f172a);
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.hero-noise {
  position: absolute;
  inset: 0;
  background-image: repeating-linear-gradient(
    -45deg,
    rgba(255, 255, 255, 0.03) 0 2px,
    transparent 2px 14px
  );
  pointer-events: none;
}

.hero-content {
  position: relative;
  display: flex;
  align-items: center;
  gap: 22px;
}

.hero-logo {
  width: 96px;
  height: 96px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.06);
  border-radius: 18px;
  border: 1px solid rgba(255, 255, 255, 0.12);
}

.hero-logo img {
  width: 76px;
  height: 76px;
  object-fit: contain;
}

.hero-logo-fallback {
  font-size: 20px;
  font-weight: 900;
  color: #cbd5e1;
}

.hero-info {
  min-width: 0;
  flex: 1;
}

.hero-kicker {
  font-size: 12px;
  letter-spacing: 1px;
  color: #94a3b8;
  margin-bottom: 4px;
}

.hero-name {
  margin: 0 0 10px;
  font-size: 26px;
  font-weight: 500;
  color: #e2e8f0;
}

.hero-name b {
  font-weight: 900;
  color: #fff;
}

.hero-meta {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.hero-chip {
  font-size: 11.5px;
  color: #cbd5e1;
  border: 1px solid rgba(148, 163, 184, 0.35);
  border-radius: 999px;
  padding: 2px 10px;
}

.hero-chip.accent {
  color: #fb923c;
  border-color: rgba(249, 115, 22, 0.5);
  background: rgba(249, 115, 22, 0.1);
}

.hero-actions {
  flex-shrink: 0;
}

.hero-record {
  flex-shrink: 0;
  width: 240px;
  padding: 2px 0;
}

.hero-record-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.hero-record-top b {
  font-size: 26px;
  font-weight: 900;
  line-height: 1.05;
  font-variant-numeric: tabular-nums;
}

.hero-record-top b small {
  margin-left: 2px;
  font-size: 12px;
  font-weight: 600;
}

.hero-record-top .record-wins {
  color: #93c5fd;
}

.hero-record-top .record-losses {
  color: #fca5a5;
}

.hero-record-bar {
  display: flex;
  height: 8px;
  margin: 8px 0 6px;
  border-radius: 999px;
  overflow: hidden;
  background: rgba(148, 163, 184, 0.25);
}

.hero-record-bar i {
  display: block;
  height: 100%;
  transition: width 0.5s ease;
}

.hero-record-bar .record-win {
  background: linear-gradient(90deg, #60a5fa, #3b82f6);
}

.hero-record-bar .record-loss {
  background: linear-gradient(90deg, #f87171, #ef4444);
  opacity: 0.9;
}

.hero-record-season {
  font-size: 11.5px;
  font-style: normal;
  color: rgba(203, 213, 225, 0.72);
}

.join-btn {
  padding: 9px 22px;
  border-radius: 999px;
  border: 1px solid rgba(249, 115, 22, 0.55);
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.2s;
}

.join-btn.joined {
  background: rgba(255, 255, 255, 0.06);
  border-color: rgba(255, 255, 255, 0.2);
  color: #cbd5e1;
}

.join-btn:hover:not(:disabled) {
  box-shadow: 0 0 18px rgba(249, 115, 22, 0.45);
}

.join-btn:disabled {
  opacity: 0.65;
  cursor: default;
}

/* Tab */
.tab-bar {
  display: flex;
  gap: 6px;
  padding: 6px;
  margin-bottom: 16px;
  border-radius: 12px;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.07);
  width: fit-content;
}

.tab-btn {
  padding: 8px 26px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #94a3b8;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.tab-btn:hover {
  color: #e2e8f0;
}

.tab-btn.active {
  color: #fff;
  background: linear-gradient(135deg, #f97316, #ea580c);
}

.tab-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel-block {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 16px;
  padding: 16px 18px;
}

.block-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 15px;
  font-weight: 800;
  color: #f1f5f9;
  margin-bottom: 12px;
}

.block-title i {
  width: 4px;
  height: 15px;
  border-radius: 2px;
  background: linear-gradient(180deg, #fb923c, #ea580c);
}

.block-sub {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: #64748b;
}

/* 赛程 */
.game-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.game-row {
  display: grid;
  grid-template-columns: 74px minmax(0, 1fr) 110px 76px;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.06);
  cursor: pointer;
  transition: border-color 0.2s, transform 0.2s;
}

.game-row:hover {
  border-color: rgba(249, 115, 22, 0.45);
  transform: translateX(2px);
}

.game-date {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.game-date b {
  font-size: 14px;
  color: #e2e8f0;
  font-variant-numeric: tabular-nums;
}

.game-date span {
  font-size: 11px;
  color: #64748b;
}

.game-opponent {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.opp-logo {
  width: 26px;
  height: 26px;
  object-fit: contain;
  flex-shrink: 0;
}

.opp-fallback {
  font-size: 11px;
  font-weight: 700;
  color: #94a3b8;
  width: 26px;
  text-align: center;
}

.opp-name {
  font-size: 13.5px;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.venue-tag {
  font-size: 10.5px;
  color: #93c5fd;
  border: 1px solid rgba(59, 130, 246, 0.4);
  border-radius: 6px;
  padding: 0 5px;
  flex-shrink: 0;
}

.game-score {
  font-size: 15px;
  font-weight: 800;
  color: #cbd5e1;
  font-variant-numeric: tabular-nums;
  text-align: right;
}

.game-score.win {
  color: #fb923c;
}

.game-score.lose {
  color: #64748b;
}

.game-time {
  text-align: right;
  font-size: 13px;
  color: #94a3b8;
  font-variant-numeric: tabular-nums;
}

.game-status {
  text-align: right;
  font-size: 11.5px;
  color: #64748b;
}

/* 阵容 */
.roster-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 12px;
}

.player-card {
  border-radius: 12px;
  cursor: pointer;
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.06);
  padding: 14px 12px;
  text-align: center;
  transition: border-color 0.2s, transform 0.2s;
}

.player-card:hover {
  border-color: rgba(249, 115, 22, 0.4);
  transform: translateY(-2px);
}

.player-photo {
  position: relative;
  width: 74px;
  height: 74px;
  margin: 0 auto 10px;
  border-radius: 50%;
  overflow: visible;
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.1);
}

.player-photo img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.player-initial {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  font-weight: 900;
  color: #94a3b8;
  border-radius: 50%;
}

.jersey-badge {
  position: absolute;
  right: -4px;
  bottom: -4px;
  min-width: 24px;
  height: 20px;
  padding: 0 5px;
  border-radius: 10px;
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-size: 11px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid #0f172a;
}

.player-name {
  font-size: 13.5px;
  font-weight: 700;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.player-meta {
  margin-top: 4px;
  display: flex;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: #94a3b8;
}

.player-exp {
  margin-top: 3px;
  font-size: 11px;
  color: #64748b;
}

/* 数据 */
.stat-cards {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.stat-card {
  border-radius: 14px;
  padding: 16px 18px;
  background:
    radial-gradient(circle at 90% 0%, rgba(249, 115, 22, 0.18), transparent 60%),
    rgba(30, 41, 59, 0.8);
  border: 1px solid rgba(255, 255, 255, 0.07);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.stat-card span {
  font-size: 12px;
  color: #94a3b8;
}

.stat-card b {
  font-size: 26px;
  font-weight: 900;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
  line-height: 1.1;
}

.stat-card em {
  font-size: 11.5px;
  font-style: normal;
  color: #64748b;
}

/* 数据表 */
.mode-toggle {
  margin-left: auto;
  display: flex;
  gap: 4px;
  padding: 3px;
  border-radius: 8px;
  background: rgba(15, 23, 42, 0.6);
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.mode-btn {
  padding: 4px 14px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #94a3b8;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}

.mode-btn.active {
  background: linear-gradient(135deg, #f97316, #ea580c);
  color: #fff;
  font-weight: 700;
}

/* 球队数据柱状图 */
.stats-chart {
  display: flex;
  flex-direction: column;
  gap: 11px;
}

.chart-row {
  display: grid;
  grid-template-columns: 120px minmax(0, 1fr) 130px;
  align-items: center;
  gap: 14px;
}

.chart-label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: #cbd5e1;
}

.chart-rank {
  min-width: 34px;
  height: 20px;
  padding: 0 5px;
  border-radius: 6px;
  background: rgba(148, 163, 184, 0.14);
  color: #cbd5e1;
  font-size: 11px;
  font-weight: 800;
  font-style: normal;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.chart-rank.elite {
  background: rgba(249, 115, 22, 0.16);
  color: #fb923c;
}

.chart-track {
  position: relative;
  height: 16px;
  border-radius: 999px;
  background: rgba(148, 163, 184, 0.14);
}

.chart-bar {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #ea580c, #fb923c);
  box-shadow: 0 0 10px rgba(249, 115, 22, 0.35);
  transition: width 0.5s ease;
}

.chart-marker {
  position: absolute;
  top: -4px;
  bottom: -4px;
  width: 2px;
  border-radius: 1px;
  background: rgba(226, 232, 240, 0.75);
}

.chart-value {
  display: flex;
  flex-direction: column;
  gap: 1px;
  text-align: right;
}

.chart-value b {
  font-size: 14px;
  font-weight: 800;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
}

.chart-value span {
  font-size: 11px;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}

.leader-tabs {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.leader-tab-btn {
  padding: 6px 18px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: transparent;
  color: #94a3b8;
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.2s;
}

.leader-tab-btn:hover {
  color: #f1f5f9;
  border-color: rgba(255, 255, 255, 0.3);
}

.leader-tab-btn.active {
  background: linear-gradient(135deg, #f97316, #ea580c);
  border-color: transparent;
  color: #fff;
  font-weight: 700;
  box-shadow: 0 0 14px rgba(249, 115, 22, 0.35);
}

.leader-panel {
  display: grid;
  grid-template-columns: minmax(240px, 1fr) minmax(0, 1.35fr);
  gap: 14px;
  align-items: stretch;
}

.leader-champion {
  position: relative;
  cursor: pointer;
  overflow: hidden;
  border-radius: 14px;
  padding: 18px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 10px;
  background:
    radial-gradient(circle at 50% 0%, rgba(249, 115, 22, 0.4), transparent 62%),
    linear-gradient(160deg, rgba(249, 115, 22, 0.16), rgba(15, 23, 42, 0.92));
  border: 1px solid rgba(249, 115, 22, 0.45);
  box-shadow: 0 0 26px rgba(249, 115, 22, 0.16);
}

.champion-crown {
  font-size: 10.5px;
  font-weight: 800;
  letter-spacing: 1px;
  color: #fed7aa;
  background: rgba(249, 115, 22, 0.25);
  border: 1px solid rgba(249, 115, 22, 0.55);
  border-radius: 999px;
  padding: 2px 10px;
}

.champion-avatar {
  position: relative;
  width: 96px;
  height: 96px;
  border-radius: 50%;
  overflow: hidden;
  border: 2px solid rgba(251, 146, 60, 0.85);
  box-shadow: 0 0 0 6px rgba(249, 115, 22, 0.12);
  background: #0f172a;
}

.champion-avatar img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.champion-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.champion-name {
  font-size: 18px;
  font-weight: 900;
  color: #fff;
}

.champion-meta {
  font-size: 12px;
  color: #94a3b8;
}

.champion-value {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.champion-value b {
  font-size: 30px;
  font-weight: 900;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.champion-value span {
  font-size: 11.5px;
  color: #fed7aa;
}

.leader-list {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
  border-radius: 14px;
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.06);
  padding: 10px 14px;
}

.leader-row {
  display: flex;
  cursor: pointer;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
}

.leader-rank {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: rgba(148, 163, 184, 0.14);
  color: #cbd5e1;
  font-size: 11px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.leader-avatar {
  position: relative;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(255, 255, 255, 0.1);
}

.leader-initial {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 800;
  color: #94a3b8;
}

.leader-avatar img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.leader-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.leader-name {
  font-size: 12.5px;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.leader-meta {
  font-size: 10.5px;
  color: #64748b;
}

.leader-value {
  font-size: 13px;
  font-weight: 800;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
}

.leader-empty {
  font-size: 12px;
  color: #64748b;
  padding: 6px 0;
}

@media (max-width: 900px) {
  .team-hero {
    padding: 18px 16px;
  }
  .hero-content {
    flex-wrap: wrap;
  }
  .hero-logo {
    width: 72px;
    height: 72px;
  }
  .hero-logo img {
    width: 56px;
    height: 56px;
  }
  .hero-name {
    font-size: 20px;
  }
  .hero-actions {
    width: 100%;
  }
  .hero-record {
    width: 100%;
  }
  .stat-cards {
    grid-template-columns: repeat(2, 1fr);
  }
  .leader-panel {
    grid-template-columns: 1fr;
  }
  .chart-row {
    grid-template-columns: 92px minmax(0, 1fr) 104px;
    gap: 8px;
  }
  .game-row {
    grid-template-columns: 62px minmax(0, 1fr) 80px;
  }
  .game-status {
    display: none;
  }
}
</style>
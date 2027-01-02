<template>
  <div class="game-detail">
    <!-- 返回导航 -->
    <div class="detail-nav">
      <button class="back-btn" @click="goBack">
        <el-icon :size="14"><ArrowLeft /></el-icon>
        <span>返回</span>
      </button>
      <span class="nav-title">比赛详情</span>
    </div>

    <div v-loading="loading" class="detail-body">
      <template v-if="game">
        <!-- 比分板：对阵 / 总分 / 状态 -->
        <section class="scoreboard">
          <div class="sb-meta">
            <span class="sb-day">{{ game.day }}</span>
            <span v-if="game.dateTime" class="sb-time">{{ formatClock(game.dateTime) }}</span>
            <el-tag :type="statusInfo.type" size="small" effect="dark">{{ statusInfo.text }}</el-tag>
            <span v-if="game.channel" class="sb-channel">{{ game.channel }}</span>
          </div>
          <div class="sb-main">
            <div class="sb-team">
              <img
                v-if="teamLogo(game.awayTeam)"
                :src="teamLogo(game.awayTeam)"
                :alt="`${game.awayTeam || '客队'} 队标`"
                class="sb-logo"
                @error="onImgError"
              />
              <div class="sb-tname clickable" @click="openTeamByKey(game.awayTeam)">{{ game.awayTeam }}</div>
              <div v-if="showScore" class="sb-score" :class="{ win: awayWin }">{{ awayTotal }}</div>
            </div>
            <div class="sb-center">
              <span class="sb-sep">{{ showScore ? "-" : "VS" }}</span>
            </div>
            <div class="sb-team">
              <img
                v-if="teamLogo(game.homeTeam)"
                :src="teamLogo(game.homeTeam)"
                :alt="`${game.homeTeam || '主队'} 队标`"
                class="sb-logo"
                @error="onImgError"
              />
              <div class="sb-tname clickable" @click="openTeamByKey(game.homeTeam)">{{ game.homeTeam }}</div>
              <div v-if="showScore" class="sb-score" :class="{ win: homeWin }">{{ homeTotal }}</div>
            </div>
          </div>
        </section>

        <!-- 每节比分 -->
        <section v-if="periods.length" class="card">
          <h3 class="card-title">每节比分</h3>
          <div class="tbl-scroll">
            <table class="stat-table period-table">
              <thead>
                <tr>
                  <th class="col-team">球队</th>
                  <th v-for="p in periods" :key="p.period">{{ periodLabel(p.period) }}</th>
                  <th class="col-total">总分</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td class="col-team clickable" @click="openTeamByKey(game.awayTeam)">{{ game.awayTeam }}</td>
                  <td v-for="p in periods" :key="p.period">{{ p.awayScore ?? 0 }}</td>
                  <td class="col-total">{{ awayTotal }}</td>
                </tr>
                <tr>
                  <td class="col-team clickable" @click="openTeamByKey(game.homeTeam)">{{ game.homeTeam }}</td>
                  <td v-for="p in periods" :key="p.period">{{ p.homeScore ?? 0 }}</td>
                  <td class="col-total">{{ homeTotal }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <!-- 球员数据：客队、主队两张表 -->
        <section v-for="box in boxes" :key="box.team" class="card">
          <h3 class="card-title">
            <span class="clickable" @click="openTeamByKey(box.team)">{{ box.team }}</span> 球员数据
            <span class="card-sub">{{ box.players.length }} 人</span>
          </h3>
          <div class="tbl-scroll">
            <table class="stat-table player-table">
              <thead>
                <tr>
                  <th class="col-player">球员</th>
                  <th v-for="(c, i) in box.columns" :key="i">{{ c }}</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="p in box.players"
                  :key="p.name"
                  class="player-row"
                  :class="{ dnp: !p.played }"
                  @click="openPlayer(box, p)"
                >
                  <td class="col-player">
                    <span v-if="p.starter" class="starter-dot" title="首发"></span>
                    <span class="player-name">{{ p.name }}</span>
                  </td>
                  <td v-for="(c, i) in box.columns" :key="i">{{ statCell(p, i) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <el-empty
          v-if="!loading && !periods.length && !hasBox"
          description="暂无详细数据：比赛尚未开始或数据源暂未提供"
          :image-size="80"
        />
      </template>

      <el-empty v-else-if="!loading" :description="errorMsg || '比赛不存在'" :image-size="80" />
    </div>

    <!-- 球员本场详情 + 投篮分布 -->
    <el-dialog
      v-model="playerVisible"
      :title="selected?.name || '球员详情'"
      width="780px"
      append-to-body
      destroy-on-close
      class="player-dialog"
    >
      <template v-if="selected">
        <div class="player-head">
          <div class="ph-main">
            <span class="ph-name">{{ selected.name }}</span>
            <span class="ph-team">{{ selected.team }}</span>
            <span v-if="selected.starter" class="ph-starter">首发</span>
          </div>
          <div class="ph-summary">
            <span>本场投篮 <b>{{ shotStats.made }}/{{ shotStats.attempts }}</b></span>
            <span>命中率 <b>{{ shotStats.pct }}%</b></span>
            <span>三分 <b>{{ shotStats.threeMade }}/{{ shotStats.threeAttempts }}</b></span>
          </div>
        </div>

        <div class="ph-stats">
          <div class="tbl-scroll">
            <table class="stat-table">
              <thead>
                <tr>
                  <th v-for="(c, i) in selected.columns" :key="i">{{ c }}</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td v-for="(c, i) in selected.columns" :key="i">{{ statCell(selected, i) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <div class="shot-wrap">
          <div class="shot-toolbar">
            <span class="shot-title">投篮分布</span>
            <el-radio-group v-model="shotFilter" size="small">
              <el-radio-button value="all">全部</el-radio-button>
              <el-radio-button value="made">命中</el-radio-button>
              <el-radio-button value="miss">未中</el-radio-button>
            </el-radio-group>
            <span class="shot-legend">
              <i class="legend-dot made"></i>命中
              <i class="legend-dot miss"></i>未中
            </span>
          </div>
          <svg class="shot-court" viewBox="0 0 500 470" role="img" aria-label="投篮分布图">
            <rect x="0" y="0" width="500" height="470" class="court-bg" />
            <g class="court-lines">
              <rect x="0" y="0" width="500" height="470" />
              <rect x="170" y="280" width="160" height="190" />
              <circle cx="250" cy="280" r="60" class="dashed" />
              <line x1="220" y1="430" x2="280" y2="430" />
              <circle cx="250" cy="417.5" r="7.5" />
              <path d="M 210 417.5 A 40 40 0 0 1 290 417.5" />
              <line x1="30" y1="470" x2="30" y2="328" />
              <line x1="470" y1="470" x2="470" y2="328" />
              <path d="M 30 328 A 237.5 237.5 0 0 1 470 328" />
              <line x1="0" y1="470" x2="500" y2="470" />
            </g>
            <g
              v-for="(s, i) in visibleShots"
              :key="i"
              :transform="`translate(${courtX(s.x)},${courtY(s.y)})`"
            >
              <circle r="7" :class="s.made ? 'shot-made' : 'shot-miss'" />
              <path v-if="!s.made" d="M-3.5,-3.5 L3.5,3.5 M3.5,-3.5 L-3.5,3.5" class="shot-cross" />
              <title>{{ shotTitle(s) }}</title>
            </g>
          </svg>
          <el-empty v-if="!visibleShots.length" description="暂无投篮数据" :image-size="60" />
        </div>
      </template>
      <el-empty v-else description="暂无投篮数据" :image-size="60" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { useRoute, useRouter } from "vue-router";
import { ArrowLeft } from "@element-plus/icons-vue";
import { getGameDetail } from "@/api/portal";
import type { PeriodScore, ScheduleGame } from "@/types/portal/portalSports";
import type { GameBox, GameBoxPlayer, SelectedPlayer, Shot } from "@/types/portal/portalEntities";
import { useScoreStream } from "@/composables/portal/useScoreStream";
import { useTeams } from "@/composables/portal/useTeams";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";

const route = useRoute();
const router = useRouter();
const gameId = Number(route.params.gameId);

const loading = ref(false);
const errorMsg = ref("");
const game = ref<ScheduleGame | null>(null);
const periods = ref<PeriodScore[]>([]);
const emptyBox = (): GameBox => ({ team: "", columns: [], players: [] });
const awayBox = ref<GameBox>(emptyBox());
const homeBox = ref<GameBox>(emptyBox());

const boxes = computed<GameBox[]>(() => {
  const list: GameBox[] = [];
  if (awayBox.value.players?.length) {
    list.push(awayBox.value);
  }
  if (homeBox.value.players?.length) {
    list.push(homeBox.value);
  }
  return list;
});
const hasBox = computed(() => boxes.value.length > 0);

const showScore = computed(() => {
  if (!game.value) return false;
  if (periods.value.length || game.value.isClosed) return true;
  return (Number(game.value.awayTeamScore) || 0) + (Number(game.value.homeTeamScore) || 0) > 0;
});

const periodSum = (key: "awayScore" | "homeScore") =>
  periods.value.reduce((acc, p) => acc + (Number(p[key]) || 0), 0);

/** 总分优先取库内实时比分（监控每分钟修正），无实时比分时用每节合计兜底 */
const awayTotal = computed(() => {
  const score = Number(game.value?.awayTeamScore) || 0;
  return score > 0 ? score : periodSum("awayScore");
});
const homeTotal = computed(() => {
  const score = Number(game.value?.homeTeamScore) || 0;
  return score > 0 ? score : periodSum("homeScore");
});

const awayWin = computed(() => showScore.value && awayTotal.value > homeTotal.value);
const homeWin = computed(() => showScore.value && homeTotal.value > awayTotal.value);

const statusInfo = computed<{ text: string; type: "primary" | "warning" | "info" | "success" }>(() => {
  const g = game.value || {};
  if (g.isClosed || g.status === "Final") return { text: "已结束", type: "info" };
  if (g.status === "InProgress") return { text: "进行中", type: "warning" };
  if (!g.status || g.status === "Scheduled") return { text: "未开赛", type: "primary" };
  return { text: g.status || "未开赛", type: "primary" };
});

const periodLabel = (p?: number) => {
  const period = p || 0;
  return period <= 4 ? `Q${period}` : period === 5 ? "OT" : `OT${period - 4}`;
};

const statCell = (p: GameBoxPlayer, index: number | string) => {
  if (!p.played) return "-";
  return p.stats?.[Number(index)] ?? "-";
};

/* 球员弹窗与投篮分布 */
const playerVisible = ref(false);
const selected = ref<SelectedPlayer | null>(null);
const shotFilter = ref<"all" | "made" | "miss">("all");

const openPlayer = (box: GameBox, p: GameBoxPlayer) => {
  selected.value = { ...p, team: box.team, columns: box.columns || [] };
  shotFilter.value = "all";
  playerVisible.value = true;
};

const visibleShots = computed<Shot[]>(() => {
  const shots: Shot[] = selected.value?.shots || [];
  if (shotFilter.value === "made") return shots.filter((s) => s.made);
  if (shotFilter.value === "miss") return shots.filter((s) => !s.made);
  return shots;
});

const shotStats = computed(() => {
  const shots: Shot[] = selected.value?.shots || [];
  const attempts = shots.length;
  const made = shots.filter((s) => s.made).length;
  const threes = shots.filter((s) => Number(s.value) === 3);
  const threeMade = threes.filter((s) => s.made).length;
  return {
    attempts,
    made,
    pct: attempts ? Math.round((made / attempts) * 100) : 0,
    threeAttempts: threes.length,
    threeMade,
  };
});

/* ESPN 投篮坐标（英尺）：x 0~50 为场地宽度、y 为距底线深度，图上 y 轴翻转并裁到半场 */
const courtX = (x?: number) => Math.min(50, Math.max(0, Number(x) || 0)) * 10;
const courtY = (y?: number) => 470 - Math.min(47, Math.max(0, Number(y) || 0)) * 10;

const shotTitle = (s: Shot) =>
  `${s.made ? "命中" : "未中"} · ${s.type || "投篮"}${s.clock ? " · " + s.clock : ""}${s.text ? "\n" + s.text : ""}`;

const formatClock = (dt?: string) => {
  if (!dt) return "-";
  const m = dt.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
  return m ? `${m[4]}:${m[5]}` : dt;
};

const load = async (showLoading = true) => {
  if (showLoading) {
    loading.value = true;
  }
  errorMsg.value = "";
  try {
    const res = await getGameDetail({ gameId });
    if (res.code === 200) {
      const detail = res.data?.detail || {};
      game.value = (detail.game || null) as ScheduleGame | null;
      periods.value = (detail.periods || []) as PeriodScore[];
      awayBox.value = (detail.awayBox || emptyBox()) as GameBox;
      homeBox.value = (detail.homeBox || emptyBox()) as GameBox;
    } else {
      errorMsg.value = res.message || "加载失败";
    }
  } catch (error) {
    console.error("加载比赛详情失败:", error);
    errorMsg.value = "加载失败，请稍后重试";
  } finally {
    if (showLoading) {
      loading.value = false;
    }
  }
};

/* 球队 logo（库内 key → NBA 官方 CDN） */
const teamLogoMap = ref<Record<string, string>>({});
const teamIdMap = ref<Record<string, number>>({});
const { loadTeams } = useTeams();
const { openTeam } = usePortalDetail();
const openTeamByKey = (key?: string) => {
  if (!key) return;
  const teamId = teamIdMap.value[key];
  if (teamId !== undefined) openTeam(teamId);
};
const teamLogo = (key?: string) => (key ? teamLogoMap.value[key] : "") || "";

const fetchTeams = async () => {
  try {
    const list = await loadTeams();
    const map: Record<string, string> = {};
    const ids: Record<string, number> = {};
    for (const t of list) {
      if (t.key && t.nbaDotComTeamId) {
        map[t.key] = nbaTeamLogoUrl(t);
      }
      if (t.key && t.teamId) {
        ids[t.key] = t.teamId;
      }
    }
    teamLogoMap.value = map;
    teamIdMap.value = ids;
  } catch (error) {
    console.error("加载球队信息失败:", error);
  }
};

/* 详情实时推送：后台只发 gameId 失效通知，匹配后按需重拉库内详情 */
let detailReloading = false;
const reloadDetail = async () => {
  if (detailReloading) return;
  detailReloading = true;
  try {
    await load(false);
  } finally {
    detailReloading = false;
  }
};

useScoreStream({
  onScoreUpdate: (data) => {
    if (!game.value || data.gameId !== gameId) {
      return;
    }
    const wasClosed = !!game.value.isClosed;
    game.value.awayTeamScore = data.awayTeamScore;
    game.value.homeTeamScore = data.homeTeamScore;
    game.value.isClosed = data.isClosed;
    if (!wasClosed && data.isClosed) {
      load();
    }
  },
  onGameDetailUpdate: (data) => {
    if (Number(data.gameId) === gameId) {
      reloadDetail();
    }
  },
});

const goBack = () => {
  if (window.history.state?.back) {
    router.back();
  } else {
    router.push("/portal/schedule");
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(() => {
  load();
  fetchTeams();
});
</script>

<style scoped src="./PortalGameDetail.css"></style>

<style>
/* 弹窗被 teleport 到 body，主题样式需全局生效 */
.player-dialog {
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 14px;
}

.player-dialog .el-dialog__title {
  color: var(--portal-text);
  font-weight: 700;
}

.player-dialog .el-dialog__headerbtn .el-dialog__close {
  color: var(--portal-text-secondary);
}

.player-dialog .el-dialog__body {
  padding-top: 6px;
}
</style>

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
                class="sb-logo"
                @error="onImgError"
              />
              <div class="sb-tname">{{ game.awayTeam }}</div>
              <div v-if="showScore" class="sb-score" :class="{ win: awayWin }">{{ awayTotal }}</div>
            </div>
            <div class="sb-center">
              <span class="sb-sep">{{ showScore ? "-" : "VS" }}</span>
            </div>
            <div class="sb-team">
              <img
                v-if="teamLogo(game.homeTeam)"
                :src="teamLogo(game.homeTeam)"
                class="sb-logo"
                @error="onImgError"
              />
              <div class="sb-tname">{{ game.homeTeam }}</div>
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
                  <td class="col-team">{{ game.awayTeam }}</td>
                  <td v-for="p in periods" :key="p.period">{{ p.awayScore ?? 0 }}</td>
                  <td class="col-total">{{ awayTotal }}</td>
                </tr>
                <tr>
                  <td class="col-team">{{ game.homeTeam }}</td>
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
            {{ box.team }} 球员数据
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
import { useRoute, useRouter } from "vue-router";
import { ArrowLeft } from "@element-plus/icons-vue";
import { getGameDetail, getTeamPage, openScoreStream } from "@/api/portal";

const route = useRoute();
const router = useRouter();
const gameId = Number(route.params.gameId);

const loading = ref(false);
const errorMsg = ref("");
const game = ref<any>(null);
const periods = ref<any[]>([]);
const awayBox = ref<any>({});
const homeBox = ref<any>({});

const boxes = computed(() => {
  const list: any[] = [];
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
  return { text: g.status, type: "primary" };
});

const periodLabel = (p: number) => (p <= 4 ? `Q${p}` : p === 5 ? "OT" : `OT${p - 4}`);

const statCell = (p: any, index: number | string) => {
  if (!p.played) return "-";
  return p.stats?.[Number(index)] ?? "-";
};

/* 球员弹窗与投篮分布 */
const playerVisible = ref(false);
const selected = ref<any>(null);
const shotFilter = ref<"all" | "made" | "miss">("all");

const openPlayer = (box: any, p: any) => {
  selected.value = { ...p, team: box.team, columns: box.columns || [] };
  shotFilter.value = "all";
  playerVisible.value = true;
};

const visibleShots = computed(() => {
  const shots: any[] = selected.value?.shots || [];
  if (shotFilter.value === "made") return shots.filter((s: any) => s.made);
  if (shotFilter.value === "miss") return shots.filter((s: any) => !s.made);
  return shots;
});

const shotStats = computed(() => {
  const shots: any[] = selected.value?.shots || [];
  const attempts = shots.length;
  const made = shots.filter((s: any) => s.made).length;
  const threes = shots.filter((s: any) => Number(s.value) === 3);
  const threeMade = threes.filter((s: any) => s.made).length;
  return {
    attempts,
    made,
    pct: attempts ? Math.round((made / attempts) * 100) : 0,
    threeAttempts: threes.length,
    threeMade,
  };
});

/* ESPN 投篮坐标（英尺）：x 0~50 为场地宽度、y 为距底线深度，图上 y 轴翻转并裁到半场 */
const courtX = (x: number) => Math.min(50, Math.max(0, Number(x) || 0)) * 10;
const courtY = (y: number) => 470 - Math.min(47, Math.max(0, Number(y) || 0)) * 10;

const shotTitle = (s: any) =>
  `${s.made ? "命中" : "未中"} · ${s.type || "投篮"}${s.clock ? " · " + s.clock : ""}${s.text ? "\n" + s.text : ""}`;

const formatClock = (dt: string) => {
  if (!dt) return "-";
  const m = dt.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
  return m ? `${m[4]}:${m[5]}` : dt;
};

const load = async () => {
  loading.value = true;
  errorMsg.value = "";
  try {
    const res = await getGameDetail({ gameId });
    if (res.code === 200) {
      const detail = res.data?.detail || {};
      game.value = detail.game || null;
      periods.value = detail.periods || [];
      awayBox.value = detail.awayBox || {};
      homeBox.value = detail.homeBox || {};
    } else {
      errorMsg.value = res.message || "加载失败";
    }
  } catch (error) {
    console.error("加载比赛详情失败:", error);
    errorMsg.value = "加载失败，请稍后重试";
  } finally {
    loading.value = false;
  }
};

/* 球队 logo（库内 key → NBA 官方 CDN） */
const teamLogoMap = ref<Record<string, string>>({});
const teamLogo = (key: string) => teamLogoMap.value[key] || "";

const fetchTeams = async () => {
  try {
    const res = await getTeamPage({ currentPage: 1, pageSize: 50 });
    if (res.code === 200) {
      const map: Record<string, string> = {};
      for (const t of res.data?.teams || []) {
        if (t.key && t.nbaDotComTeamId) {
          map[t.key] = `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg`;
        }
      }
      teamLogoMap.value = map;
    }
  } catch (error) {
    console.error("加载球队信息失败:", error);
  }
};

/* 比分实时推送：更新比分板；完场后重拉详情补齐每节比分与球员数据 */
let scoreSource: EventSource | null = null;
let scoreRetryTimer: number | null = null;

const handleScoreUpdate = (e: MessageEvent) => {
  let data: any;
  try {
    data = JSON.parse(e.data);
  } catch (error) {
    console.error("解析比分推送失败:", error);
    return;
  }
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
};

/* 详情实时推送：后台定时同步每节比分与球员数据后直接下发，按 gameId 匹配后原地渲染 */
const handleDetailUpdate = (e: MessageEvent) => {
  let data: any;
  try {
    data = JSON.parse(e.data);
  } catch (error) {
    console.error("解析详情推送失败:", error);
    return;
  }
  if (data.gameId !== gameId || !data.detail) {
    return;
  }
  periods.value = data.detail.periods || [];
  awayBox.value = data.detail.awayBox || {};
  homeBox.value = data.detail.homeBox || {};
};

const connectScoreStream = () => {
  scoreSource = openScoreStream();
  scoreSource.addEventListener("scoreUpdate", handleScoreUpdate as EventListener);
  scoreSource.addEventListener("gameDetailUpdate", handleDetailUpdate as EventListener);
  scoreSource.onerror = () => {
    scoreSource?.close();
    scoreSource = null;
    if (scoreRetryTimer) {
      window.clearTimeout(scoreRetryTimer);
    }
    scoreRetryTimer = window.setTimeout(connectScoreStream, 10_000);
  };
};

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
  connectScoreStream();
});

onBeforeUnmount(() => {
  if (scoreRetryTimer) {
    window.clearTimeout(scoreRetryTimer);
    scoreRetryTimer = null;
  }
  scoreSource?.close();
  scoreSource = null;
});
</script>

<style scoped>
.game-detail {
  max-width: 980px;
  margin: 0 auto;
}

/* 导航 */
.detail-nav {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 18px;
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

.detail-body {
  min-height: 320px;
}

/* 比分板 */
.scoreboard {
  border-radius: 16px;
  padding: 22px 28px 26px;
  background:
    radial-gradient(circle at 85% 10%, rgba(249, 115, 22, 0.18), transparent 45%),
    radial-gradient(circle at 12% 95%, rgba(37, 99, 235, 0.16), transparent 45%),
    linear-gradient(135deg, #1e293b, #0f172a);
  border: 1px solid rgba(255, 255, 255, 0.08);
  margin-bottom: 18px;
}

.sb-meta {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.sb-day {
  font-size: 13.5px;
  font-weight: 700;
  color: #fb923c;
  font-variant-numeric: tabular-nums;
}

.sb-time,
.sb-channel {
  font-size: 12.5px;
  color: #94a3b8;
}

.sb-main {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 28px;
}

.sb-team {
  flex: 1;
  max-width: 260px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.sb-logo {
  width: 64px;
  height: 64px;
  object-fit: contain;
}

.sb-tname {
  font-size: 16px;
  font-weight: 800;
  color: #e2e8f0;
  letter-spacing: 1px;
}

.sb-score {
  font-size: 34px;
  font-weight: 900;
  color: #cbd5e1;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.sb-score.win {
  color: #fb923c;
}

.sb-center {
  display: flex;
  align-items: center;
  padding-top: 26px;
}

.sb-sep {
  font-size: 16px;
  font-weight: 700;
  color: #475569;
  letter-spacing: 2px;
}

/* 数据卡片 */
.card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 16px 18px;
  margin-bottom: 18px;
}

.card-title {
  margin: 0 0 14px;
  font-size: 16px;
  font-weight: 700;
  color: #f1f5f9;
  padding-left: 12px;
  position: relative;
}

.card-title::before {
  content: "";
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 15px;
  border-radius: 2px;
  background: linear-gradient(180deg, #fb923c, #ea580c);
}

.card-sub {
  margin-left: 8px;
  font-size: 12px;
  font-weight: 400;
  color: #64748b;
}

/* 数据表 */
.tbl-scroll {
  overflow-x: auto;
}

.stat-table {
  width: 100%;
  border-collapse: collapse;
  font-variant-numeric: tabular-nums;
}

.stat-table th {
  font-size: 11.5px;
  font-weight: 600;
  color: #94a3b8;
  text-align: center;
  padding: 6px 10px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
  white-space: nowrap;
}

.stat-table td {
  font-size: 13px;
  color: #cbd5e1;
  text-align: center;
  padding: 8px 10px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
  white-space: nowrap;
}

.stat-table tbody tr:last-child td {
  border-bottom: none;
}

.stat-table tbody tr:hover td {
  background: rgba(249, 115, 22, 0.06);
}

.col-team,
.col-player {
  text-align: left !important;
  font-weight: 700;
  color: #e2e8f0 !important;
}

.col-total {
  font-weight: 800;
  color: #fb923c !important;
}

/* 每节比分表 */
.period-table {
  min-width: 380px;
}

/* 球员数据表 */
.player-table {
  min-width: 640px;
}

.player-table tr.dnp td {
  opacity: 0.4;
}

.col-player .player-name {
  margin-left: 2px;
}

.starter-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #fb923c;
  margin-right: 6px;
  vertical-align: middle;
}

/* 球员行可点击查看详情 */
.player-row {
  cursor: pointer;
}

/* 球员弹窗 */
.player-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.ph-main {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ph-name {
  font-size: 18px;
  font-weight: 800;
  color: #f1f5f9;
}

.ph-team {
  font-size: 12px;
  color: #fb923c;
  border: 1px solid rgba(249, 115, 22, 0.45);
  border-radius: 10px;
  padding: 1px 8px;
}

.ph-starter {
  font-size: 11px;
  font-weight: 700;
  color: #0f172a;
  background: #fb923c;
  border-radius: 10px;
  padding: 1px 8px;
}

.ph-summary {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
  font-size: 13px;
  color: #94a3b8;
}

.ph-summary b {
  color: #e2e8f0;
}

.ph-stats {
  margin-bottom: 14px;
}

.shot-wrap {
  background: rgba(15, 23, 42, 0.6);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  padding: 12px;
}

.shot-toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}

.shot-title {
  font-size: 14px;
  font-weight: 700;
  color: #f1f5f9;
}

.shot-legend {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #94a3b8;
}

.legend-dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 50%;
}

.legend-dot.made {
  background: #fb923c;
}

.legend-dot.miss {
  border: 1.5px solid #64748b;
}

.shot-court {
  width: 100%;
  max-width: 520px;
  display: block;
  margin: 0 auto;
}

.court-bg {
  fill: #111c2e;
}

.court-lines rect,
.court-lines line,
.court-lines circle,
.court-lines path {
  fill: none;
  stroke: rgba(148, 163, 184, 0.45);
  stroke-width: 2;
  vector-effect: non-scaling-stroke;
}

.court-lines .dashed {
  stroke-dasharray: 5 5;
}

.shot-made {
  fill: #fb923c;
  fill-opacity: 0.9;
  stroke: #fed7aa;
  stroke-width: 1.5;
}

.shot-miss {
  fill: rgba(30, 41, 59, 0.6);
  stroke: #94a3b8;
  stroke-width: 1.5;
}

.shot-cross {
  stroke: #cbd5e1;
  stroke-width: 1.5;
  fill: none;
}

/* 响应式 */
@media (max-width: 900px) {
  .scoreboard {
    padding: 18px 16px 22px;
  }
  .sb-main {
    gap: 12px;
  }
  .sb-logo {
    width: 48px;
    height: 48px;
  }
  .sb-score {
    font-size: 26px;
  }
  .card {
    padding: 14px 12px;
  }
}
</style>

<style>
/* 弹窗被 teleport 到 body，主题样式需全局生效 */
.player-dialog {
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 14px;
}

.player-dialog .el-dialog__title {
  color: #f1f5f9;
  font-weight: 700;
}

.player-dialog .el-dialog__headerbtn .el-dialog__close {
  color: #94a3b8;
}

.player-dialog .el-dialog__body {
  padding-top: 6px;
}
</style>

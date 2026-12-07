<template>
  <el-dialog v-model="visible" width="1180px" align-center class="player-detail-dialog">
    <template #header>
      <div class="detail-title">
        <span class="name">{{ currentPlayer ? `${currentPlayer.firstName} ${currentPlayer.lastName}` : "球员详情" }}</span>
        <span class="badge" v-if="currentPlayer?.team">{{ currentPlayer.team }} #{{ currentPlayer.jersey }}</span>
      </div>
    </template>
    <div v-loading="detailLoading" class="detail-body">
      <div class="detail-layout" v-if="currentPlayer">
        <div class="detail-photo" v-if="currentPlayer.photoUrl">
          <img :src="currentPlayer.photoUrl" alt="player" @error="onImgError" />
        </div>
        <el-descriptions :column="2" border class="detail-desc">
          <el-descriptions-item label="位置">{{ currentPlayer.position || "-" }}</el-descriptions-item>
          <el-descriptions-item label="位置大类">{{ currentPlayer.positionCategory || "-" }}</el-descriptions-item>
          <el-descriptions-item label="身高(cm)">{{ currentPlayer.height || "-" }}</el-descriptions-item>
          <el-descriptions-item label="体重(磅)">{{ currentPlayer.weight || "-" }}</el-descriptions-item>
          <el-descriptions-item label="出生日期">{{ currentPlayer.birthDate || "-" }}</el-descriptions-item>
          <el-descriptions-item label="出生地">
            {{ [currentPlayer.birthCity, currentPlayer.birthState, currentPlayer.birthCountry].filter(Boolean).join(", ") || "-" }}
          </el-descriptions-item>
          <el-descriptions-item label="大学">{{ currentPlayer.college || "-" }}</el-descriptions-item>
          <el-descriptions-item label="球龄">{{ currentPlayer.experience ?? "-" }} 季</el-descriptions-item>
          <el-descriptions-item label="薪资">
            {{ currentPlayer.salary ? `$${Number(currentPlayer.salary).toLocaleString()}` : "-" }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">{{ currentPlayer.status || "-" }}</el-descriptions-item>
        </el-descriptions>
      </div>

      <div v-if="currentPlayer" class="season-block">
        <div class="season-head">
          <span class="season-title">赛季数据</span>
          <span v-if="currentSeasonStat?.team" class="season-team">{{ currentSeasonStat.team }}</span>
          <el-select
            v-if="seasonStats.length > 1"
            v-model="selectedSeason"
            size="small"
            class="season-select"
            placeholder="选择赛季"
          >
            <el-option
              v-for="s in seasonStats"
              :key="s.season"
              :label="seasonLabel(s.season)"
              :value="s.season"
            />
          </el-select>
        </div>
        <div v-if="leagueItems.length" class="league-block">
          <div class="league-head">
            <span class="league-title">联盟对比</span>
            <span class="league-sub">柱状图：每个指标按联盟最高值归一，橙色为本球员</span>
            <span class="league-legend">
              <i class="dot dot-self"></i>本球员
              <i class="dot dot-avg"></i>联盟平均
              <i class="dot dot-max"></i>联盟最高
            </span>
          </div>
          <div class="bar-chart">
            <div v-for="item in leagueItems" :key="item.key" class="bar-group">
              <div class="bar-plot">
                <div class="bar bar-self" :style="{ height: `${item.selfPct}%` }">
                  <span class="bar-value">{{ item.value }}</span>
                </div>
                <div class="bar bar-avg" :style="{ height: `${item.avgPct}%` }">
                  <span class="bar-value">{{ item.avg }}</span>
                </div>
                <div class="bar bar-max" :style="{ height: `${item.maxPct}%` }">
                  <span class="bar-value">{{ item.max }}</span>
                </div>
              </div>
              <div class="bar-label">{{ item.label }}</div>
            </div>
          </div>
          <div class="league-ranks">
            <span class="ranks-title">联盟排名</span>
            <span v-for="item in leagueItems" :key="item.key" class="rank-chip">
              {{ item.label }} <b>#{{ item.rank }}</b>
            </span>
            <span v-if="leagueTotal" class="ranks-total">共 {{ leagueTotal }} 人参与排名</span>
          </div>
        </div>

        <div v-loading="statsLoading" class="season-body">
          <div v-if="currentSeasonStat" class="season-grid">
            <div v-for="item in seasonItems" :key="item.label" class="season-item">
              <span class="stat-value">{{ item.value }}</span>
              <span class="stat-label">{{ item.label }}</span>
            </div>
          </div>
          <el-empty
            v-else-if="!statsLoading"
            description="暂无赛季数据"
            :image-size="60"
          />
        </div>

        <div class="history-block">
          <div class="history-head">
            <span class="season-title">历年数据</span>
            <el-radio-group v-model="historyType" size="small">
              <el-radio-button :value="1">季前赛</el-radio-button>
              <el-radio-button :value="2">常规赛</el-radio-button>
              <el-radio-button :value="3">季后赛</el-radio-button>
            </el-radio-group>
          </div>
          <el-table
            v-loading="statsLoading"
            :data="historyRows"
            size="small"
            stripe
            class="history-table"
            empty-text="暂无该分类数据"
          >
            <el-table-column label="赛季" min-width="84">
              <template #default="{ row }">{{ seasonLabel(row.season) }}</template>
            </el-table-column>
            <el-table-column prop="team" label="球队" min-width="62" />
            <el-table-column label="得分" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgPoints) }}</template>
            </el-table-column>
            <el-table-column label="分钟" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgMinutes) }}</template>
            </el-table-column>
            <el-table-column label="命中%" min-width="70" align="right">
              <template #default="{ row }">{{ pctText(row.fieldGoalPct) }}</template>
            </el-table-column>
            <el-table-column label="出手" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgFieldGoalsAttempted) }}</template>
            </el-table-column>
            <el-table-column label="三分%" min-width="70" align="right">
              <template #default="{ row }">{{ pctText(row.threePointPct) }}</template>
            </el-table-column>
            <el-table-column label="三分出手" min-width="80" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgThreePointersAttempted) }}</template>
            </el-table-column>
            <el-table-column label="罚球%" min-width="70" align="right">
              <template #default="{ row }">{{ pctText(row.freeThrowPct) }}</template>
            </el-table-column>
            <el-table-column label="罚球出手" min-width="80" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgFreeThrowsAttempted) }}</template>
            </el-table-column>
            <el-table-column label="篮板" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgRebounds) }}</template>
            </el-table-column>
            <el-table-column label="助攻" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgAssists) }}</template>
            </el-table-column>
            <el-table-column label="抢断" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgSteals) }}</template>
            </el-table-column>
            <el-table-column label="盖帽" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgBlocks) }}</template>
            </el-table-column>
            <el-table-column label="犯规" min-width="60" align="right">
              <template #default="{ row }">{{ oneDecimal(row.avgFouls) }}</template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import { getPlayerDetail, getPlayerSeasonStats } from "@/api/portal";

const props = defineProps<{
  modelValue: boolean;
  playerId: number | null;
}>();

const emit = defineEmits<{
  (e: "update:modelValue", value: boolean): void;
}>();

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit("update:modelValue", value),
});

const detailLoading = ref(false);
const currentPlayer = ref<any>(null);
const seasonStats = ref<any[]>([]);
const statsLoading = ref(false);
const selectedSeason = ref<number | null>(null);
const seasonHistory = ref<any[]>([]);
const historyType = ref(2);

const historyRows = computed(() =>
  seasonHistory.value.filter((row) => Number(row.seasonType) === historyType.value),
);

const currentSeasonStat = computed(
  () => seasonStats.value.find((s) => s.season === selectedSeason.value) || null,
);

const seasonLabel = (season: number) => `${season - 1}-${String(season).slice(2)}`;

const oneDecimal = (value: any) => Number(value || 0).toFixed(1);

const pctText = (value: any) => (Number(value || 0) > 0 ? `${oneDecimal(value)}%` : "-");

const leagueItems = computed(() => {
  const items = (currentSeasonStat.value?.leagueCompare || []) as any[];
  return items.map((it) => {
    const max = Number(it.leagueMax || 0);
    const scale = max > 0 ? max : 1;
    const pct = (v: number) => Math.min(100, Math.max(v > 0 ? 2 : 0, (v / scale) * 100));
    return {
      key: it.key,
      label: it.label,
      rank: Number(it.rank || 0),
      totalPlayers: Number(it.totalPlayers || 0),
      value: oneDecimal(it.playerValue),
      avg: oneDecimal(it.leagueAvg),
      max: oneDecimal(it.leagueMax),
      selfPct: pct(Number(it.playerValue || 0)),
      avgPct: pct(Number(it.leagueAvg || 0)),
      maxPct: pct(max),
    };
  });
});

const leagueTotal = computed(() => leagueItems.value[0]?.totalPlayers || 0);

const seasonItems = computed(() => {
  const stat = currentSeasonStat.value;
  if (!stat) {
    return [];
  }
  return [
    { label: "场次", value: stat.games || 0 },
    { label: "场均得分", value: oneDecimal(stat.avgPoints) },
    { label: "篮板", value: oneDecimal(stat.avgRebounds) },
    { label: "助攻", value: oneDecimal(stat.avgAssists) },
    { label: "抢断", value: oneDecimal(stat.avgSteals) },
    { label: "盖帽", value: oneDecimal(stat.avgBlocks) },
    { label: "三分", value: oneDecimal(stat.avgThreePointersMade) },
    {
      label: "投篮命中率",
      value: Number(stat.fieldGoalPct || 0) > 0 ? `${oneDecimal(stat.fieldGoalPct)}%` : "-",
    },
  ];
});

const fetchSeasonStats = async (playerId: number) => {
  statsLoading.value = true;
  seasonStats.value = [];
  seasonHistory.value = [];
  selectedSeason.value = null;
  historyType.value = 2;
  try {
    const res = await getPlayerSeasonStats({ playerId });
    if (res.code === 200) {
      seasonStats.value = res.data?.seasons || [];
      seasonHistory.value = res.data?.history || [];
      selectedSeason.value = seasonStats.value[0]?.season ?? null;
    }
  } catch (error) {
    console.error("获取球员赛季数据失败:", error);
  } finally {
    statsLoading.value = false;
  }
};

const load = async (playerId: number) => {
  detailLoading.value = true;
  currentPlayer.value = null;
  fetchSeasonStats(playerId);
  try {
    const res = await getPlayerDetail({ playerId });
    if (res.code === 200) {
      currentPlayer.value = res.data?.player || null;
    } else {
      ElMessage.error(res.message || "获取球员详情失败");
    }
  } catch (error) {
    ElMessage.error("获取球员详情失败");
    console.error(error);
  } finally {
    detailLoading.value = false;
  }
};

watch(
  () => [props.modelValue, props.playerId] as const,
  ([open, playerId]) => {
    if (open && playerId) {
      load(playerId);
    }
    if (!open) {
      currentPlayer.value = null;
    }
  },
  { immediate: true },
);

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};
</script>

<style scoped>
.detail-title {
  display: flex;
  align-items: center;
  gap: 10px;
}

.detail-title .name {
  font-size: 18px;
  font-weight: 700;
  color: #1e293b;
}

.detail-title .badge {
  font-size: 12px;
  font-weight: 600;
  color: #ea580c;
  background: rgba(249, 115, 22, 0.12);
  border-radius: 20px;
  padding: 3px 10px;
}

.detail-body {
  min-height: 180px;
}

.detail-layout {
  display: flex;
  gap: 18px;
  align-items: flex-start;
}

.detail-photo {
  flex-shrink: 0;
  width: 150px;
  border-radius: 12px;
  overflow: hidden;
  background: #f1f5f9;
}

.detail-photo img {
  width: 100%;
  display: block;
}

.detail-desc {
  flex: 1;
}

.season-block {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed #e2e8f0;
}

.season-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.season-title {
  font-size: 14px;
  font-weight: 700;
  color: #1e293b;
}

.season-team {
  font-size: 12px;
  font-weight: 600;
  color: #ea580c;
  background: rgba(249, 115, 22, 0.12);
  border-radius: 12px;
  padding: 2px 8px;
}

.season-select {
  width: 120px;
  margin-left: auto;
}

.league-block {
  margin-bottom: 14px;
  padding: 12px 14px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}

.league-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.league-title {
  font-size: 13px;
  font-weight: 700;
  color: #0f172a;
}

.league-sub {
  font-size: 11px;
  color: #94a3b8;
}

.league-legend {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-left: auto;
  font-size: 11px;
  color: #64748b;
}

.league-legend .dot {
  width: 9px;
  height: 9px;
  border-radius: 3px;
  margin-left: 6px;
}

.league-legend .dot:first-child {
  margin-left: 0;
}

.dot-max {
  background: #e2e8f0;
  border: 1px solid #cbd5e1;
}

.dot-self {
  background: linear-gradient(180deg, #fb923c, #f97316);
}

.dot-avg {
  background: #94a3b8;
}

.bar-chart {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
  padding: 22px 4px 0;
}

.bar-group {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.bar-plot {
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 8px;
  width: 100%;
  height: 150px;
  border-bottom: 1px solid #e2e8f0;
}

.bar {
  position: relative;
  width: 18px;
  min-height: 2px;
  border-radius: 4px 4px 0 0;
}

.bar-self {
  background: linear-gradient(180deg, #fb923c, #f97316);
}

.bar-avg {
  background: #94a3b8;
}

.bar-max {
  background: #e2e8f0;
  border: 1px solid #cbd5e1;
  border-bottom: none;
}

.bar-value {
  position: absolute;
  bottom: calc(100% + 3px);
  left: 50%;
  transform: translateX(-50%);
  font-size: 10.5px;
  font-weight: 700;
  color: #475569;
  white-space: nowrap;
}

.bar-self .bar-value {
  color: #ea580c;
}

.bar-label {
  font-size: 12px;
  font-weight: 700;
  color: #475569;
}

.league-ranks {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
  padding-top: 9px;
  border-top: 1px dashed #e2e8f0;
}

.ranks-title {
  font-size: 12px;
  font-weight: 700;
  color: #475569;
}

.rank-chip {
  font-size: 12px;
  color: #475569;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 999px;
  padding: 2px 8px;
}

.rank-chip b {
  color: #ea580c;
}

.ranks-total {
  margin-left: auto;
  font-size: 11px;
  color: #94a3b8;
}

.season-body {
  min-height: 96px;
}

.season-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.season-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 12px 6px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}

.season-item .stat-value {
  font-size: 20px;
  font-weight: 800;
  color: #0f172a;
}

.season-item .stat-label {
  font-size: 12px;
  color: #64748b;
}

.history-block {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed #e2e8f0;
}

.history-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.history-table :deep(.el-table__cell) {
  padding: 5px 0;
}

.history-table :deep(.el-table__header .cell) {
  white-space: nowrap;
}

@media (max-width: 900px) {
  .detail-layout {
    flex-direction: column;
  }
  .bar-chart {
    gap: 4px;
  }
  .bar-plot {
    height: 120px;
    gap: 5px;
  }
  .bar {
    width: 14px;
  }
}

@media (max-width: 600px) {
  .season-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .bar-chart {
    grid-template-columns: repeat(5, 84px);
    justify-content: start;
    overflow-x: auto;
  }
}
</style>

<style>
/* 详情弹窗限宽并允许内容区滚动 */
.player-detail-dialog {
  max-width: 94vw;
}

.player-detail-dialog .el-dialog__body {
  max-height: 72vh;
  overflow-y: auto;
}
</style>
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
            aria-label="选择赛季"
            size="small"
            class="season-select"
            placeholder="选择赛季"
          >
            <el-option
              v-for="s in seasonStats"
              :key="s.season"
              :label="seasonLabel(s.season)"
              :value="s.season ?? 0"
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
import type { PlayerLeagueCompareItem, PlayerHistoryRow, PlayerSeasonStat, PortalPlayer } from "@/types/portal/portalEntities";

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
const currentPlayer = ref<PortalPlayer | null>(null);
const seasonStats = ref<PlayerSeasonStat[]>([]);
const statsLoading = ref(false);
const selectedSeason = ref<number | null>(null);
const seasonHistory = ref<PlayerHistoryRow[]>([]);
const historyType = ref(2);

const historyRows = computed(() =>
  seasonHistory.value.filter((row) => Number(row.seasonType) === historyType.value),
);

const currentSeasonStat = computed(
  () => seasonStats.value.find((s) => s.season === selectedSeason.value) || null,
);

const seasonLabel = (season?: number) =>
  season === undefined ? "-" : `${season - 1}-${String(season).slice(2)}`;

const oneDecimal = (value?: number | string) => Number(value || 0).toFixed(1);

const pctText = (value?: number | string) => (Number(value || 0) > 0 ? `${oneDecimal(value)}%` : "-");

const leagueItems = computed(() => {
  const items: PlayerLeagueCompareItem[] = currentSeasonStat.value?.leagueCompare || [];
  return items.map((it) => {
    const max = Number(it.leagueMax || 0);
    const scale = max > 0 ? max : 1;
    const pct = (v: number) => Math.min(100, Math.max(v > 0 ? 2 : 0, (v / scale) * 100));
    return {
      key: it.key || "",
      label: it.label || "",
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
      seasonStats.value = (res.data?.seasons || []) as PlayerSeasonStat[];
      seasonHistory.value = (res.data?.history || []) as PlayerHistoryRow[];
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
      currentPlayer.value = (res.data?.player || null) as PortalPlayer | null;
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

<style scoped src="./PortalPlayerDialog.css"></style>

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
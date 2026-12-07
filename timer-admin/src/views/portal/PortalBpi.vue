<template>
  <div class="portal-bpi">
    <div class="page-header">
      <div>
        <h1 class="page-title">BPI 实力指数</h1>
        <p class="page-sub">
          ESPN Basketball Power Index
          <span v-if="season"> · {{ season }}</span>
          <span v-if="lastUpdated"> · 更新于 {{ formatUpdated }}</span>
        </p>
      </div>
      <div class="main-tabs">
        <button
          v-for="category in categories"
          :key="category.name"
          class="filter-btn"
          :class="{ active: activeName === category.name }"
          @click="activeName = category.name"
        >
          {{ category.displayName || category.name }}
        </button>
      </div>
    </div>

    <div v-loading="loading" class="bpi-table">
      <div class="bpi-scroll">
        <div class="bpi-row bpi-head">
          <div class="col-rank">#</div>
          <div class="col-team">球队</div>
          <el-tooltip
            v-for="column in activeCategory?.columns || []"
            :key="column.name"
            :content="column.description || column.displayName || column.label"
            placement="top"
            effect="dark"
          >
            <div class="col-stat">{{ column.label || column.displayName }}</div>
          </el-tooltip>
        </div>
        <div
          v-for="(team, index) in rows"
          :key="team.teamId"
          class="bpi-row clickable"
          :class="{ 'top-three': index < 3 }"
          @click="openTeam(team.teamId)"
        >
          <div class="col-rank">
            <span class="rank-num" :class="`rank-${index < 3 ? index + 1 : 'n'}`">{{ index + 1 }}</span>
          </div>
          <div class="col-team">
            <img
              v-if="team.logo"
              :src="team.logo"
              class="team-logo"
              alt=""
              loading="lazy"
              @error="onImgError"
            />
            <div class="team-meta">
              <b>{{ team.displayName }}</b>
              <span>{{ team.abbreviation }}</span>
            </div>
          </div>
          <div v-for="(value, i) in valuesOf(team)" :key="i" class="col-stat">
            {{ value }}
          </div>
        </div>
      </div>
      <el-empty
        v-if="!loading && !rows.length"
        description="暂无 BPI 数据，稍后再来看看"
      />
    </div>

    <p class="bpi-note">
      BPI 由 ESPN Analytics 提供：在中立场地对联盟平均球队的预期净胜分，正值强于平均。
    </p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import { getBpi } from "@/api/portal";
import { usePortalDetail } from "@/composables/usePortalDetail";

const { openTeam } = usePortalDetail();

const loading = ref(false);
const categories = ref<any[]>([]);
const teams = ref<any[]>([]);
const activeName = ref("");
const season = ref("");
const lastUpdated = ref("");

const activeCategory = computed(() =>
  categories.value.find((c) => c.name === activeName.value),
);

const rows = computed(() => {
  if (!activeCategory.value) return [];
  const name = activeCategory.value.name;
  return teams.value
    .map((team) => {
      const values = (team.categoryValues || []).find((v: any) => v.category === name);
      return values ? { ...team, totals: values.totals || [] } : null;
    })
    .filter((team): team is any => team !== null);
});

const valuesOf = (team: any) => (team.totals || []).map((v: string) => v || "-");

const formatUpdated = computed(() => {
  const raw = lastUpdated.value;
  if (!raw) return "";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw;
  return date.toLocaleString("zh-CN", { hour12: false });
});

const load = async () => {
  loading.value = true;
  try {
    const res = await getBpi();
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载 BPI 失败");
      return;
    }
    const data = res.data || {};
    categories.value = Array.isArray(data.categories) ? data.categories : [];
    teams.value = Array.isArray(data.teams) ? data.teams : [];
    season.value = data.season || "";
    lastUpdated.value = data.lastUpdated || "";
    if (!categories.value.some((c) => c.name === activeName.value)) {
      activeName.value = categories.value[0]?.name || "";
    }
  } catch (error) {
    console.error("加载 BPI 失败:", error);
    ElMessage.error("加载 BPI 失败");
  } finally {
    loading.value = false;
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(load);
</script>

<style scoped>
.clickable {
  cursor: pointer;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 24px;
  gap: 20px;
  flex-wrap: wrap;
}

.page-title {
  margin: 0 0 6px;
  font-size: 26px;
  font-weight: 800;
  color: #f1f5f9;
}

.page-sub {
  margin: 0;
  font-size: 13px;
  color: #94a3b8;
}

.main-tabs {
  display: flex;
  gap: 8px;
}

.filter-btn {
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(30, 41, 59, 0.75);
  color: #cbd5e1;
  font-size: 13px;
  padding: 7px 16px;
  border-radius: 20px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.filter-btn:hover {
  border-color: rgba(249, 115, 22, 0.5);
}

.filter-btn.active {
  background: linear-gradient(135deg, #f97316, #ea580c);
  border-color: transparent;
  color: #fff;
  font-weight: 600;
}

.bpi-table {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  overflow: hidden;
  min-height: 220px;
}

.bpi-scroll {
  overflow-x: auto;
}

.bpi-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 16px;
  min-width: 860px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}

.bpi-row:last-child {
  border-bottom: none;
}

.bpi-row:hover:not(.bpi-head) {
  background: rgba(249, 115, 22, 0.08);
}

.bpi-row.top-three .col-rank {
  color: #f97316;
}

.bpi-head {
  font-size: 12px;
  color: #94a3b8;
  background: rgba(15, 23, 42, 0.6);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.col-rank {
  width: 36px;
  flex-shrink: 0;
  text-align: center;
}

.rank-num {
  font-weight: 700;
  color: #cbd5e1;
}

.rank-1 {
  color: #fbbf24;
}

.rank-2 {
  color: #cbd5e1;
}

.rank-3 {
  color: #d97706;
}

.col-team {
  width: 190px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.team-logo {
  width: 26px;
  height: 26px;
  object-fit: contain;
  flex-shrink: 0;
}

.team-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.team-meta b {
  font-size: 14px;
  color: #e2e8f0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.team-meta span {
  font-size: 11px;
  color: #94a3b8;
}

.col-stat {
  flex: 1;
  min-width: 66px;
  text-align: center;
  font-size: 13px;
  color: #cbd5e1;
  white-space: nowrap;
}

.bpi-note {
  margin: 14px 2px 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.6;
}

@media (max-width: 720px) {
  .col-team {
    width: 150px;
  }
}
</style>
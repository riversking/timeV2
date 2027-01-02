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

    <PortalState v-if="loading && !rows.length" state="loading" text="正在加载 BPI 数据…" />
    <div v-else v-loading="loading" class="bpi-table">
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
          role="button"
          tabindex="0"
          @click="openTeam(team.teamId)"
          @keydown.enter.prevent="openTeam(team.teamId)"
          @keydown.space.prevent="openTeam(team.teamId)"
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
      <PortalState
        v-if="loadError && !loading && !rows.length"
        state="error"
        :text="loadError"
        @retry="load"
      />
      <PortalState
        v-else-if="!loading && !rows.length"
        state="empty"
        text="暂无 BPI 数据，稍后再来看看"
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
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import PortalState from "@/components/portal/PortalState.vue";
import type { BpiCategory, BpiTeam } from "@/types/portal/portalEntities";

const { openTeam } = usePortalDetail();

const loading = ref(false);
const loadError = ref("");
const categories = ref<BpiCategory[]>([]);
const teams = ref<BpiTeam[]>([]);
const activeName = ref("");
const season = ref("");
const lastUpdated = ref("");

const activeCategory = computed(() =>
  categories.value.find((c) => c.name === activeName.value),
);

const rows = computed<BpiTeam[]>(() => {
  if (!activeCategory.value) return [];
  const name = activeCategory.value.name;
  return teams.value.flatMap((team): BpiTeam[] => {
    const values = (team.categoryValues || []).find((v) => v.category === name);
    return values ? [{ ...team, totals: values.totals || [] }] : [];
  });
});

const valuesOf = (team: BpiTeam) => (team.totals || []).map((v) => v || "-");

const formatUpdated = computed(() => {
  const raw = lastUpdated.value;
  if (!raw) return "";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw;
  return date.toLocaleString("zh-CN", { hour12: false });
});

const load = async () => {
  loading.value = true;
  loadError.value = "";
  try {
    const res = await getBpi();
    if (res.code !== 200) {
      loadError.value = res.message || "加载 BPI 失败";
      ElMessage.error(loadError.value);
      return;
    }
    const data = res.data || {};
    categories.value = (Array.isArray(data.categories) ? data.categories : []) as BpiCategory[];
    teams.value = (Array.isArray(data.teams) ? data.teams : []) as BpiTeam[];
    season.value = data.season || "";
    lastUpdated.value = data.lastUpdated || "";
    if (!categories.value.some((c) => c.name === activeName.value)) {
      activeName.value = categories.value[0]?.name || "";
    }
  } catch {
    loadError.value = "加载 BPI 失败，请稍后重试";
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

<style scoped src="./PortalBpi.css"></style>
<style scoped>
.bpi-row.clickable:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}
</style>

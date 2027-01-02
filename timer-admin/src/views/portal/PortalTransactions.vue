<template>
  <div class="portal-tx">
    <div class="page-header">
      <div>
        <h1 class="page-title">交易动态</h1>
        <p class="page-sub">签约 · 裁掉 · 交易 · 双向合同</p>
      </div>
      <div class="header-actions">
        <el-select
          v-model="teamId"
          aria-label="球队筛选"
          class="team-select"
          filterable
          clearable
          placeholder="全部球队"
          @change="onTeamChange"
        >
          <el-option
            v-for="team in teamOptions"
            :key="team.id"
            :label="`${team.name} (${team.abbreviation})`"
            :value="team.id"
          >
            <div class="team-option">
              <img v-if="team.logo" :src="team.logo" class="option-logo" alt="" />
              <span class="option-name">{{ team.name }}</span>
              <em class="option-abbr">{{ team.abbreviation }}</em>
            </div>
          </el-option>
        </el-select>
        <span class="source-tag">来源 ESPN</span>
      </div>
    </div>

    <PortalState v-if="loading && !items.length" state="loading" text="正在加载交易动态…" />
    <div v-else v-loading="loading" class="tx-list">
      <article
        v-for="(tx, idx) in items"
        :key="`${tx.date}-${tx.teamAbbr}-${idx}`"
        class="tx-item"
      >
        <div class="tx-team">
          <img
            v-if="tx.logo"
            :src="tx.logo"
            class="tx-logo"
            alt=""
            loading="lazy"
            @error="onImgError"
          />
          <div v-else class="tx-logo placeholder">🏀</div>
          <div class="tx-team-meta">
            <b class="team-link" @click.stop="openTeamByKey(tx.teamAbbr)">{{ tx.teamName || tx.teamAbbr || "NBA" }}</b>
            <span v-if="tx.teamAbbr">{{ tx.teamAbbr }}</span>
          </div>
        </div>
        <p class="tx-desc">{{ tx.description }}</p>
        <time class="tx-time">{{ tx.date }}</time>
      </article>
    </div>

    <PortalState
      v-if="loadError && !loading && !items.length"
      state="error"
      :text="loadError"
      @retry="load(1)"
    />
    <PortalState
      v-else-if="!loading && !items.length"
      state="empty"
      text="暂无交易动态，稍后再来看看"
    />

    <div v-if="total > pageSize" class="tx-pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        small
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import { getEspnTransactionTeams, getEspnTransactions } from "@/api/portal";
import { useTeams } from "@/composables/portal/useTeams";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import PortalState from "@/components/portal/PortalState.vue";
import type { TransactionItem, TransactionTeamOption } from "@/types/portal/portalEntities";

const { teams, loadTeams: loadSharedTeams } = useTeams();
const { openTeam } = usePortalDetail();
const openTeamByKey = (key?: string) => {
  const team = teams.value.find((t) => t.key === key);
  openTeam(team?.teamId);
};

const PAGE_SIZE = 15;

const items = ref<TransactionItem[]>([]);
const total = ref(0);
const page = ref(1);
const pageSize = PAGE_SIZE;
const loading = ref(false);
const loadError = ref("");
const teamOptions = ref<TransactionTeamOption[]>([]);
const teamId = ref<string | number>("");

const loadTeams = async () => {
  try {
    const res = await getEspnTransactionTeams();
    if (res.code === 200) {
      teamOptions.value = (Array.isArray(res.data?.teams) ? res.data.teams : []) as TransactionTeamOption[];
    }
  } catch (error) {
    console.error("加载球队列表失败:", error);
  }
};

const onTeamChange = () => load(1);

const load = async (targetPage = page.value) => {
  loading.value = true;
  loadError.value = "";
  try {
    const res = await getEspnTransactions({
      currentPage: targetPage,
      pageSize: PAGE_SIZE,
      teamId: teamId.value || undefined,
    });
    if (res.code !== 200) {
      loadError.value = res.message || "加载交易动态失败";
      ElMessage.error(loadError.value);
      return;
    }
    items.value = (Array.isArray(res.data?.transactions)
      ? res.data.transactions
      : []) as TransactionItem[];
    total.value = Number(res.data?.total || items.value.length);
    page.value = targetPage;
  } catch {
    loadError.value = "加载交易动态失败，请稍后重试";
    ElMessage.error("加载交易动态失败");
  } finally {
    loading.value = false;
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(() => {
  loadTeams();
  loadSharedTeams();
  load(1);
});
</script>

<style scoped src="./PortalTransactions.css"></style>
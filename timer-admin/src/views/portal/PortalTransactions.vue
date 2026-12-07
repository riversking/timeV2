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

    <div v-loading="loading" class="tx-list">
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

    <el-empty
      v-if="!loading && !items.length"
      description="暂无交易动态，稍后再来看看"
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
import { useTeams } from "@/composables/useTeams";
import { usePortalDetail } from "@/composables/usePortalDetail";

const { teams, loadTeams: loadSharedTeams } = useTeams();
const { openTeam } = usePortalDetail();
const openTeamByKey = (key?: string) => {
  const team = teams.value.find((t: any) => t.key === key);
  openTeam(team?.teamId);
};

const PAGE_SIZE = 15;

const items = ref<any[]>([]);
const total = ref(0);
const page = ref(1);
const pageSize = PAGE_SIZE;
const loading = ref(false);
const teamOptions = ref<any[]>([]);
const teamId = ref<string>("");

const loadTeams = async () => {
  try {
    const res = await getEspnTransactionTeams();
    if (res.code === 200) {
      teamOptions.value = Array.isArray(res.data?.teams) ? res.data.teams : [];
    }
  } catch (error) {
    console.error("加载球队列表失败:", error);
  }
};

const onTeamChange = () => load(1);

const load = async (targetPage = page.value) => {
  loading.value = true;
  try {
    const res = await getEspnTransactions({
      currentPage: targetPage,
      pageSize: PAGE_SIZE,
      teamId: teamId.value || undefined,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载交易动态失败");
      return;
    }
    items.value = Array.isArray(res.data?.transactions)
      ? res.data.transactions
      : [];
    total.value = Number(res.data?.total || items.value.length);
    page.value = targetPage;
  } catch (error) {
    console.error("加载交易动态失败:", error);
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

<style scoped>
.team-link {
  cursor: pointer;
}

.team-link:hover {
  color: #fb923c;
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

.source-tag {
  font-size: 12px;
  color: #94a3b8;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  padding: 3px 10px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.team-select {
  width: 230px;
}

.team-option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.option-logo {
  width: 20px;
  height: 20px;
  object-fit: contain;
}

.option-name {
  flex: 1;
}

.option-abbr {
  font-style: normal;
  font-size: 12px;
  color: #94a3b8;
}

.tx-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 200px;
}

.tx-item {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 16px 18px;
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  transition: border-color 0.2s ease, transform 0.2s ease;
}

.tx-item:hover {
  transform: translateY(-2px);
  border-color: rgba(249, 115, 22, 0.5);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.35);
}

.tx-team {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 190px;
  flex-shrink: 0;
}

.tx-logo {
  width: 40px;
  height: 40px;
  object-fit: contain;
}

.tx-logo.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  background: #0f172a;
  border-radius: 8px;
}

.tx-team-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.tx-team-meta b {
  font-size: 14px;
  color: #e2e8f0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tx-team-meta span {
  font-size: 12px;
  color: #94a3b8;
}

.tx-desc {
  flex: 1;
  min-width: 0;
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  color: #cbd5e1;
}

.tx-time {
  flex-shrink: 0;
  font-size: 12px;
  color: #94a3b8;
  white-space: nowrap;
}

.tx-pager {
  display: flex;
  justify-content: center;
  margin-top: 22px;
}

@media (max-width: 720px) {
  .tx-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .tx-team {
    width: auto;
  }
}
</style>
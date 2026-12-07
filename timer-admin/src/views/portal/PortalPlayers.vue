<template>
  <div class="portal-players">
    <!-- 页面头 -->
    <div class="page-header">
      <div>
        <h1 class="page-title">球员库</h1>
        <p class="page-sub">按东西部选择球队，浏览该队现役球员；查看详情需登录</p>
      </div>
    </div>

    <div class="players-layout">
      <!-- 左侧：球队（东部 | 西部） -->
      <aside
        v-loading="teamsLoading"
        class="team-panel"
        :style="panelHeight ? { '--team-panel-height': `${panelHeight}px` } : undefined"
      >
        <div class="conference-columns">
          <div class="conf-col">
            <div class="conf-title">东部</div>
            <button
              v-for="t in eastTeams"
              :key="t.teamId"
              class="team-row"
              :class="{ active: selectedTeamId === t.teamId }"
              @click="selectTeam(t)"
            >
              <img
                v-if="teamLogo(t)"
                :src="teamLogo(t)"
                class="team-logo"
                loading="lazy"
                @error="onImgError"
              />
              <span class="team-name">{{ t.name }}</span>
            </button>
          </div>
          <div class="conf-col">
            <div class="conf-title">西部</div>
            <button
              v-for="t in westTeams"
              :key="t.teamId"
              class="team-row"
              :class="{ active: selectedTeamId === t.teamId }"
              @click="selectTeam(t)"
            >
              <img
                v-if="teamLogo(t)"
                :src="teamLogo(t)"
                class="team-logo"
                loading="lazy"
                @error="onImgError"
              />
              <span class="team-name">{{ t.name }}</span>
            </button>
          </div>
        </div>
      </aside>

      <!-- 右侧：该队球员（列表） -->
      <section class="players-main">
        <div v-loading="loading" class="list-wrap">
          <div v-if="players.length" ref="playerListRef" class="player-list">
            <div class="list-head">
              <span class="head-photo"></span>
              <span class="head-name">球员</span>
              <span class="head-meta">
                <span>号码</span>
                <span>位置</span>
                <span>身高</span>
              </span>
              <span class="head-action">操作</span>
            </div>
            <div
              v-for="p in players"
              :key="p.playerId"
              class="player-row"
              @click="handleCardClick(p)"
            >
              <div class="row-photo">
                <img
                  v-if="p.photoUrl"
                  :src="p.photoUrl"
                  class="row-photo-img"
                  loading="lazy"
                  @error="onImgError"
                />
                <div v-else class="row-photo-fallback">{{ (p.lastName || "?").charAt(0) }}</div>
              </div>
              <div class="row-name">{{ p.firstName }} {{ p.lastName }}</div>
              <div class="row-meta">
                <span class="row-jersey">{{ p.jersey ? `#${p.jersey}` : "-" }}</span>
                <span>{{ p.position || "-" }}</span>
                <span>{{ p.height ? `${p.height}cm` : "-" }}</span>
              </div>
              <div class="row-hint">
                <el-icon><Lock /></el-icon>
                查看详情
              </div>
            </div>
          </div>
          <el-empty v-else-if="!loading" description="该球队暂无球员" />
        </div>

        <div class="pagination">
          <el-pagination
            v-model:current-page="currentPage"
            v-model:page-size="pageSize"
            :total="total"
            :page-sizes="[12, 24, 48]"
            layout="total, sizes, prev, pager, next"
            @size-change="handleSizeChange"
            @current-change="handleCurrentChange"
          />
        </div>
      </section>
    </div>

    <!-- 球员详情弹窗（登录后可见） -->
    <PortalPlayerDialog v-model="detailVisible" :player-id="activePlayerId" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount } from "vue";
import { useRoute } from "vue-router";
import { ElMessage } from "element-plus";
import { Lock } from "@element-plus/icons-vue";
import { getPlayerPage } from "@/api/portal";
import { usePortalDetail } from "@/composables/usePortalDetail";
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { useTeams } from "@/composables/useTeams";

const route = useRoute();
const { playerVisible: detailVisible, activePlayerId, openPlayer } = usePortalDetail();

const { teams, loadTeams } = useTeams();
const teamsLoading = ref(false);
const selectedTeamId = ref<number | null>(null);

const currentPage = ref(1);
const pageSize = ref(12);
const total = ref(0);
const players = ref<any[]>([]);
const loading = ref(false);

// 左侧球队面板高度跟随右侧球员列表
const playerListRef = ref<HTMLElement | null>(null);
const panelHeight = ref<number | null>(null);
let listResizeObserver: ResizeObserver | null = null;

watch(
  playerListRef,
  (el) => {
    listResizeObserver?.disconnect();
    listResizeObserver = null;
    if (!el) {
      return;
    }
    panelHeight.value = el.offsetHeight;
    listResizeObserver = new ResizeObserver(() => {
      panelHeight.value = el.offsetHeight;
    });
    listResizeObserver.observe(el);
  },
  { flush: "post" },
);

onBeforeUnmount(() => listResizeObserver?.disconnect());

const byName = (a: any, b: any) => String(a.name || "").localeCompare(String(b.name || ""));
const eastTeams = computed(() => teams.value.filter((t) => t.conference === "Eastern").sort(byName));
const westTeams = computed(() => teams.value.filter((t) => t.conference === "Western").sort(byName));
const selectedTeam = computed(() => teams.value.find((t) => t.teamId === selectedTeamId.value) || null);

const teamLogo = (t: any) =>
  t.nbaDotComTeamId ? `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg` : "";

const fetchTeams = async () => {
  teamsLoading.value = true;
  try {
    const list = await loadTeams();
    if (list.length) {
      const first = eastTeams.value[0] || westTeams.value[0];
      if (first) {
        selectedTeamId.value = first.teamId;
      }
    }
  } catch (error) {
    console.error("加载球队失败:", error);
  } finally {
    teamsLoading.value = false;
  }
};

const fetchPlayerList = async () => {
  loading.value = true;
  try {
    const res = await getPlayerPage({
      currentPage: currentPage.value,
      pageSize: pageSize.value,
      teamId: selectedTeamId.value || 0,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "获取球员列表失败");
      return;
    }
    players.value = res.data?.players || [];
    total.value = res.data?.total || 0;
  } catch (error) {
    ElMessage.error("获取球员列表失败");
    console.error(error);
  } finally {
    loading.value = false;
  }
};

const selectTeam = (t: any) => {
  if (selectedTeamId.value === t.teamId) {
    return;
  }
  selectedTeamId.value = t.teamId;
  currentPage.value = 1;
  fetchPlayerList();
};

/** 卡片点击：统一走详情门控（未登录先提示登录） */
const handleCardClick = (p: any) => {
  openPlayer(p.playerId);
};

const handleSizeChange = (val: number) => {
  pageSize.value = val;
  currentPage.value = 1;
  fetchPlayerList();
};

const handleCurrentChange = (val: number) => {
  currentPage.value = val;
  fetchPlayerList();
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(async () => {
  await fetchTeams();
  await fetchPlayerList();
  // 首页点击球员卡片跳转过来：focus=playerId 直接打开详情
  const focus = Number(route.query.focus);
  if (focus) {
    openPlayer(focus);
  }
});
</script>

<style scoped>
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

/* 左右布局：左栏固定窄宽，高度与右侧球员列表一致 */
.players-layout {
  display: grid;
  grid-template-columns: 330px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

/* 左侧球队面板：东西部合并为一张列表卡片 */
.team-panel {
  display: flex;
  flex-direction: column;
  height: var(--team-panel-height, auto);
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  overflow: hidden;
}

.conference-columns {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.conf-col {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.conf-col + .conf-col {
  border-left: 1px solid rgba(255, 255, 255, 0.08);
}

/* 与右侧球员列表标题行等高 */
.conf-title {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  height: 36px;
  padding: 0 16px;
  background: rgba(255, 255, 255, 0.04);
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 12px;
  font-weight: 600;
  color: #94a3b8;
  letter-spacing: 0.5px;
}

/* 球队列表行，15 行均分撑满整列高度 */
.team-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  flex: 1;
  min-height: 34px;
  padding: 0 16px;
  border: none;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  background: transparent;
  color: #cbd5e1;
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;
  transition: background 0.18s ease, color 0.18s ease;
}

.team-row:last-child {
  border-bottom: none;
}

.team-row:hover {
  background: rgba(249, 115, 22, 0.08);
  color: #f1f5f9;
}

.team-row.active {
  background: rgba(249, 115, 22, 0.14);
  color: #fb923c;
  font-weight: 700;
}

.team-logo {
  width: 20px;
  height: 20px;
  object-fit: contain;
  flex-shrink: 0;
}

.team-name {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 右侧球员区域 */
.players-main {
  flex: 1;
  min-width: 0;
}

/* 球员列表 */
.list-wrap {
  min-height: 200px;
}

.player-list {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  overflow: hidden;
}

/* 列表解释行（列名） */
.list-head {
  display: flex;
  align-items: center;
  gap: 14px;
  height: 36px;
  padding: 0 16px;
  background: rgba(255, 255, 255, 0.04);
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 12px;
  color: #94a3b8;
  letter-spacing: 0.5px;
}

.head-photo {
  width: 44px;
  flex-shrink: 0;
}

.head-name {
  flex: 1;
  min-width: 0;
}

.head-meta {
  display: grid;
  grid-template-columns: 48px 44px 58px;
  gap: 12px;
  flex-shrink: 0;
}

.head-action {
  width: 78px;
  flex-shrink: 0;
  text-align: right;
}

.player-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 9px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  cursor: pointer;
  transition: background 0.18s ease;
}

.player-row:last-child {
  border-bottom: none;
}

.player-row:hover {
  background: rgba(249, 115, 22, 0.08);
}

.row-photo {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 12px;
  overflow: hidden;
  background: linear-gradient(135deg, #334155, #1e293b);
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(255, 255, 255, 0.1);
}

.row-photo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.row-photo-fallback {
  font-size: 16px;
  font-weight: 800;
  color: #64748b;
}

.row-name {
  flex: 1;
  min-width: 0;
  font-size: 14.5px;
  font-weight: 600;
  color: #f1f5f9;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.row-meta {
  display: grid;
  grid-template-columns: 48px 44px 58px;
  gap: 12px;
  flex-shrink: 0;
  font-size: 12.5px;
  color: #94a3b8;
}

.row-jersey {
  color: #fb923c;
  font-weight: 700;
}

.row-hint {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 4px;
  width: 78px;
  flex-shrink: 0;
  font-size: 12px;
  color: #64748b;
}

.player-row:hover .row-hint {
  color: #fb923c;
}

/* 分页（深色适配） */
.pagination {
  display: flex;
  justify-content: center;
  margin-top: 22px;
}

.pagination :deep(.el-pagination) {
  --el-pagination-text-color: #cbd5e1;
  --el-pagination-button-color: #cbd5e1;
  --el-pagination-hover-color: #fb923c;
  --el-pagination-bg-color: transparent;
  --el-pagination-button-bg-color: rgba(255, 255, 255, 0.06);
  --el-pagination-button-disabled-bg-color: transparent;
  --el-pagination-button-disabled-color: #475569;
}

.pagination :deep(.el-input__wrapper) {
  background-color: rgba(255, 255, 255, 0.06);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.12) inset;
}

.pagination :deep(.el-input__inner) {
  color: #cbd5e1;
}

/* 详情弹窗 */
/* 响应式 */
@media (max-width: 900px) {
  .players-layout {
    grid-template-columns: 1fr;
    align-items: stretch;
  }
  .team-panel {
    width: 100%;
    height: auto;
    min-height: 0;
    max-height: none;
  }
}

@media (max-width: 600px) {
  .row-hint,
  .head-action {
    display: none;
  }
  .row-meta,
  .head-meta {
    gap: 8px;
  }
}
</style>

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
              role="button"
              tabindex="0"
              @click="selectTeam(t)"
              @keydown.enter.prevent="selectTeam(t)"
              @keydown.space.prevent="selectTeam(t)"
            >
              <img
                v-if="teamLogo(t)"
                :src="teamLogo(t)"
                :alt="`${t.name} 队标`"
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
              role="button"
              tabindex="0"
              @click="selectTeam(t)"
              @keydown.enter.prevent="selectTeam(t)"
              @keydown.space.prevent="selectTeam(t)"
            >
              <img
                v-if="teamLogo(t)"
                :src="teamLogo(t)"
                :alt="`${t.name} 队标`"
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
              role="button"
              tabindex="0"
              @click="handleCardClick(p)"
              @keydown.enter.prevent="handleCardClick(p)"
              @keydown.space.prevent="handleCardClick(p)"
            >
              <div class="row-photo">
                <img
                  v-if="p.photoUrl"
                  :src="p.photoUrl"
                  :alt="`${p.firstName || ''} ${p.lastName || ''} 头像`"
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
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { useRoute } from "vue-router";
import { ElMessage } from "element-plus";
import { Lock } from "@element-plus/icons-vue";
import { getPlayerPage } from "@/api/portal";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { useTeams } from "@/composables/portal/useTeams";
import type { SportsTeam } from "@/types/portal/portalSports";
import type { PortalPlayer } from "@/types/portal/portalEntities";

const route = useRoute();
const { playerVisible: detailVisible, activePlayerId, openPlayer } = usePortalDetail();

const { teams, loadTeams } = useTeams();
const teamsLoading = ref(false);
const selectedTeamId = ref<number | null>(null);

const currentPage = ref(1);
const pageSize = ref(12);
const total = ref(0);
const players = ref<PortalPlayer[]>([]);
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

const byName = (a: SportsTeam, b: SportsTeam) => String(a.name || "").localeCompare(String(b.name || ""));
const eastTeams = computed(() => teams.value.filter((t) => t.conference === "Eastern").sort(byName));
const westTeams = computed(() => teams.value.filter((t) => t.conference === "Western").sort(byName));
const selectedTeam = computed(() => teams.value.find((t) => t.teamId === selectedTeamId.value) || null);

const teamLogo = (t: SportsTeam) =>
  t.nbaDotComTeamId ? nbaTeamLogoUrl(t) : "";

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
    players.value = (res.data?.players || []) as PortalPlayer[];
    total.value = res.data?.total || 0;
  } catch (error) {
    ElMessage.error("获取球员列表失败");
    console.error(error);
  } finally {
    loading.value = false;
  }
};

const selectTeam = (t: SportsTeam) => {
  if (selectedTeamId.value === t.teamId) {
    return;
  }
  selectedTeamId.value = t.teamId;
  currentPage.value = 1;
  fetchPlayerList();
};

/** 卡片点击：统一走详情门控（未登录先提示登录） */
const handleCardClick = (p: PortalPlayer) => {
  openPlayer(p.playerId ?? p.id);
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

<style scoped src="./PortalPlayers.css"></style>

<style scoped>
.team-row:focus-visible,
.player-row:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}
</style>

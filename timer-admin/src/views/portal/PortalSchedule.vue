<template>
  <div class="portal-schedule">
    <!-- 页面头 -->
    <div class="page-header">
      <div>
        <h1 class="page-title">赛程</h1>
        <p class="page-sub">{{ pageSub }}</p>
      </div>
      <div class="filter-bar">
        <div class="view-tabs">
          <button
            class="view-btn"
            :class="{ active: viewMode === 'list' }"
            @click="handleViewChange('list')"
          >
            列表
          </button>
          <button
            class="view-btn"
            :class="{ active: viewMode === 'calendar' }"
            @click="handleViewChange('calendar')"
          >
            日历
          </button>
        </div>
        <el-select
          v-model="selectedTeamId"
          aria-label="按球队筛选"
          placeholder="按球队筛选"
          clearable
          class="team-select"
          @change="handleTeamChange"
        >
          <el-option
            v-for="t in teams"
            :key="t.teamId"
            :label="t.name"
            :value="t.teamId"
          />
        </el-select>
        <el-date-picker
          v-if="viewMode === 'calendar'"
          v-model="calendarDate"
          type="date"
          placeholder="跳转任意日期"
          :clearable="false"
          class="date-picker"
        />
      </div>
    </div>

    <!-- 列表视图：左右切换日期，展示所选日期的比赛 -->
    <template v-if="viewMode === 'list'">
      <div class="date-bar">
        <button class="date-arrow" type="button" aria-label="前一天" @click="shiftSelectedDay(-1)">
          ‹
        </button>
        <div class="date-track">
          <button
            v-for="d in dateWindow"
            :key="d.day"
            type="button"
            class="date-chip"
            :class="{ active: d.day === selectedDay, today: d.today }"
            @click="selectDay(d.day)"
          >
            <span class="date-week">{{ d.week }}</span>
            <span class="date-md">{{ d.md }}</span>
          </button>
        </div>
        <button class="date-arrow" type="button" aria-label="后一天" @click="shiftSelectedDay(1)">
          ›
        </button>
      </div>

      <div v-loading="loading" class="timeline">
        <div v-for="group in groupedGames" :key="group.day" class="day-group">
          <ScheduleGameRow
            v-for="g in group.items"
            :key="g.gameId"
            :game="g"
            :team-logo="teamLogo"
            :player-headshot="playerHeadshot"
            :avatar-error="onAvatarError"
            :img-error="onImgError"
            @open="openGame"
            @open-team="openTeamByKey"
            @open-highlights="openHighlights"
          />
        </div>

        <el-empty v-if="!loading && !games.length" description="当日暂无比赛" />
      </div>
    </template>

    <ScheduleCalendarView
      v-model="calendarDate"
      :loading-calendar="loadingCalendar"
      :day-count-map="dayCountMap"
      :selected-day-text="selectedDayText"
      :loading-day-games="loadingDayGames"
      :calendar-games="calendarGames"
      :team-logo="teamLogo"
      :player-headshot="playerHeadshot"
      :on-avatar-error="onAvatarError"
      @open="openGame"
      @open-team="openTeamByKey"
      @open-highlights="openHighlights"
    />
  <GameHighlightsDialog ref="highlightsRef" @open-detail="openGame" />
  <PortalPlayerDialog v-model="playerVisible" :player-id="activePlayerId" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { useRouter } from "vue-router";
import { VideoPlay } from "@element-plus/icons-vue";
import GameHighlightsDialog from "@/components/portal/GameHighlightsDialog.vue";
import ScheduleGameRow from "@/components/portal/ScheduleGameRow.vue";
import ScheduleCalendarView from "@/components/portal/ScheduleCalendarView.vue";
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import { usePortalScheduleCalendar } from "@/composables/portal/usePortalScheduleCalendar";
import type { ScheduleGame, TopPlayer } from "@/types/portal/portalSports";
import type { ScoreUpdatePayload } from "@/composables/portal/useScoreStream";
import { getGamePage, getGameDetail } from "@/api/portal";
import { useScoreStream } from "@/composables/portal/useScoreStream";
import { useTeams } from "@/composables/portal/useTeams";
import {
  WEEKDAYS,
  chinaToday,
  currentSeason,
  dayKey,
  dayLabel,
  formatClock,
  hasScore,
  headshotUrl,
  highlightDesc,
  highlightOf,
  isWinner,
  liveText,
  monthKey,
  periodLabel,
  periodsOf,
  playerInitial,
  playerMeta,
  playerShortName,
  recordText,
  shiftDay,
  sortGames,
  statusInfo,
  topPlayers,
} from "@/utils/portal/portalSchedule";

const router = useRouter();
const { playerVisible, activePlayerId, openPlayer, openTeam } = usePortalDetail();

const highlightsRef = ref<InstanceType<typeof GameHighlightsDialog> | null>(null);

/** 每批加载条数 */
const PAGE_SIZE = 20;
/** 距页面顶部/底部多少像素内触发加载 */
const EDGE_MARGIN = 400;

const todayStr = ref(chinaToday());

const openHighlights = (game: ScheduleGame) => {
  highlightsRef.value?.open(game);
};

/* ---------- 日期切换 ---------- */

const selectedDay = ref(todayStr.value);

/** 以选中日期为中心的 7 天窗口（ESPN 式左右切换） */
const dateWindow = computed(() =>
  Array.from({ length: 7 }, (_, index) => {
    const day = shiftDay(selectedDay.value, index - 3);
    const [y, m, d] = day.split("-").map(Number);
    return {
      day,
      week: WEEKDAYS[new Date(y, m - 1, d).getDay()],
      md: `${m}/${d}`,
      today: day === todayStr.value,
    };
  }),
);

let scheduleRequestSeq = 0;

const fetchSelectedDay = async () => {
  const seq = ++scheduleRequestSeq;
  loading.value = true;
  games.value = [];
  noMoreOlder.value = true;
  noMoreNewer.value = true;
  try {
    const res = await getGamePage({
      currentPage: 1,
      pageSize: 50,
      season: 0,
      date: selectedDay.value,
      teamId: selectedTeamId.value || 0,
    });
    if (seq !== scheduleRequestSeq) return;
    if (res.code === 200) {
      games.value = sortGames((res.data?.games || []) as ScheduleGame[]);
    }
  } catch (error) {
    if (seq !== scheduleRequestSeq) return;
    console.error("加载当日赛程失败:", error);
  } finally {
    if (seq === scheduleRequestSeq) {
      loading.value = false;
    }
  }
};

const selectDay = (day: string) => {
  if (!day || day === selectedDay.value) {
    return;
  }
  selectedDay.value = day;
  fetchSelectedDay();
  window.scrollTo({ top: 0, behavior: "auto" });
};

const shiftSelectedDay = (delta: number) => {
  selectDay(shiftDay(selectedDay.value, delta));
};

/* ---------- 列表时间线 ---------- */

const games = ref<ScheduleGame[]>([]);
const loading = ref(false);
const loadingOlder = ref(false);
const loadingNewer = ref(false);
const noMoreOlder = ref(false);
const noMoreNewer = ref(false);
const topRef = ref<HTMLElement | null>(null);
const bottomRef = ref<HTMLElement | null>(null);

const selectedTeamId = ref<number | null>(null);
const { teams, loadTeams } = useTeams();
const teamIdMap = computed<Record<string, number>>(() =>
  Object.fromEntries(
    teams.value
      .filter((t) => t.key !== undefined)
      .map((t) => [t.key as string, t.teamId]),
  ),
);
const openTeamByKey = (key?: string) => {
  if (!key) return;
  const teamId = teamIdMap.value[key];
  if (teamId !== undefined) openTeam(teamId);
};
const teamLogoMap = ref<Record<string, string>>({});

const teamLogo = (key?: string) => (key ? teamLogoMap.value[key] : "") || "";

const mergeGames = (incoming: ScheduleGame[]) => {
  const map = new Map<ScheduleGame["gameId"], ScheduleGame>();
  games.value.forEach((g) => map.set(g.gameId, g));
  incoming.forEach((g) => map.set(g.gameId, g));
  games.value = sortGames([...map.values()]);
};

/** 已加载集中 (day, id) 最大 / 最小的条目：作为行级翻页游标 */
const latestCursor = () => {
  let day = "";
  let id = 0;
  for (const g of games.value) {
    const d = String(g.day || "");
    const i = Number(g.id || 0);
    if (d > day || (d === day && i > id)) {
      day = d;
      id = i;
    }
  }
  return day ? { day, id } : null;
};

const earliestCursor = () => {
  let day = "";
  let id = 0;
  for (const g of games.value) {
    const d = String(g.day || "");
    const i = Number(g.id || 0);
    if (!day || d < day || (d === day && i < id)) {
      day = d;
      id = i;
    }
  }
  return day ? { day, id } : null;
};

const timelineReq = (mode: "forward" | "backward") => {
  const params: Record<string, unknown> = {
    currentPage: 1,
    pageSize: PAGE_SIZE,
    season: currentSeason(todayStr.value),
    teamId: selectedTeamId.value || 0,
    timelineMode: mode,
  };
  const cursor = mode === "forward" ? latestCursor() : earliestCursor();
  if (cursor) {
    params.cursorDay = cursor.day;
    params.cursorId = cursor.id;
  } else {
    params.anchorDay = todayStr.value;
  }
  return params;
};

/** 记录视口内第一条比赛行作为滚动锚点，插入更早数据后据此还原位置 */
const captureScrollAnchor = () => {
  const rows = document.querySelectorAll<HTMLElement>(".game-row[data-game-id]");
  for (const row of rows) {
    const rect = row.getBoundingClientRect();
    if (rect.bottom > 0) {
      return { gameId: row.dataset.gameId || "", top: rect.top };
    }
  }
  return null;
};

const restoreScrollAnchor = (
  anchor: { gameId: string; top: number } | null,
  prevScroll: number,
  delta: number,
) => {
  if (anchor?.gameId) {
    const el = document.querySelector<HTMLElement>(
      `.game-row[data-game-id="${anchor.gameId}"]`,
    );
    if (el) {
      window.scrollBy(0, el.getBoundingClientRect().top - anchor.top);
      return;
    }
  }
  if (delta > 0) {
    window.scrollTo(0, prevScroll + delta);
  }
};

/** 视口落在列表空白处时，自动滚到最近的一场比赛，避免整栏“消失” */
const ensureGameRowVisible = () => {
  const rows = Array.from(document.querySelectorAll<HTMLElement>(".game-row"));
  if (!rows.length) {
    return;
  }
  const visible = rows.some((row) => {
    const rect = row.getBoundingClientRect();
    return rect.bottom > 0 && rect.top < window.innerHeight;
  });
  if (visible) {
    return;
  }
  let nearest: HTMLElement | null = null;
  let nearestDistance = Number.POSITIVE_INFINITY;
  for (const row of rows) {
    const rect = row.getBoundingClientRect();
    const distance = rect.bottom <= 0 ? -rect.bottom : rect.top - window.innerHeight;
    if (distance < nearestDistance) {
      nearestDistance = distance;
      nearest = row;
    }
  }
  nearest?.scrollIntoView({ block: "center" });
};

const loadOlder = async () => {
  if (loadingOlder.value || noMoreOlder.value || loading.value) {
    return;
  }
  loadingOlder.value = true;
  const prevHeight = document.documentElement.scrollHeight;
  const prevScroll = window.scrollY;
  const anchor = captureScrollAnchor();
  try {
    const res = await getGamePage(timelineReq("backward"));
    if (res.code === 200) {
      const batch = res.data?.games || [];
      if (batch.length) {
        mergeGames(batch);
        await nextTick();
        const delta = document.documentElement.scrollHeight - prevHeight;
        // 以视口内比赛行为锚点还原位置，避免与浏览器滚动锚定叠加导致跳到空白页尾
        if (viewMode.value === "list") {
          restoreScrollAnchor(anchor, prevScroll, delta);
          ensureGameRowVisible();
        }
      }
      noMoreOlder.value = batch.length < PAGE_SIZE;
    }
  } catch (error) {
    console.error("加载更早比赛失败:", error);
  } finally {
    loadingOlder.value = false;
  }
};

const loadNewer = async () => {
  if (loadingNewer.value || noMoreNewer.value || loading.value) {
    return;
  }
  loadingNewer.value = true;
  let success = false;
  try {
    const res = await getGamePage(timelineReq("forward"));
    if (res.code === 200) {
      success = true;
      const batch = res.data?.games || [];
      if (batch.length) {
        mergeGames(batch);
      }
      noMoreNewer.value = batch.length < PAGE_SIZE;
    }
  } catch (error) {
    console.error("加载更晚比赛失败:", error);
  } finally {
    loadingNewer.value = false;
    if (success) {
      nextTick(maybeLoadNewer);
    }
  }
};

/** 底部哨兵进入触发区则加载更晚的比赛（加载完成后链式补查，覆盖内容不满一屏的情况） */
const maybeLoadNewer = () => {
  const el = bottomRef.value;
  if (!el || loading.value || loadingNewer.value || noMoreNewer.value) {
    return;
  }
  if (el.getBoundingClientRect().top <= window.innerHeight + EDGE_MARGIN) {
    loadNewer();
  }
};

/** 顶部哨兵进入触发区（页首附近）则加载更早的比赛；仅在向上滚动时触发，避免下滑浏览时无谓预取 */
let lastScrollY = 0;
let blankCheckTimer = 0;

const elementInViewport = (el: Element) => {
  const rect = el.getBoundingClientRect();
  return rect.bottom > 0 && rect.top < window.innerHeight;
};

/** 滚动后若视口既无比赛行也无加载哨兵，说明落在了空白区域，自动回到最近一场比赛 */
const checkBlankViewport = () => {
  window.clearTimeout(blankCheckTimer);
  blankCheckTimer = window.setTimeout(() => {
    if (viewMode.value !== "list" || !games.value.length || loading.value) {
      return;
    }
    if (Array.from(document.querySelectorAll(".game-row")).some(elementInViewport)) {
      return;
    }
    if (Array.from(document.querySelectorAll(".load-sentinel")).some(elementInViewport)) {
      return;
    }
    ensureGameRowVisible();
  }, 200);
};

const onScroll = () => {
  if (viewMode.value !== "list") {
    return;
  }
  const goingUp = window.scrollY < lastScrollY;
  lastScrollY = window.scrollY;
  const el = topRef.value;
  if (el && goingUp && games.value.length && !loadingOlder.value && !noMoreOlder.value) {
    const top = el.getBoundingClientRect().top;
    if (top >= -EDGE_MARGIN && top <= window.innerHeight) {
      loadOlder();
    }
  }
  maybeLoadNewer();
  checkBlankViewport();
};

/** 页首向上滑动意图（滚轮/触摸）：页面已无法继续向上滚动时，同样加载更早的比赛 */
const canLoadOlder = () =>
  viewMode.value === "list" && games.value.length && !loadingOlder.value && !noMoreOlder.value;

const onWheel = (e: WheelEvent) => {
  if (e.deltaY < 0 && window.scrollY <= 1 && canLoadOlder()) {
    loadOlder();
  }
};

let touchStartY = 0;
const onTouchStart = (e: TouchEvent) => {
  touchStartY = e.touches[0]?.clientY ?? 0;
};
const onTouchMove = (e: TouchEvent) => {
  const y = e.touches[0]?.clientY ?? 0;
  if (y > touchStartY + 10 && window.scrollY <= 1 && canLoadOlder()) {
    loadOlder();
  }
};

const groupedGames = computed(() => {
  const groups: { day: string; label: string; items: ScheduleGame[] }[] = [];
  for (const g of games.value) {
    const day = String(g.day || (g.dateTime ? g.dateTime.slice(0, 10) : ""));
    let last = groups[groups.length - 1];
    if (!last || last.day !== day) {
      last = { day, label: dayLabel(day, todayStr.value), items: [] };
      groups.push(last);
    }
    last.items.push(g);
  }
  return groups;
});

/* ---------- 日历视图 ---------- */

const viewMode = ref<"list" | "calendar">("list");
/** 列表滚动位置：切换视图后恢复，避免回到列表时停在错误位置 */
let listScrollY = 0;

const {
  calendarDate,
  dayCountMap,
  calendarGames,
  loadingCalendar,
  loadingDayGames,
  selectedDayText,
  fetchCalendar,
  fetchDayGames,
} = usePortalScheduleCalendar({ viewMode, selectedTeamId });

const pageSub = computed(() => {
  if (viewMode.value === "calendar") {
    return "翻月浏览或选择任意日期查看赛程，可查看往年赛季";
  }
  return "左右切换日期查看比赛，可查看任意历史比赛日";
});

const fetchTeams = async () => {
  try {
    const list = await loadTeams();
    const map: Record<string, string> = {};
    for (const t of list) {
      if (t.key && t.nbaDotComTeamId) {
        map[t.key] = nbaTeamLogoUrl(t);
      }
    }
    teamLogoMap.value = map;
  } catch (error) {
    console.error("加载球队信息失败:", error);
  }
};

/* ---------- 交互 ---------- */

/** 点击比赛进入详情页（每节比分 + 球员数据） */
const openGame = (g: ScheduleGame) => {
  if (g.gameId === undefined) return;
  router.push(`/portal/game/${g.gameId}`);
};

const handleViewChange = (mode: "list" | "calendar") => {
  if (viewMode.value === mode) return;
  if (viewMode.value === "list") {
    listScrollY = window.scrollY;
  }
  viewMode.value = mode;
  if (mode === "calendar") {
    fetchCalendar();
    fetchDayGames();
    return;
  }
  if (!games.value.length) {
    listScrollY = 0;
    fetchSelectedDay();
  }
  // 列表重新挂载后恢复进入日历前的滚动位置，避免停在空白或越界位置
  nextTick(() => {
    const maxScroll = Math.max(0, document.documentElement.scrollHeight - window.innerHeight);
    window.scrollTo(0, Math.min(listScrollY, maxScroll));
    lastScrollY = window.scrollY;
    ensureGameRowVisible();
    maybeLoadNewer();
  });
};

const handleTeamChange = () => {
  if (viewMode.value === "list") {
    fetchSelectedDay();
  } else {
    fetchCalendar();
    fetchDayGames();
  }
};

const avatarFailures = ref<Record<string, boolean>>({});

const playerHeadshot = (p?: TopPlayer) => {
  const url = headshotUrl(p);
  return url && !avatarFailures.value[url] ? url : "";
};

const onAvatarError = (p?: TopPlayer) => {
  const url = headshotUrl(p);
  if (url) avatarFailures.value = { ...avatarFailures.value, [url]: true };
};

const applyDetailInfo = (g: ScheduleGame, info: Partial<ScheduleGame>) => {
  if (!g || !info) return;
  g.awayTop = info.awayTop || null;
  g.homeTop = info.homeTop || null;
  g.period = info.period ?? g.period;
  g.clock = info.clock ?? g.clock;
  g.statusDetail = info.statusDetail ?? g.statusDetail;
  g.highlight = info.highlight || g.highlight;
  if (info.status) g.status = info.status;
  g.isClosed = Boolean(info.isClosed);
};

const detailRefreshing = new Set<number>();

/** 详情同步后刷新单场最佳球员（详情任务每分钟推送一次失效通知） */
const refreshGameCard = async (gameId: number) => {
  if (!gameId || detailRefreshing.has(gameId)) return;
  detailRefreshing.add(gameId);
  try {
    const res = await getGameDetail({ gameId });
    const info = (res?.code === 200 ? res.data?.detail?.game : null) as ScheduleGame | null;
    if (!info) return;
    games.value.forEach((g) => Number(g.gameId) === gameId && applyDetailInfo(g, info));
    calendarGames.value.forEach((g) => Number(g.gameId) === gameId && applyDetailInfo(g, info));
  } catch {
    // 实时增强失败不影响主列表展示
  } finally {
    detailRefreshing.delete(gameId);
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

/* ---------- 比分实时推送：更新列表/日历中已加载的比赛 ---------- */

const applyScore = (g: ScheduleGame, data: ScoreUpdatePayload) => {
  if (!g || Number(g.gameId) !== Number(data.gameId)) {
    return;
  }
  g.awayTeamScore = data.awayTeamScore;
  g.homeTeamScore = data.homeTeamScore;
  g.isClosed = data.isClosed;
  if (data.status) {
    g.status = data.status;
  }
  g.period = data.period ?? g.period;
  g.clock = data.clock ?? g.clock;
  g.statusDetail = data.statusDetail ?? g.statusDetail;
};

useScoreStream({
  onScoreUpdate: (data) => {
    games.value.forEach((g) => applyScore(g, data));
    calendarGames.value.forEach((g) => applyScore(g, data));
    const updated =
      games.value.find((g) => Number(g.gameId) === Number(data.gameId)) ||
      calendarGames.value.find((g) => Number(g.gameId) === Number(data.gameId));
    if (updated && hasScore(updated) && !updated.awayTop && !updated.homeTop) {
      refreshGameCard(Number(data.gameId));
    }
  },
  onGameDetailUpdate: (data) => {
    const id = Number(data?.gameId);
    if (id) {
      refreshGameCard(id);
    }
  },
});

onMounted(() => {
  fetchSelectedDay();
  fetchTeams();
  window.addEventListener("scroll", onScroll, { passive: true });
  window.addEventListener("resize", onScroll, { passive: true });
  window.addEventListener("wheel", onWheel, { passive: true });
  window.addEventListener("touchstart", onTouchStart, { passive: true });
  window.addEventListener("touchmove", onTouchMove, { passive: true });
});

onUnmounted(() => {
  window.clearTimeout(blankCheckTimer);
  window.removeEventListener("scroll", onScroll);
  window.removeEventListener("resize", onScroll);
  window.removeEventListener("wheel", onWheel);
  window.removeEventListener("touchstart", onTouchStart);
  window.removeEventListener("touchmove", onTouchMove);
});
</script>

<style scoped src="./PortalSchedule.css"></style>

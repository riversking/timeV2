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
          <div v-for="g in group.items" :key="g.gameId" class="game-row" :data-game-id="g.gameId" @click="openGame(g)">
            <div class="game-score-block">
              <div class="score-head">
                <div class="score-time">
                  <span class="score-time-main">{{ formatClock(g.dateTime) }}</span>
                  <span v-if="g.channel" class="score-time-sub">{{ g.channel }}</span>
                </div>
                <div v-if="periodsOf(g).length" class="score-head-labels">
                  <span v-for="q in periodsOf(g)" :key="`ha-${q.period}`">
                    {{ q.period }}
                  </span>
                  <b>T</b>
                </div>
              </div>
              <div class="score-team" :class="{ winner: isWinner(g, 'away') }">
                <div class="score-team-label">
                  <img
                    v-if="teamLogo(g.awayTeam)"
                    :src="teamLogo(g.awayTeam)"
                    alt=""
                    loading="lazy"
                    @error="onImgError"
                  />
                  <span class="score-team-name team-link" @click.stop="openTeamByKey(g.awayTeam)">{{ g.awayTeam }}</span>
                  <span v-if="recordText(g, 'away')" class="score-team-record">
                    {{ recordText(g, "away") }}
                  </span>
                </div>
                <div class="score-team-values">
                  <span v-if="periodsOf(g).length" class="score-quarters">
                    <span v-for="q in periodsOf(g)" :key="`a-${q.period}`">
                      {{ q.awayScore ?? 0 }}
                    </span>
                  </span>
                  <b class="score-num">{{ hasScore(g) ? (g.awayTeamScore ?? 0) : "-" }}</b>
                </div>
              </div>
              <div class="score-team" :class="{ winner: isWinner(g, 'home') }">
                <div class="score-team-label">
                  <img
                    v-if="teamLogo(g.homeTeam)"
                    :src="teamLogo(g.homeTeam)"
                    alt=""
                    loading="lazy"
                    @error="onImgError"
                  />
                  <span class="score-team-name team-link" @click.stop="openTeamByKey(g.homeTeam)">{{ g.homeTeam }}</span>
                  <span v-if="recordText(g, 'home')" class="score-team-record">
                    {{ recordText(g, "home") }}
                  </span>
                </div>
                <div class="score-team-values">
                  <span v-if="periodsOf(g).length" class="score-quarters">
                    <span v-for="q in periodsOf(g)" :key="`h-${q.period}`">
                      {{ q.homeScore ?? 0 }}
                    </span>
                  </span>
                  <b class="score-num">{{ hasScore(g) ? (g.homeTeamScore ?? 0) : "-" }}</b>
                </div>
              </div>
            </div>

            <div class="game-middle">
              <template v-if="g.status === 'InProgress'">
                <span class="live-pill"><i></i>{{ liveText(g) }}</span>
              </template>
              <template v-else-if="hasScore(g)">
                <button
                  v-if="highlightOf(g)"
                  class="hl-preview"
                  type="button"
                  @click.stop="openHighlights(g)"
                >
                  <img :src="highlightOf(g).thumbnail" alt="" loading="lazy" />
                  <span class="hl-preview-text">
                    <span class="hl-preview-title">
                      {{ highlightOf(g).headline || "高光时刻" }}
                    </span>
                    <span class="hl-preview-desc">
                      {{ highlightDesc(g) }}
                    </span>
                  </span>
                </button>
                <button v-else class="highlight-btn" type="button" @click.stop="openHighlights(g)">
                  <el-icon><VideoPlay /></el-icon>
                  <span>高光时刻</span>
                </button>
              </template>
              <template v-else>
                <el-tag :type="statusInfo(g).type" size="small" effect="dark">
                  {{ statusInfo(g).text }}
                </el-tag>
              </template>
            </div>

            <div class="game-performers">
              <div class="perf-title">
                <span>{{ hasScore(g) ? "Top Performers" : "赛前信息" }}</span>
                <span v-if="topPlayers(g).length" class="perf-more">详情 ›</span>
              </div>
              <div v-if="topPlayers(g).length" class="perf-list">
                <div
                  v-for="p in topPlayers(g)"
                  :key="`${g.gameId}-${p.side}`"
                  class="perf-row clickable"
                  @click.stop="openPlayer(p.playerId)"
                >
                  <img
                    v-if="playerHeadshot(p)"
                    class="perf-avatar"
                    :src="playerHeadshot(p)"
                    alt=""
                    loading="lazy"
                    @error="onAvatarError(p)"
                  />
                  <span v-else class="perf-avatar perf-avatar-fallback">
                    {{ playerInitial(p) }}
                  </span>
                  <div class="perf-info">
                    <div class="perf-head">
                      <span class="perf-name">{{ playerShortName(p) }}</span>
                      <span v-if="playerMeta(p)" class="perf-meta">{{ playerMeta(p) }}</span>
                    </div>
                    <div class="perf-stats">
                      <b>{{ p.points ?? 0 }}</b> PTS
                      <span>{{ p.rebounds ?? 0 }} REB</span>
                      <span>{{ p.assists ?? 0 }} AST</span>
                    </div>
                  </div>
                </div>
              </div>
              <div v-else class="perf-empty">
                <span>{{ hasScore(g) ? "暂无球员数据" : "比赛尚未开始" }}</span>
                <span class="perf-more">详情 ›</span>
              </div>
            </div>
          </div>
        </div>

        <el-empty v-if="!loading && !games.length" description="当日暂无比赛" />
      </div>
    </template>

    <!-- 日历视图：可浏览任意月份（含往赛季），用日期跳转查找 -->
    <template v-else>
      <div class="calendar-layout">
        <div v-loading="loadingCalendar" class="calendar-box">
          <el-calendar v-model="calendarDate">
            <template #date-cell="{ data }">
              <div class="cal-cell" :class="{ 'has-games': dayCountMap[data.day] > 0 }">
                <span class="cal-num">{{ Number(data.day.split("-")[2]) }}</span>
                <span v-if="dayCountMap[data.day]" class="cal-badge">
                  {{ dayCountMap[data.day] }} 场
                </span>
              </div>
            </template>
          </el-calendar>
        </div>

        <div class="calendar-games">
          <h3 class="day-title">{{ selectedDayText }} 的比赛</h3>
          <div v-loading="loadingDayGames" class="day-list">
            <div v-for="g in calendarGames" :key="g.gameId" class="day-item" @click="openGame(g)">
              <div class="game-score-block">
                <div class="cal-time">
                  <span class="cal-time-main">{{ formatClock(g.dateTime) }}</span>
                  <span v-if="g.channel" class="cal-time-sub">{{ g.channel }}</span>
                </div>
                <div v-if="periodsOf(g).length" class="score-head">
                  <span class="score-head-logo"></span>
                  <div class="score-head-info">
                    <span class="score-head-name"></span>
                    <span class="score-head-labels">
                      <span v-for="q in periodsOf(g)" :key="`hca-${q.period}`">
                        {{ q.period }}
                      </span>
                      <b>T</b>
                    </span>
                  </div>
                </div>
                <div class="score-team" :class="{ winner: isWinner(g, 'away') }">
                  <div class="score-team-info">
                    <div class="score-team-main">
                      <span class="score-team-name team-link" @click.stop="openTeamByKey(g.awayTeam)">{{ g.awayTeam }}</span>
                      <span class="score-tail">
                        <span v-if="periodsOf(g).length" class="score-quarters">
                          <span v-for="q in periodsOf(g)" :key="`ca-${q.period}`">
                            {{ q.awayScore ?? 0 }}
                          </span>
                        </span>
                        <b class="score-num">{{ hasScore(g) ? (g.awayTeamScore ?? 0) : "-" }}</b>
                      </span>
                    </div>
                    <div v-if="recordText(g, 'away')" class="score-team-record">
                      {{ recordText(g, "away") }}
                    </div>
                  </div>
                </div>
                <div class="score-team" :class="{ winner: isWinner(g, 'home') }">
                  <div class="score-team-info">
                    <div class="score-team-main">
                      <span class="score-team-name team-link" @click.stop="openTeamByKey(g.homeTeam)">{{ g.homeTeam }}</span>
                      <span class="score-tail">
                        <span v-if="periodsOf(g).length" class="score-quarters">
                          <span v-for="q in periodsOf(g)" :key="`ch-${q.period}`">
                            {{ q.homeScore ?? 0 }}
                          </span>
                        </span>
                        <b class="score-num">{{ hasScore(g) ? (g.homeTeamScore ?? 0) : "-" }}</b>
                      </span>
                    </div>
                    <div v-if="recordText(g, 'home')" class="score-team-record">
                      {{ recordText(g, "home") }}
                    </div>
                  </div>
                </div>
              </div>

              <div class="game-middle">
                <template v-if="g.status === 'InProgress'">
                  <span class="live-pill"><i></i>{{ liveText(g) }}</span>
                </template>
                <template v-else-if="hasScore(g)">
                  <button
                    v-if="highlightOf(g)"
                    class="hl-preview"
                    type="button"
                    @click.stop="openHighlights(g)"
                  >
                    <img :src="highlightOf(g).thumbnail" alt="" loading="lazy" />
                    <span class="hl-preview-text">
                      <span class="hl-preview-title">
                        {{ highlightOf(g).headline || "高光时刻" }}
                      </span>
                      <span class="hl-preview-desc">
                        {{ highlightDesc(g) }}
                      </span>
                    </span>
                  </button>
                  <button v-else class="highlight-btn" type="button" @click.stop="openHighlights(g)">
                    <el-icon><VideoPlay /></el-icon>
                    <span>高光时刻</span>
                  </button>
                </template>
                <template v-else>
                  <el-tag :type="statusInfo(g).type" size="small" effect="dark">
                    {{ statusInfo(g).text }}
                  </el-tag>
                </template>
              </div>

              <div class="game-performers">
                <div class="perf-title">Top Performers</div>
                <template v-if="topPlayers(g).length">
                  <div
                    v-for="p in topPlayers(g)"
                    :key="`${g.gameId}-${p.side}`"
                    class="perf-row"
                  >
                    <img
                      v-if="playerHeadshot(p)"
                      class="perf-avatar"
                      :src="playerHeadshot(p)"
                      alt=""
                      loading="lazy"
                      @error="onAvatarError(p)"
                    />
                    <span v-else class="perf-avatar perf-avatar-fallback">
                      {{ playerInitial(p) }}
                    </span>
                    <div class="perf-info">
                      <div class="perf-head">
                        <span class="perf-name">{{ playerShortName(p) }}</span>
                        <span v-if="playerMeta(p)" class="perf-meta">{{ playerMeta(p) }}</span>
                      </div>
                      <div class="perf-stats">
                        <b>{{ p.points ?? 0 }}</b> PTS
                        <span>{{ p.rebounds ?? 0 }} REB</span>
                        <span>{{ p.assists ?? 0 }} AST</span>
                      </div>
                    </div>
                  </div>
                </template>
                <span v-else class="no-perf">{{ hasScore(g) ? "暂无球员数据" : "待开赛" }}</span>
              </div>
            </div>
          </div>
          <el-empty
            v-if="!loadingDayGames && !calendarGames.length"
            description="该日暂无比赛"
            :image-size="70"
          />
        </div>
      </div>
    </template>
  <GameHighlightsDialog ref="highlightsRef" @open-detail="openGame" />
  <PortalPlayerDialog v-model="playerVisible" :player-id="activePlayerId" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from "vue";
import { useRouter } from "vue-router";
import { VideoPlay } from "@element-plus/icons-vue";
import GameHighlightsDialog from "@/components/GameHighlightsDialog.vue";
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { usePortalDetail } from "@/composables/usePortalDetail";
import { getGamePage, getGameCalendar, getGameDetail } from "@/api/portal";
import { useScoreStream } from "@/composables/useScoreStream";
import { useTeams } from "@/composables/useTeams";

const router = useRouter();
const { playerVisible, activePlayerId, openPlayer, openTeam } = usePortalDetail();

const highlightsRef = ref<InstanceType<typeof GameHighlightsDialog> | null>(null);

const openHighlights = (game: any) => {
  highlightsRef.value?.open(game);
};

const WEEKDAYS = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"];

/** 每批加载条数 */
const PAGE_SIZE = 20;
/** 距页面顶部/底部多少像素内触发加载 */
const EDGE_MARGIN = 400;

/** 中国观赛日（yyyy-MM-dd）：与后端比赛日口径一致 */
const chinaToday = () =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai" }).format(new Date());

const todayStr = ref(chinaToday());

/** NBA 赛季按结束年份标记（如 2026 年 10 月属于 2027 赛季） */
const currentSeason = () => {
  const [y, m] = todayStr.value.split("-").map(Number);
  return m >= 7 ? y + 1 : y;
};

const shiftDay = (day: string, delta: number) => {
  const [y, m, d] = day.split("-").map(Number);
  const date = new Date(y, m - 1, d + delta);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(
    date.getDate(),
  ).padStart(2, "0")}`;
};

const dayLabel = (day: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) {
    return day || "未知日期";
  }
  const [y, m, d] = day.split("-").map(Number);
  const base = `${y === Number(todayStr.value.slice(0, 4)) ? "" : `${y}年`}${m}月${d}日 ${
    WEEKDAYS[new Date(y, m - 1, d).getDay()]
  }`;
  if (day === todayStr.value) {
    return `今天 · ${base}`;
  }
  if (day === shiftDay(todayStr.value, -1)) {
    return `昨天 · ${base}`;
  }
  if (day === shiftDay(todayStr.value, 1)) {
    return `明天 · ${base}`;
  }
  return base;
};

const formatClock = (dt: string) => {
  if (!dt) return "-";
  const m = dt.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
  return m ? `${m[4]}:${m[5]}` : dt;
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

const fetchSelectedDay = async () => {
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
    if (res.code === 200) {
      games.value = sortGames(res.data?.games || []);
    }
  } catch (error) {
    console.error("加载当日赛程失败:", error);
  } finally {
    loading.value = false;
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

const games = ref<any[]>([]);
const loading = ref(false);
const loadingOlder = ref(false);
const loadingNewer = ref(false);
const noMoreOlder = ref(false);
const noMoreNewer = ref(false);
const topRef = ref<HTMLElement | null>(null);
const bottomRef = ref<HTMLElement | null>(null);

const selectedTeamId = ref<number | null>(null);
const { teams, loadTeams } = useTeams();
const teamIdMap = computed(() =>
  Object.fromEntries(teams.value.filter((t: any) => t.key).map((t: any) => [t.key, t.teamId])),
);
const openTeamByKey = (key: string) => openTeam(teamIdMap.value[key]);
const teamLogoMap = ref<Record<string, string>>({});

const teamLogo = (key: string) => teamLogoMap.value[key] || "";

/** 按（比赛日，开赛时间，id）正序：游标要求比赛日 + id，展示层再按时间细化同日顺序 */
const sortGames = (list: any[]) =>
  [...list].sort((a, b) => {
    const da = String(a.day || "");
    const db = String(b.day || "");
    if (da !== db) {
      return da < db ? -1 : 1;
    }
    const ta = String(a.dateTime || "");
    const tb = String(b.dateTime || "");
    if (ta !== tb) {
      return ta < tb ? -1 : 1;
    }
    return Number(a.id || 0) - Number(b.id || 0);
  });

const mergeGames = (incoming: any[]) => {
  const map = new Map<any, any>();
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
  const params: any = {
    currentPage: 1,
    pageSize: PAGE_SIZE,
    season: currentSeason(),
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
  const groups: { day: string; label: string; items: any[] }[] = [];
  for (const g of games.value) {
    const day = String(g.day || (g.dateTime ? g.dateTime.slice(0, 10) : ""));
    let last = groups[groups.length - 1];
    if (!last || last.day !== day) {
      last = { day, label: dayLabel(day), items: [] };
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
const calendarDate = ref(new Date());
const calendarMonth = ref("");
const dayCountMap = ref<Record<string, number>>({});
const calendarGames = ref<any[]>([]);
const loadingCalendar = ref(false);
const loadingDayGames = ref(false);

const monthKey = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;

const dayKey = (d: Date) =>
  `${monthKey(d)}-${String(d.getDate()).padStart(2, "0")}`;

const selectedDayText = computed(() => {
  const day = dayKey(calendarDate.value);
  const [y, m, d] = day.split("-").map(Number);
  return `${y}年${m}月${d}日 ${WEEKDAYS[new Date(y, m - 1, d).getDay()]}`;
});

const pageSub = computed(() => {
  if (viewMode.value === "calendar") {
    return "翻月浏览或选择任意日期查看赛程，可查看往年赛季";
  }
  return "左右切换日期查看比赛，可查看任意历史比赛日";
});

/** 日历不做赛季过滤：任何月份的赛程（含往赛季）都能查到 */
const fetchCalendar = async () => {
  const month = monthKey(calendarDate.value);
  loadingCalendar.value = true;
  try {
    const res = await getGameCalendar({
      season: 0,
      month,
      teamId: selectedTeamId.value || 0,
    });
    if (res.code === 200) {
      const map: Record<string, number> = {};
      for (const d of res.data?.days || []) {
        map[d.day] = d.count;
      }
      dayCountMap.value = map;
      calendarMonth.value = month;
    }
  } catch (error) {
    console.error("加载日历失败:", error);
  } finally {
    loadingCalendar.value = false;
  }
};

const fetchDayGames = async () => {
  const day = dayKey(calendarDate.value);
  loadingDayGames.value = true;
  try {
    const params: any = {
      currentPage: 1,
      pageSize: 50,
      date: day,
    };
    if (selectedTeamId.value) {
      params.teamId = selectedTeamId.value;
    }
    const res = await getGamePage(params);
    if (res.code === 200) {
      calendarGames.value = res.data?.games || [];
    }
  } catch (error) {
    console.error("加载当日比赛失败:", error);
  } finally {
    loadingDayGames.value = false;
  }
};

const fetchTeams = async () => {
  try {
    const list = await loadTeams();
    const map: Record<string, string> = {};
    for (const t of list) {
      if (t.key && t.nbaDotComTeamId) {
        map[t.key] = `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg`;
      }
    }
    teamLogoMap.value = map;
  } catch (error) {
    console.error("加载球队信息失败:", error);
  }
};

/* ---------- 交互 ---------- */

/** 点击比赛进入详情页（每节比分 + 球员数据） */
const openGame = (g: any) => {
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

// 日历选日 / 切月：月变化时重拉场次标记，月内选日只拉当日比赛
watch(calendarDate, () => {
  if (viewMode.value !== "calendar") return;
  if (monthKey(calendarDate.value) !== calendarMonth.value) {
    fetchCalendar();
  }
  fetchDayGames();
});

const statusInfo = (g: any): { text: string; type: "primary" | "warning" | "info" | "success" } => {
  if (g.isClosed) return { text: "已结束", type: "info" };
  if (g.status === "InProgress") return { text: "进行中", type: "warning" };
  if (g.status === "Final") return { text: "已结束", type: "info" };
  return { text: "未开赛", type: "primary" };
};

/** 已结束或进行中的比赛都有比分（未开赛只显示 VS） */
const hasScore = (g: any) => Boolean(g.isClosed) || g.status === "InProgress" || g.status === "Final";

const periodLabel = (period: number) => {
  if (!period || period < 1) return "";
  if (period <= 4) return `第${period}节`;
  return period === 5 ? "加时" : `加时${period - 4}`;
};

/** 实时状态文案：优先中场等特殊状态，其次节次+剩余时间 */
const liveText = (g: any) => {
  if (!g || g.status !== "InProgress") return "";
  const detail = String(g.statusDetail || "");
  if (/halftime/i.test(detail)) return "中场休息";
  const period = Number(g.period || 0);
  const clock = String(g.clock || "");
  if (period > 0) return `${periodLabel(period)}${clock ? ` ${clock}` : ""}`;
  return "进行中";
};

/** 每节比分（详情未同步时为空） */
const periodsOf = (g: any) => (Array.isArray(g?.periods) ? g.periods : []);

/** 球队战绩：总战绩 + 本场身份对应的主/客场战绩 */
const recordText = (g: any, side: "away" | "home") => {
  const record = side === "away" ? g?.awayRecord : g?.homeRecord;
  if (!record) return "";
  const total = `${record.wins ?? 0}-${record.losses ?? 0}`;
  const split =
    side === "away"
      ? `客场 ${record.awayWins ?? 0}-${record.awayLosses ?? 0}`
      : `主场 ${record.homeWins ?? 0}-${record.homeLosses ?? 0}`;
  return `${total} · ${split}`;
};

/** 两队表现最佳球员（后端按得分优先、篮板+助攻次之选出） */
const topPlayers = (g: any) => {
  const players: any[] = [];
  if (g?.awayTop) players.push({ ...g.awayTop, team: g.awayTeam, side: "away" });
  if (g?.homeTop) players.push({ ...g.homeTop, team: g.homeTeam, side: "home" });
  return players;
};

const avatarFailures = ref<Record<string, boolean>>({});

const headshotUrl = (p: any) =>
  p?.headshot ||
  (p?.playerId ? `https://a.espncdn.com/i/headshots/nba/players/full/${p.playerId}.png` : "");

const playerHeadshot = (p: any) => {
  const url = headshotUrl(p);
  return url && !avatarFailures.value[url] ? url : "";
};

const onAvatarError = (p: any) => {
  const url = headshotUrl(p);
  if (url) avatarFailures.value = { ...avatarFailures.value, [url]: true };
};

const playerShortName = (p: any) => {
  const shortName = String(p?.shortName || "").trim();
  if (shortName) return shortName;
  const parts = String(p?.name || "").trim().split(/\s+/);
  return parts.length > 1 ? `${parts[0][0]}. ${parts[parts.length - 1]}` : String(p?.name || "");
};

const playerInitial = (p: any) => String(playerShortName(p) || "?").charAt(0).toUpperCase();

const playerMeta = (p: any) =>
  [p?.jersey ? `#${p.jersey}` : "", p?.team].filter(Boolean).join(" - ");

const isWinner = (g: any, side: "away" | "home") => {
  if (!hasScore(g)) return false;
  const away = Number(g.awayTeamScore ?? 0);
  const home = Number(g.homeTeamScore ?? 0);
  return side === "away" ? away > home : home > away;
};

/** 首条高光视频（详情同步时写入，卡片做预览+说明） */
const highlightOf = (g: any) => {
  const video = g?.highlight;
  return video && video.thumbnail ? video : null;
};

/** 说明文案：与标题重复时用默认文案 */
const highlightDesc = (g: any) => {
  const video = highlightOf(g);
  if (!video) return "";
  const desc = String(video.description || "").trim();
  if (!desc || desc === String(video.headline || "").trim()) return "点击播放本场高光";
  return desc;
};

const applyDetailInfo = (g: any, info: any) => {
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
    const info = res?.code === 200 ? res.data?.detail?.game : null;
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

const applyScore = (g: any, data: any) => {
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

<style scoped>
.team-link {
  cursor: pointer;
}

.team-link:hover {
  text-decoration: underline;
}

.perf-row.clickable {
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

.filter-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

/* 视图切换 */
.view-tabs {
  display: flex;
  gap: 0;
  border-radius: 20px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.12);
}

.view-btn {
  padding: 7px 20px;
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.view-btn:hover {
  color: #f1f5f9;
}

.view-btn.active {
  color: #fff;
  background: linear-gradient(135deg, #f97316, #ea580c);
  font-weight: 600;
}

.team-select {
  width: 160px;
}

.team-select :deep(.el-select__wrapper) {
  background-color: rgba(255, 255, 255, 0.06);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.12) inset;
}

.team-select :deep(.el-select__placeholder),
.team-select :deep(.el-select__selected-item) {
  color: #cbd5e1;
}

.date-picker :deep(.el-input__wrapper) {
  background-color: rgba(255, 255, 255, 0.06);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.12) inset;
}

.date-picker :deep(.el-input__inner) {
  color: #cbd5e1;
}

.date-picker :deep(.el-input__inner)::placeholder {
  color: #94a3b8;
}

/* 时间线列表 */
.timeline {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 320px;
  overflow-anchor: none;
}

/* 日期切换栏（ESPN 式左右切换） */
.date-bar {
  position: sticky;
  top: 64px;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  padding: 6px 8px;
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.06);
  border-radius: 12px;
}

.date-arrow {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 8px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: transparent;
  color: #cbd5e1;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
  transition: all 0.2s ease;
}

.date-arrow:hover {
  color: #fb923c;
  border-color: rgba(249, 115, 22, 0.6);
}

.date-track {
  flex: 1;
  display: flex;
  gap: 6px;
  min-width: 0;
}

.date-chip {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 4px 0;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  transition: all 0.2s ease;
}

.date-chip:hover {
  color: #f1f5f9;
  background: rgba(255, 255, 255, 0.04);
}

.date-chip.today:not(.active) {
  color: #fb923c;
}

.date-chip.active {
  color: #fff;
  font-weight: 700;
  background: linear-gradient(135deg, #f97316, #ea580c);
}

.date-week {
  font-size: 10.5px;
  line-height: 1;
}

.date-md {
  font-size: 13px;
  font-weight: 700;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.day-group {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.day-header {
  position: sticky;
  top: 64px;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 14px;
  border-radius: 10px;
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.06);
}

.day-label {
  font-size: 14px;
  font-weight: 700;
  color: #fb923c;
  letter-spacing: 0.5px;
}

.day-count {
  font-size: 12px;
  color: #94a3b8;
}

.game-row {
  display: grid;
  grid-template-columns: minmax(380px, max-content) 214px minmax(230px, 1fr);
  gap: 10px 14px;
  align-items: center;
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  padding: 14px 20px;
  transition: all 0.2s ease;
  cursor: pointer;
}

.game-row:hover {
  border-color: rgba(249, 115, 22, 0.4);
  background: rgba(30, 41, 59, 0.95);
}

.score-time {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.score-time-main {
  font-size: 13px;
  font-weight: 700;
  color: #f1f5f9;
  font-variant-numeric: tabular-nums;
}

.score-time-sub {
  font-size: 11px;
  color: #64748b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.score-team-label {
  display: flex;
  align-items: center;
  gap: 9px;
  flex: 1 1 auto;
  min-width: 0;
}

.game-row .score-team-label img {
  width: 26px;
  height: 26px;
  object-fit: contain;
  flex-shrink: 0;
}

.score-team-values {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-shrink: 0;
}

.game-row .score-team-record {
  font-size: 10.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team {
  display: flex;
  align-items: center;
  gap: 10px;
}

.team.away {
  justify-content: flex-end;
}

.team.home {
  justify-content: flex-start;
}

.team-logo {
  width: 32px;
  height: 32px;
  object-fit: contain;
}

.team-name {
  font-size: 15px;
  font-weight: 700;
  color: #e2e8f0;
  letter-spacing: 0.5px;
  width: 46px;
}

.team.away .team-name {
  text-align: right;
}

.team.home .team-name {
  text-align: left;
}

.game-center {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.score {
  font-size: 20px;
  font-weight: 800;
  color: #cbd5e1;
  font-variant-numeric: tabular-nums;
  min-width: 34px;
  text-align: center;
}

.score.win {
  color: #fb923c;
}

.vs-sep {
  color: #475569;
  font-size: 16px;
}

.vs-text {
  font-size: 14px;
  font-weight: 700;
  color: #64748b;
  letter-spacing: 2px;
}

.game-status {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.channel {
  font-size: 12px;
  color: #64748b;
}

.game-score-block {
  display: flex;
  flex-direction: column;
  gap: 13px;
  min-width: 0;
}

.game-row .game-score-block {
  align-items: stretch;
  width: 100%;
}

.game-row .score-head {
  justify-content: flex-start;
  width: 100%;
}

.game-row .score-team {
  justify-content: flex-start;
  width: 100%;
}

.score-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.score-head-logo {
  width: 28px;
  flex-shrink: 0;
}

.score-head-info {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.score-head-name {
  min-width: 44px;
}

.score-head-labels {
  display: flex;
  flex-shrink: 0;
  gap: 10px;
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}

.score-head-labels span,
.score-head-labels b {
  width: 20px;
  text-align: right;
}

.score-head-labels b {
  width: 40px;
  color: #fb923c;
}

.score-team {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.score-team-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.score-team-main {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.score-team-record {
  font-size: 11px;
  color: #64748b;
}

.score-team img {
  width: 28px;
  height: 28px;
  object-fit: contain;
  flex-shrink: 0;
}

.score-team-name {
  min-width: 44px;
  font-size: 16px;
  font-weight: 700;
  color: #e2e8f0;
  letter-spacing: 0.5px;
}

.score-tail {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-shrink: 0;
}

.score-quarters {
  display: flex;
  flex-shrink: 0;
  gap: 10px;
  font-size: 12.5px;
  font-weight: 600;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}

.score-quarters > span {
  width: 20px;
  text-align: right;
}

.score-num {
  min-width: 40px;
  text-align: right;
  font-size: 24px;
  font-weight: 900;
  color: #94a3b8;
  font-variant-numeric: tabular-nums;
}

.score-team.winner .score-num {
  color: #fb923c;
}

.game-middle {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
}

.live-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 800;
  color: #fb923c;
}

.live-pill i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #fb923c;
  animation: live-pulse 1.6s ease-out infinite;
}

@keyframes live-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(249, 115, 22, 0.55);
  }
  70% {
    box-shadow: 0 0 0 7px rgba(249, 115, 22, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(249, 115, 22, 0);
  }
}

.highlight-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 11px;
  border-radius: 999px;
  border: 1px solid rgba(249, 115, 22, 0.45);
  background: rgba(249, 115, 22, 0.1);
  color: #fb923c;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.2s ease;
}

.highlight-btn:hover {
  background: rgba(249, 115, 22, 0.22);
}

.hl-preview {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 5px;
  width: 100%;
  padding: 5px;
  border-radius: 8px;
  border: 1px solid rgba(249, 115, 22, 0.35);
  background: rgba(249, 115, 22, 0.08);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.hl-preview:hover {
  border-color: rgba(249, 115, 22, 0.7);
  background: rgba(249, 115, 22, 0.16);
}

.hl-preview img {
  width: 100%;
  aspect-ratio: 16 / 9;
  border-radius: 5px;
  object-fit: cover;
  background: #0f172a;
}

.hl-preview-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  padding: 0 2px 1px;
}

.hl-preview-title {
  font-size: 11.5px;
  font-weight: 700;
  color: #fdba74;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.hl-preview-desc {
  font-size: 11px;
  line-height: 1.3;
  color: #94a3b8;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.game-performers {
  display: flex;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
}

/* 列表模式：右侧信息铺满列宽，避免大面积留白 */
.game-row .perf-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.game-row .perf-more {
  font-size: 10.5px;
  font-weight: 600;
  color: #64748b;
}

.game-row .perf-list {
  display: flex;
  gap: 18px;
  width: 100%;
}

.game-row .perf-list .perf-row {
  flex: 1 1 0;
  min-width: 0;
}

.game-row .perf-empty {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 10px 12px;
  border: 1px dashed rgba(148, 163, 184, 0.25);
  border-radius: 10px;
  font-size: 11px;
  color: #64748b;
}

@media (max-width: 560px) {
  .game-row .perf-list {
    flex-direction: column;
    gap: 8px;
  }
}

.perf-title {
  font-size: 10.5px;
  font-weight: 800;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: #64748b;
}

.perf-row {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.perf-avatar {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  border-radius: 50%;
  object-fit: cover;
  object-position: top center;
  background: #1e293b;
}

.perf-avatar-fallback {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(148, 163, 184, 0.25);
  font-size: 15px;
  font-weight: 800;
  color: #94a3b8;
}

.perf-info {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.perf-head {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
}

.perf-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12.5px;
  font-weight: 700;
  color: #e2e8f0;
}

.perf-meta {
  flex-shrink: 0;
  font-size: 10.5px;
  color: #94a3b8;
}

.perf-stats {
  display: flex;
  gap: 7px;
  font-size: 10.5px;
  font-weight: 600;
  color: #94a3b8;
  white-space: nowrap;
}

.perf-stats b {
  font-size: 12.5px;
  font-weight: 900;
  color: #fb923c;
}

.no-perf {
  font-size: 11px;
  color: #64748b;
}

.day-item .score-team-name {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.day-item .score-num {
  min-width: 30px;
  font-size: 16px;
}

.day-item .score-head-logo {
  display: none;
}

.day-item .score-head-name {
  min-width: 34px;
}

.day-item .score-head-labels {
  gap: 5px;
  font-size: 10px;
}

.day-item .score-head-labels span {
  width: 16px;
}

.day-item .score-head-labels b {
  width: 30px;
}

.day-item .score-quarters {
  flex-shrink: 0;
  gap: 5px;
  font-size: 10.5px;
}

.day-item .score-quarters > span {
  width: 16px;
}

.day-item .score-team-record {
  font-size: 9.5px;
}

.day-item .score-tail {
  gap: 5px;
}

.day-item .perf-row {
  gap: 7px;
}

.day-item .perf-avatar {
  width: 30px;
  height: 30px;
}

.day-item .perf-avatar-fallback {
  font-size: 12px;
}

.day-item .perf-name {
  font-size: 11px;
}

.day-item .perf-meta {
  font-size: 9.5px;
}

.day-item .perf-stats {
  gap: 5px;
  font-size: 9.5px;
}

.day-item .perf-stats b {
  font-size: 11px;
}

.day-item .live-pill {
  font-size: 12px;
}

.day-item .highlight-btn {
  font-size: 11px;
  padding: 4px 9px;
}

.day-item .hl-preview {
  gap: 4px;
  padding: 4px;
}

.day-item .hl-preview-title {
  font-size: 10.5px;
}

.day-item .hl-preview-desc {
  font-size: 10px;
  -webkit-line-clamp: 1;
}

/* 滚动加载状态 */
.load-sentinel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 14px 0 4px;
  min-height: 18px;
}

.load-status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #94a3b8;
}

.load-end {
  font-size: 12.5px;
  color: #64748b;
  letter-spacing: 1px;
}

/* 日历视图 */
.calendar-layout {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}

.calendar-box {
  width: 560px;
  flex-shrink: 0;
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 10px;
}

.calendar-box :deep(.el-calendar) {
  background-color: transparent;
  --el-calendar-border: transparent;
  --el-calendar-selected-bg-color: transparent;
  --el-text-color-primary: #cbd5e1;
}

.calendar-box :deep(.el-calendar__header) {
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.calendar-box :deep(.el-calendar__title) {
  color: #f1f5f9;
  font-weight: 700;
}

.calendar-box :deep(.el-calendar__button-group .el-button) {
  background: transparent;
  border-color: rgba(255, 255, 255, 0.15);
  color: #cbd5e1;
}

.calendar-box :deep(.el-calendar-table thead th) {
  color: #94a3b8;
  font-weight: 600;
}

.calendar-box :deep(.el-calendar-table td) {
  border-color: rgba(255, 255, 255, 0.06);
}

.calendar-box :deep(.el-calendar-table .el-calendar-day) {
  height: 58px;
  padding: 4px;
}

.calendar-box :deep(.el-calendar-table .el-calendar-day:hover) {
  background-color: rgba(249, 115, 22, 0.1);
}

.calendar-box :deep(.el-calendar-table td.is-selected) {
  background-color: transparent;
}

.calendar-box :deep(.el-calendar-table td.is-selected .el-calendar-day) {
  background-color: rgba(249, 115, 22, 0.22);
}

.calendar-box :deep(.el-calendar-table .el-calendar-day.is-selected) {
  color: #f1f5f9;
}

.calendar-box :deep(.el-calendar-table .prev-month .el-calendar-day),
.calendar-box :deep(.el-calendar-table .next-month .el-calendar-day) {
  color: #475569;
}

.cal-cell {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
}

.cal-num {
  font-size: 14px;
  font-weight: 600;
  color: inherit;
}

.cal-cell.has-games .cal-num {
  color: #fb923c;
}

.cal-badge {
  font-size: 10px;
  line-height: 1;
  padding: 2px 6px;
  border-radius: 8px;
  background: rgba(249, 115, 22, 0.18);
  color: #fb923c;
  white-space: nowrap;
}

/* 选中日比赛列表 */
.calendar-games {
  flex: 1;
  min-width: 0;
}

.day-title {
  margin: 0 0 14px;
  font-size: 17px;
  font-weight: 700;
  color: #f1f5f9;
  padding-left: 12px;
  position: relative;
}

.day-title::before {
  content: "";
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 16px;
  border-radius: 2px;
  background: linear-gradient(180deg, #fb923c, #ea580c);
}

.day-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 120px;
}

.day-item {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) 136px minmax(0, 1.15fr);
  align-items: center;
  gap: 8px 10px;
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  padding: 12px 16px;
  transition: border-color 0.2s;
  cursor: pointer;
}

.day-item:hover {
  border-color: rgba(249, 115, 22, 0.4);
}

.cal-time {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
}

.day-item .game-score-block {
  gap: 8px;
}

.cal-time-main {
  font-size: 12px;
  font-weight: 700;
  color: #f1f5f9;
  font-variant-numeric: tabular-nums;
}

.cal-time-sub {
  font-size: 9.5px;
  color: #64748b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.day-match {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.team-logo-sm {
  width: 22px;
  height: 22px;
  object-fit: contain;
}

.day-match .team-name {
  font-size: 13.5px;
  width: auto;
  min-width: 40px;
}

.day-center {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 64px;
  justify-content: center;
}

.score-sm {
  font-size: 15px;
  font-weight: 800;
  color: #cbd5e1;
  font-variant-numeric: tabular-nums;
}

.score-sm.win {
  color: #fb923c;
}

.day-status {
  display: flex;
  justify-content: flex-end;
}

/* 响应式 */
@media (max-width: 940px) {
  .game-row {
    grid-template-columns: 1fr;
    gap: 10px;
  }
  .team.away,
  .team.home {
    justify-content: center;
  }
  .calendar-layout {
    flex-direction: column;
  }
  .calendar-box {
    width: 100%;
  }
  .day-item {
    grid-template-columns: 1fr;
    gap: 8px;
  }
}
</style>

<template>
    <!-- 日历视图：可浏览任意月份（含往赛季），用日期跳转查找 -->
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
          <h2 class="day-title">{{ selectedDayText }} 的比赛</h2>
          <div v-loading="loadingDayGames" class="day-list">
            <div v-for="g in calendarGames" :key="g.gameId" class="day-item" @click="$emit('open', g)">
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
                      <span class="score-team-name team-link" @click.stop="$emit('openTeam', g.awayTeam || '')">{{ g.awayTeam }}</span>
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
                      <span class="score-team-name team-link" @click.stop="$emit('openTeam', g.homeTeam || '')">{{ g.homeTeam }}</span>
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
                    @click.stop="$emit('openHighlights', g)"
                  >
                    <img :src="highlightOf(g)?.thumbnail" alt="" loading="lazy" />
                    <span class="hl-preview-text">
                      <span class="hl-preview-title">
                        {{ highlightOf(g)?.headline || "高光时刻" }}
                      </span>
                      <span class="hl-preview-desc">
                        {{ highlightDesc(g) }}
                      </span>
                    </span>
                  </button>
                  <button v-else class="highlight-btn" type="button" @click.stop="$emit('openHighlights', g)">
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

<script setup lang="ts">
import {
  formatClock,
  hasScore,
  highlightDesc,
  highlightOf,
  isWinner,
  liveText,
  periodsOf,
  playerInitial,
  playerMeta,
  playerShortName,
  recordText,
  statusInfo,
  topPlayers,
} from "@/utils/portal/portalSchedule";
import type { ScheduleGame, TopPlayer } from "@/types/portal/portalSports";

const calendarDate = defineModel<Date>({ required: true });

const props = defineProps<{
  loadingCalendar: boolean;
  dayCountMap: Record<string, number>;
  selectedDayText: string;
  loadingDayGames: boolean;
  calendarGames: ScheduleGame[];
  teamLogo: (key: string) => string;
  playerHeadshot: (player: TopPlayer) => string;
  onAvatarError: (player: TopPlayer) => void;
}>();

const emit = defineEmits<{
  open: [game: ScheduleGame];
  openTeam: [key: string];
  openHighlights: [game: ScheduleGame];
}>();
</script>

<style scoped src="./ScheduleCalendarView.css"></style>

<template>
  <div class="game-row" :data-game-id="game.id" @click="$emit('open', game)">
              <div class="game-score-block">
                <div class="score-head">
                  <div class="score-time">
                    <span class="score-time-main">{{ formatClock(game.dateTime) }}</span>
                    <span v-if="game.channel" class="score-time-sub">{{ game.channel }}</span>
                  </div>
                  <div v-if="periodsOf(game).length" class="score-head-labels">
                    <span v-for="q in periodsOf(game)" :key="`ha-${q.period}`">
                      {{ q.period }}
                    </span>
                    <b>T</b>
                  </div>
                </div>
                <div class="score-team" :class="{ winner: isWinner(game, 'away') }">
                  <div class="score-team-label">
                    <img
                      v-if="teamLogo(game.awayTeam || '')"
                      :src="teamLogo(game.awayTeam || '')"
                      alt=""
                      loading="lazy"
                      @error="imgError"
                    />
                    <span class="score-team-name team-link" @click.stop="$emit('openTeam', game.awayTeam || '')">{{ game.awayTeam }}</span>
                    <span v-if="recordText(game, 'away')" class="score-team-record">
                      {{ recordText(game, "away") }}
                    </span>
                  </div>
                  <div class="score-team-values">
                    <span v-if="periodsOf(game).length" class="score-quarters">
                      <span v-for="q in periodsOf(game)" :key="`a-${q.period}`">
                        {{ q.awayScore ?? 0 }}
                      </span>
                    </span>
                    <b class="score-num">{{ hasScore(game) ? (game.awayTeamScore ?? 0) : "-" }}</b>
                  </div>
                </div>
                <div class="score-team" :class="{ winner: isWinner(game, 'home') }">
                  <div class="score-team-label">
                    <img
                      v-if="teamLogo(game.homeTeam || '')"
                      :src="teamLogo(game.homeTeam || '')"
                      alt=""
                      loading="lazy"
                      @error="imgError"
                    />
                    <span class="score-team-name team-link" @click.stop="$emit('openTeam', game.homeTeam || '')">{{ game.homeTeam }}</span>
                    <span v-if="recordText(game, 'home')" class="score-team-record">
                      {{ recordText(game, "home") }}
                    </span>
                  </div>
                  <div class="score-team-values">
                    <span v-if="periodsOf(game).length" class="score-quarters">
                      <span v-for="q in periodsOf(game)" :key="`h-${q.period}`">
                        {{ q.homeScore ?? 0 }}
                      </span>
                    </span>
                    <b class="score-num">{{ hasScore(game) ? (game.homeTeamScore ?? 0) : "-" }}</b>
                  </div>
                </div>
              </div>
  
              <div class="game-middle">
                <template v-if="game.status === 'InProgress'">
                  <span class="live-pill"><i></i>{{ liveText(game) }}</span>
                </template>
                <template v-else-if="hasScore(game)">
                  <button
                    v-if="highlightOf(game)"
                    class="hl-preview"
                    type="button"
                    @click.stop="$emit('openHighlights', game)"
                  >
                    <img :src="highlightOf(game)?.thumbnail" alt="" loading="lazy" />
                    <span class="hl-preview-text">
                      <span class="hl-preview-title">
                        {{ highlightOf(game)?.headline || "高光时刻" }}
                      </span>
                      <span class="hl-preview-desc">
                        {{ highlightDesc(game) }}
                      </span>
                    </span>
                  </button>
                  <button v-else class="highlight-btn" type="button" @click.stop="$emit('openHighlights', game)">
                    <el-icon><VideoPlay /></el-icon>
                    <span>高光时刻</span>
                  </button>
                </template>
                <template v-else>
                  <el-tag :type="statusInfo(game).type" size="small" effect="dark">
                    {{ statusInfo(game).text }}
                  </el-tag>
                </template>
              </div>
  
              <div class="game-performers">
                <div class="perf-title">
                  <span>{{ hasScore(game) ? "Top Performers" : "赛前信息" }}</span>
                  <span v-if="topPlayers(game).length" class="perf-more">详情 ›</span>
                </div>
                <div v-if="topPlayers(game).length" class="perf-list">
                  <div
                    v-for="p in topPlayers(game)"
                    :key="`${game.gameId}-${p.side}`"
                    class="perf-row clickable"
                    @click.stop="$emit('open', game)"
                  >
                    <img
                      v-if="playerHeadshot(p)"
                      class="perf-avatar"
                      :src="playerHeadshot(p)"
                      alt=""
                      loading="lazy"
                      @error="avatarError(p)"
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
                  <span>{{ hasScore(game) ? "暂无球员数据" : "比赛尚未开始" }}</span>
                  <span class="perf-more">详情 ›</span>
                </div>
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

const props = defineProps<{
  game: ScheduleGame;
  teamLogo: (key: string) => string;
  playerHeadshot: (player: TopPlayer) => string;
  avatarError: (player: TopPlayer) => void;
  imgError: (event: Event) => void;
}>();

const emit = defineEmits<{
  open: [game: ScheduleGame];
  openTeam: [key: string];
  openHighlights: [game: ScheduleGame];
}>();
</script>

<style scoped src="./ScheduleGameRow.css"></style>

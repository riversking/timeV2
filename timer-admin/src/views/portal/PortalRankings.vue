<template>
  <div class="portal-rankings">
    <!-- 页面头 -->
    <div class="page-header">
      <div>
        <h1 class="page-title">排行</h1>
        <p class="page-sub">
          球队东西部 / 分区排名与球员数据榜
          <span v-if="seasonText"> · {{ seasonText }}</span>
        </p>
      </div>
      <div class="main-tabs">
        <button
          v-for="tab in mainTabs"
          :key="tab.value"
          class="filter-btn"
          :class="{ active: mainTab === tab.value }"
          @click="mainTab = tab.value"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <!-- 球队排名 -->
    <template v-if="mainTab === 'team'">
      <div class="sub-filter">
        <button
          v-for="opt in scopeOptions"
          :key="opt.value"
          class="filter-btn small"
          :class="{ active: teamScope === opt.value }"
          @click="teamScope = opt.value"
        >
          {{ opt.label }}
        </button>
        <template v-if="teamScope === 'division'">
          <span class="filter-divider"></span>
          <button
            v-for="d in divisions"
            :key="d.value"
            class="filter-btn small"
            :class="{ active: division === d.value }"
            @click="division = d.value"
          >
            {{ d.label }}
          </button>
        </template>
      </div>

      <div v-loading="standingsLoading" class="rank-table" :class="{ 'is-loading': standingsLoading }">
        <div class="rank-row rank-head">
          <div class="col-rank">排名</div>
          <div class="col-team">球队</div>
          <div class="col-num">胜</div>
          <div class="col-num">负</div>
          <div class="col-num">胜率</div>
          <div class="col-num">胜差</div>
          <div class="col-num">近10</div>
          <div class="col-num">连续</div>
        </div>
        <div
          v-for="(t, idx) in teamRows"
          :key="t.teamId"
          class="rank-row clickable"
          :class="{ 'top-three': idx < 3 }"
          role="button"
          tabindex="0"
          @click="openTeam(t.teamId)"
          @keydown.enter.prevent="openTeam(t.teamId)"
          @keydown.space.prevent="openTeam(t.teamId)"
        >
          <div class="col-rank">
            <span class="rank-num" :class="rankClass(idx + 1)">{{ teamRank(t, idx) }}</span>
          </div>
          <div class="col-team">
            <div class="logo-box">
              <img
                v-if="teamLogo(t.key)"
                :src="teamLogo(t.key)"
                :alt="`${t.name || t.key || '球队'} 队标`"
                class="team-logo"
                loading="lazy"
                @error="onImgError"
              />
              <div v-else class="logo-fallback">{{ t.key }}</div>
            </div>
            <div class="team-text">
              <span class="team-name">{{ t.name }}</span>
              <span class="team-city">{{ t.city }}</span>
            </div>
          </div>
          <div class="col-num strong">{{ t.wins ?? 0 }}</div>
          <div class="col-num">{{ t.losses ?? 0 }}</div>
          <div class="col-num">{{ formatPct(t.winPct) }}</div>
          <div class="col-num">{{ formatGamesBack(t.gamesBack) }}</div>
          <div class="col-num">{{ t.lastTenWins ?? 0 }}-{{ t.lastTenLosses ?? 0 }}</div>
          <div class="col-num">
            <span :class="streakClass(t.streakDescription)">{{ t.streakDescription || "-" }}</span>
          </div>
        </div>
      </div>

      <el-empty
        v-if="!standingsLoading && !teamRows.length"
        description="暂无排名数据"
      />
    </template>

    <!-- 球员数据排名 -->
    <template v-else>
      <div class="sub-filter">
        <button
          v-for="s in scopeTabs"
          :key="s.value"
          class="filter-btn small"
          :class="{ active: playerScope === s.value }"
          @click="switchScope(s.value)"
        >
          {{ s.label }}
        </button>
        <span class="filter-divider"></span>
        <button
          v-for="tab in statTabs"
          :key="tab.value"
          class="filter-btn small"
          :class="{ active: statTab === tab.value }"
          @click="switchStat(tab.value)"
        >
          {{ tab.label }}
        </button>
        <span v-if="playerScope === 'daily' && dailyDate" class="daily-date">
          比赛日 {{ dailyDate }}（美东）
        </span>
        <span v-else-if="playerScope === 'season' && playerSeasonText" class="daily-date">
          {{ playerSeasonText }}
        </span>
      </div>

      <div v-loading="leadersLoading" class="leader-boards" :class="{ 'is-loading': leadersLoading }">
        <!-- 球员榜 -->
        <section class="leader-board">
          <div class="board-head">
            <span class="board-title">球员{{ statLabel }}榜</span>
            <span class="board-hint">{{ scopeHint }}</span>
          </div>

          <div
            v-if="featuredPlayer"
            class="featured-card clickable"
            role="button"
            tabindex="0"
            @click="openPlayer(featuredPlayer.playerId)"
            @keydown.enter.prevent="openPlayer(featuredPlayer.playerId)"
            @keydown.space.prevent="openPlayer(featuredPlayer.playerId)"
          >
            <span class="featured-badge">NO.1</span>
            <div class="featured-photo">
              <img
                v-if="featuredPlayer.photoUrl"
                :src="featuredPlayer.photoUrl"
                :alt="`${featuredPlayer.name || '球员'} 头像`"
                loading="lazy"
                @error="onImgError"
              />
              <div v-else class="photo-fallback">{{ (featuredPlayer.name || "?").charAt(0) }}</div>
            </div>
            <div class="featured-main">
              <div class="featured-name">{{ featuredPlayer.name }}</div>
              <div class="featured-meta">
                <span>{{ featuredPlayer.team || "-" }}</span>
                <span>·</span>
                <span>{{ featuredPlayer.position || "-" }}</span>
                <template v-if="playerScope === 'season'">
                  <span>·</span>
                  <span>{{ featuredPlayer.games || 0 }} 场</span>
                </template>
              </div>
              <div v-if="playerScope === 'daily'" class="featured-stats">
                <span v-for="s in dailyStats(featuredPlayer)" :key="s.label" class="featured-stat">
                  <b>{{ s.value }}</b>
                  <i>{{ s.label }}</i>
                </span>
              </div>
            </div>
            <div class="featured-value">
              <span class="featured-value-num">{{ formatValue(playerValue(featuredPlayer)) }}</span>
              <span class="featured-value-label">{{ featuredValueLabel }}</span>
            </div>
          </div>

          <div v-if="restPlayers.length" class="rank-table">
            <div class="rank-row rank-head">
              <div class="col-rank">排名</div>
              <div class="col-player">球员</div>
              <div class="col-num">球队</div>
              <div class="col-num">{{ statLabel }}</div>
              <div class="col-num">{{ playerScope === "daily" ? "板/助" : "场次" }}</div>
            </div>
            <div
              v-for="(p, idx) in restPlayers"
              :key="`${p.playerId}-${p.name}`"
              class="rank-row clickable"
              role="button"
              tabindex="0"
              @click="openPlayer(p.playerId)"
              @keydown.enter.prevent="openPlayer(p.playerId)"
              @keydown.space.prevent="openPlayer(p.playerId)"
            >
              <div class="col-rank">
                <span class="rank-num" :class="rankClass(idx + 2)">{{ idx + 2 }}</span>
              </div>
              <div class="col-player">
                <div class="photo-box">
                  <img
                    v-if="p.photoUrl"
                    :src="p.photoUrl"
                    :alt="`${p.name || '球员'} 头像`"
              class="player-photo"
                    loading="lazy"
                    @error="onImgError"
                  />
                  <div v-else class="photo-fallback">{{ (p.name || "?").charAt(0) }}</div>
                </div>
                <div class="player-text">
                  <span class="player-name">{{ p.name }}</span>
                  <span class="player-pos">{{ p.position || "-" }}</span>
                </div>
              </div>
              <div class="col-num">{{ p.team || "-" }}</div>
              <div class="col-num strong">{{ formatValue(playerValue(p)) }}</div>
              <div class="col-num">{{ playerExtra(p) }}</div>
            </div>
          </div>

          <el-empty v-if="!leadersLoading && !playerRows.length" description="暂无球员数据" />
        </section>

        <!-- 球队榜 -->
        <section class="leader-board">
          <div class="board-head">
            <span class="board-title">球队{{ statLabel }}榜</span>
            <span class="board-hint">{{ teamScopeHint }}</span>
          </div>

          <div
            v-if="featuredTeam"
            class="featured-card featured-team clickable"
            role="button"
            tabindex="0"
            @click="openTeamByKey(featuredTeam.team)"
            @keydown.enter.prevent="openTeamByKey(featuredTeam.team)"
            @keydown.space.prevent="openTeamByKey(featuredTeam.team)"
          >
            <span class="featured-badge">NO.1</span>
            <div class="featured-logo">
              <img
                v-if="teamLogo(featuredTeam.team)"
                :src="teamLogo(featuredTeam.team)"
                :alt="`${teamName(featuredTeam.team) || featuredTeam.team || '球队'} 队标`"
                loading="lazy"
                @error="onImgError"
              />
              <div v-else class="logo-fallback">{{ featuredTeam.team }}</div>
            </div>
            <div class="featured-main">
              <div class="featured-name">{{ teamName(featuredTeam.team) }}</div>
              <div class="featured-meta">
                <span>{{ featuredTeam.team }}</span>
                <template v-if="playerScope === 'season'">
                  <span>·</span>
                  <span>{{ featuredTeam.games || 0 }} 场</span>
                </template>
                <template v-else>
                  <span>·</span>
                  <span>净胜 {{ formatMargin(featuredTeam.margin) }}</span>
                </template>
              </div>
              <div v-if="playerScope === 'daily'" class="featured-stats">
                <span v-for="s in dailyStats(featuredTeam)" :key="s.label" class="featured-stat">
                  <b>{{ s.value }}</b>
                  <i>{{ s.label }}</i>
                </span>
              </div>
            </div>
            <div class="featured-value">
              <span class="featured-value-num">{{ formatValue(teamValue(featuredTeam)) }}</span>
              <span class="featured-value-label">{{ featuredValueLabel }}</span>
            </div>
          </div>

          <div v-if="restTeams.length" class="rank-table">
            <div class="rank-row rank-head">
              <div class="col-rank">排名</div>
              <div class="col-player">球队</div>
              <div class="col-num">{{ statLabel }}</div>
              <div class="col-num">{{ playerScope === "daily" ? "净胜" : "场次" }}</div>
            </div>
            <div
              v-for="(t, idx) in restTeams"
              :key="t.team"
              class="rank-row clickable"
              role="button"
              tabindex="0"
              @click="openTeamByKey(t.team)"
              @keydown.enter.prevent="openTeamByKey(t.team)"
              @keydown.space.prevent="openTeamByKey(t.team)"
            >
              <div class="col-rank">
                <span class="rank-num" :class="rankClass(idx + 2)">{{ idx + 2 }}</span>
              </div>
              <div class="col-player">
                <div class="logo-box">
                  <img
                    v-if="teamLogo(t.team)"
                    :src="teamLogo(t.team)"
                    :alt="`${teamName(t.team) || t.team || '球队'} 队标`"
                    class="team-logo"
                    loading="lazy"
                    @error="onImgError"
                  />
                  <div v-else class="logo-fallback">{{ t.team }}</div>
                </div>
                <div class="player-text">
                  <span class="player-name">{{ teamName(t.team) }}</span>
                  <span class="player-pos">{{ t.team }}</span>
                </div>
              </div>
              <div class="col-num strong">{{ formatValue(teamValue(t)) }}</div>
              <div
                class="col-num"
                :class="playerScope === 'daily' && (t.margin ?? 0) > 0 ? 'positive' : playerScope === 'daily' && (t.margin ?? 0) < 0 ? 'negative' : ''"
              >
                {{ teamExtra(t) }}
              </div>
            </div>
          </div>

          <el-empty v-if="!leadersLoading && !leaderTeams.length" description="暂无球队数据" />
        </section>
      </div>
    </template>
    <PortalPlayerDialog v-model="playerVisible" :player-id="activePlayerId" />
  </div>
</template>

<script setup lang="ts">
import PortalPlayerDialog from "@/components/portal/PortalPlayerDialog.vue";
import { usePortalDetail } from "@/composables/portal/usePortalDetail";
import { usePortalRankings } from "@/composables/portal/usePortalRankings";
import { formatMargin, statsOf, rankClass, formatPct, formatGamesBack, streakClass } from "@/utils/portal/portalRankings";

const { playerVisible, activePlayerId, openPlayer, openTeam } = usePortalDetail();

const {
  mainTabs,
  scopeOptions,
  divisions,
  scopeTabs,
  statTabs,
  mainTab,
  teamScope,
  division,
  playerScope,
  statTab,
  standings,
  standingsLoading,
  leadersLoading,
  dailyLeaders,
  dailyTeams,
  dailyDate,
  seasonLeaders,
  seasonTeams,
  statLabel,
  isDaily,
  isPercentage,
  scopeHint,
  teamScopeHint,
  featuredValueLabel,
  playerSeasonText,
  playerRows,
  leaderTeams,
  featuredPlayer,
  featuredTeam,
  restPlayers,
  restTeams,
  playerValue,
  teamValue,
  formatValue,
  dailyStats,
  playerExtra,
  teamExtra,
  teamIdMap,
  seasonText,
  teamRows,
  teamRank,
  teamLogo,
  teamName,
  switchScope,
  switchStat,
} = usePortalRankings();

const openTeamByKey = (key?: string) => {
  if (!key) return;
  const teamId = teamIdMap.value[key];
  if (teamId !== undefined) openTeam(teamId);
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};
</script>

<style scoped src="./PortalRankings.css"></style>

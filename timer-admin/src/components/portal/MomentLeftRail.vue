<template>
      <!-- 左侧：关注统计 / 社区 / 推荐 -->
      <aside aria-label="社区与关注" class="left-rail">
        <section class="side-card follow-card">
          <div class="side-head">
            <h2>我的关注</h2>
            <span v-if="!isClientLoggedIn" class="side-more">登录后查看</span>
          </div>
          <div class="follow-stats">
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? myCommunityIds.length : "—" }}</span>
              <span class="follow-label">球队</span>
            </div>
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? followingTotal : "—" }}</span>
              <span class="follow-label">关注的人</span>
            </div>
            <div class="follow-stat">
              <span class="follow-value">{{ isClientLoggedIn ? followersCount : "—" }}</span>
              <span class="follow-label">粉丝</span>
            </div>
          </div>
        </section>

        <section class="side-card">
          <div class="side-head">
            <h2>球队社区</h2>
            <button v-if="activeCommunity" class="side-more side-reset" @click="$emit('exitCommunity')">
              全部动态
            </button>
          </div>
          <div v-loading="teamsLoading" class="community-list scrollable">
            <div
              v-for="team in teams"
              :key="team.teamId"
              class="community-row"
              :class="{ active: isActiveCommunity(team.teamId) }"
              @click="$emit('openCommunity', team)"
            >
              <img :src="teamLogo(team)" class="team-logo" alt="" @error="$emit('imgError', $event)" />
              <span class="community-name">{{ team.name }}</span>
              <button
                class="follow-toggle"
                :class="{ followed: isCommunityJoined(team.teamId) }"
                :disabled="communityUpdating === Number(team.teamId)"
                @click.stop="$emit('toggleCommunity', team)"
              >
                {{ isCommunityJoined(team.teamId) ? "已加入" : "+ 加入" }}
              </button>
            </div>
            <p v-if="!teamsLoading && !teams.length" class="side-empty">暂无球队数据</p>
          </div>
        </section>

        <section class="side-card">
          <div class="side-head">
            <h2>热门推荐</h2>
            <router-link to="/portal/news" class="side-more">更多 →</router-link>
          </div>
          <div v-loading="newsLoading" class="hot-list">
            <button
              v-for="(news, index) in hotNews"
              :key="news.link || index"
              class="hot-item"
              @click="$emit('openNews', news)"
            >
              <span class="hot-index" :class="{ top: index < 3 }">{{ index + 1 }}</span>
              <span class="hot-body">
                <span class="hot-title">{{ news.title }}</span>
                <span class="hot-time">{{ newsTime(news.published) }}</span>
              </span>
            </button>
            <p v-if="!newsLoading && !hotNews.length" class="side-empty">暂无推荐内容</p>
          </div>
        </section>
      </aside>
</template>

<script setup lang="ts">
import { formatMonthDay as newsTime } from "@/utils/format";

interface PortalTeam {
  teamId: number;
  name: string;
  nbaDotComTeamId?: number;
}

interface HotNews {
  title?: string;
  link?: string;
  published?: string;
  [key: string]: unknown;
}

const props = defineProps<{
  isClientLoggedIn: boolean;
  myCommunityIds: number[];
  followingTotal: number;
  followersCount: number;
  teams: PortalTeam[];
  teamsLoading: boolean;
  activeCommunity: PortalTeam | null;
  communityUpdating: number | null;
  hotNews: HotNews[];
  newsLoading: boolean;
  teamLogo: (team: PortalTeam) => string;
  isActiveCommunity: (teamId: number | string) => boolean;
  isCommunityJoined: (teamId: number | string) => boolean;
}>();

const emit = defineEmits<{
  exitCommunity: [];
  openCommunity: [team: PortalTeam];
  toggleCommunity: [team: PortalTeam];
  imgError: [event: Event];
  openNews: [news: HotNews];
}>();
</script>

<style scoped src="./MomentLeftRail.css"></style>

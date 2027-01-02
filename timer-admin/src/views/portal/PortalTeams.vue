<template>
  <div class="portal-teams">
    <!-- 页面头 -->
    <div class="page-header">
      <div>
        <h1 class="page-title">球队</h1>
        <p class="page-sub">NBA 联盟 30 支球队，加入社区参与讨论，查看详情需登录</p>
      </div>
      <div class="conf-filter">
        <button
          v-for="opt in confOptions"
          :key="opt.value"
          class="filter-btn"
          :class="{ active: confFilter === opt.value }"
          @click="confFilter = opt.value"
        >
          {{ opt.label }}
        </button>
      </div>
    </div>

    <!-- 球队卡片网格 -->
    <div v-loading="loading" class="team-grid">
      <div
        v-for="t in filteredTeams"
        :key="t.teamId"
        class="team-card"
        @click="handleCardClick(t)"
      >
        <div class="logo-box">
          <img
            v-if="logoUrl(t)"
            :src="logoUrl(t)"
            :alt="`${t.name} 队标`"
            class="team-logo"
            loading="lazy"
            @error="onImgError"
          />
          <div v-else class="logo-fallback">{{ t.key }}</div>
        </div>
        <div class="team-name">{{ t.name }}</div>
        <div class="team-city">{{ t.city }}</div>
        <div class="team-tags">
          <span class="tag conf">{{ confLabel(t.conference || "") }}</span>
          <span class="tag division">{{ t.division }}</span>
        </div>
        <button
          class="join-btn"
          :class="{ joined: isCommunityJoined(t.teamId) }"
          :disabled="communityUpdating === Number(t.teamId)"
          @click.stop="toggleCommunity(t)"
        >
          {{ isCommunityJoined(t.teamId) ? "已加入社区" : "加入社区" }}
        </button>
      </div>
    </div>

    <el-empty v-if="!loading && !filteredTeams.length" description="暂无球队数据" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import {
  getMySocial,
  joinCommunity,
  leaveCommunity,
} from "@/api/portal";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { useTeams } from "@/composables/portal/useTeams";
import type { SportsTeam } from "@/types/portal/portalSports";

const router = useRouter();
const { isClientLoggedIn, openLoginDialog } = useClientAuth();

const { teams, loadTeams } = useTeams();
const loading = ref(false);
const confFilter = ref("");

const pendingTeamId = ref<number | null>(null);
const myCommunityIds = ref<number[]>([]);
const pendingJoinTeamId = ref<number | null>(null);
const communityUpdating = ref<number | null>(null);

const confOptions = [
  { label: "全部", value: "" },
  { label: "东部", value: "Eastern" },
  { label: "西部", value: "Western" },
];

const confLabel = (conf?: string) => {
  if (conf === "Eastern") return "东部";
  if (conf === "Western") return "西部";
  return conf || "-";
};

const filteredTeams = computed(() =>
  confFilter.value
    ? teams.value.filter((t) => t.conference === confFilter.value)
    : teams.value,
);

/** NBA 官方 CDN 队标 */
const logoUrl = (t: SportsTeam) =>
  t?.nbaDotComTeamId
    ? nbaTeamLogoUrl(t)
    : "";

const fetchTeams = async () => {
  loading.value = true;
  try {
    const list = await loadTeams();
    if (!list.length) {
      ElMessage.error("获取球队列表失败");
      return;
    }
    teams.value = list;
  } catch (error) {
    ElMessage.error("获取球队列表失败");
    console.error(error);
  } finally {
    loading.value = false;
  }
};

/** 打开球队详情页（需登录） */
const goTeamDetail = (teamId: number | string) => {
  router.push({ name: "PortalTeamDetail", params: { teamId: String(teamId) } });
};

/** 卡片点击：详情门控——未登录先提示登录 */
const handleCardClick = (t: SportsTeam) => {
  if (!isClientLoggedIn.value) {
    ElMessage.warning("查看球队详情需要登录");
    pendingTeamId.value = t.teamId;
    openLoginDialog();
    return;
  }
  goTeamDetail(t.teamId);
};

const isCommunityJoined = (teamId: number | string) =>
  myCommunityIds.value.includes(Number(teamId));

const loadMySocial = async () => {
  try {
    const res = await getMySocial();
    if (res.code === 200) {
      myCommunityIds.value = (res.data?.communityTeamIds || []).map(Number);
    }
  } catch (error) {
    console.error("获取我的社区失败:", error);
  }
};

const updateCommunity = async (teamId: number, join: boolean) => {
  if (communityUpdating.value !== null) return;
  communityUpdating.value = teamId;
  try {
    const res = join ? await joinCommunity({ teamId }) : await leaveCommunity({ teamId });
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    myCommunityIds.value = join
      ? Array.from(new Set([...myCommunityIds.value, teamId]))
      : myCommunityIds.value.filter((id) => id !== teamId);
    ElMessage.success(join ? "已加入社区" : "已退出社区");
  } catch (error) {
    console.error("社区操作失败:", error);
    ElMessage.error("操作失败，请稍后重试");
  } finally {
    communityUpdating.value = null;
  }
};

const toggleCommunity = async (t: SportsTeam) => {
  const teamId = Number(t.teamId);
  if (!isClientLoggedIn.value) {
    pendingJoinTeamId.value = teamId;
    ElMessage.warning("加入社区需要登录");
    openLoginDialog();
    return;
  }
  await updateCommunity(teamId, !isCommunityJoined(teamId));
};

// 登录成功后恢复社区状态并自动加入暂存的球队
watch(isClientLoggedIn, async (loggedIn) => {
  if (!loggedIn) {
    myCommunityIds.value = [];
    return;
  }
  await loadMySocial();
  if (pendingJoinTeamId.value !== null) {
    const id = pendingJoinTeamId.value;
    pendingJoinTeamId.value = null;
    if (!isCommunityJoined(id)) {
      await updateCommunity(id, true);
    }
  }
  if (pendingTeamId.value !== null) {
    const id = pendingTeamId.value;
    pendingTeamId.value = null;
    goTeamDetail(id);
  }
});

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(() => {
  fetchTeams();
  if (isClientLoggedIn.value) {
    loadMySocial();
  }
});
</script>

<style scoped src="./PortalTeams.css"></style>

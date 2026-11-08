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
            class="team-logo"
            loading="lazy"
            @error="onImgError"
          />
          <div v-else class="logo-fallback">{{ t.key }}</div>
        </div>
        <div class="team-name">{{ t.name }}</div>
        <div class="team-city">{{ t.city }}</div>
        <div class="team-tags">
          <span class="tag conf">{{ confLabel(t.conference) }}</span>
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
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import {
  getTeamPage,
  getMySocial,
  joinCommunity,
  leaveCommunity,
} from "@/api/portal";
import { useClientAuth } from "@/composables/useClientAuth";

const router = useRouter();
const { isClientLoggedIn, openLoginDialog } = useClientAuth();

const teams = ref<any[]>([]);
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

const confLabel = (conf: string) => {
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
const logoUrl = (t: any) =>
  t?.nbaDotComTeamId
    ? `https://cdn.nba.com/logos/nba/${t.nbaDotComTeamId}/global/L/logo.svg`
    : "";

const fetchTeams = async () => {
  loading.value = true;
  try {
    const res = await getTeamPage({ currentPage: 1, pageSize: 50 });
    if (res.code !== 200) {
      ElMessage.error(res.message || "获取球队列表失败");
      return;
    }
    teams.value = res.data?.teams || [];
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
const handleCardClick = (t: any) => {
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

const toggleCommunity = async (t: any) => {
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

.conf-filter {
  display: flex;
  gap: 8px;
}

.filter-btn {
  padding: 7px 18px;
  border-radius: 20px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: transparent;
  color: #94a3b8;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.filter-btn:hover {
  color: #f1f5f9;
  border-color: rgba(255, 255, 255, 0.3);
}

.filter-btn.active {
  color: #fff;
  background: linear-gradient(135deg, #f97316, #ea580c);
  border-color: transparent;
  font-weight: 600;
}

/* 球队网格 */
.team-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  min-height: 220px;
}

.team-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  padding: 20px 12px 14px;
  text-align: center;
  cursor: pointer;
  transition: all 0.22s ease;
}

.team-card:hover {
  transform: translateY(-4px);
  border-color: rgba(249, 115, 22, 0.5);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.35);
}

.logo-box {
  width: 72px;
  height: 72px;
  margin: 0 auto 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.team-logo {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.logo-fallback {
  font-size: 18px;
  font-weight: 800;
  color: #64748b;
}

.team-name {
  font-size: 15px;
  font-weight: 700;
  color: #f1f5f9;
  margin-bottom: 2px;
}

.team-city {
  font-size: 12px;
  color: #94a3b8;
  margin-bottom: 10px;
}

.team-tags {
  display: flex;
  justify-content: center;
  gap: 6px;
}

.tag {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 10px;
}

.tag.conf {
  color: #fb923c;
  background: rgba(249, 115, 22, 0.12);
}

.tag.division {
  color: #93c5fd;
  background: rgba(59, 130, 246, 0.12);
}

.join-btn {
  width: 100%;
  margin-top: 10px;
  padding: 6px 0;
  border-radius: 16px;
  border: 1px solid rgba(249, 115, 22, 0.45);
  background: rgba(249, 115, 22, 0.08);
  color: #fb923c;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}

.join-btn:hover:not(:disabled) {
  background: rgba(249, 115, 22, 0.18);
}

.join-btn.joined {
  border-color: rgba(255, 255, 255, 0.12);
  background: rgba(255, 255, 255, 0.04);
  color: #94a3b8;
}

.join-btn:disabled {
  opacity: 0.6;
  cursor: default;
}

/* 响应式 */
@media (max-width: 1100px) {
  .team-grid {
    grid-template-columns: repeat(4, 1fr);
  }
}

@media (max-width: 900px) {
  .team-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>

import { onBeforeUnmount, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import {
  getNews,
  getMySocial,
  joinCommunity,
  leaveCommunity,
  followUser,
  unfollowUser,
} from "@/api/portal";
import { useClientAuth } from "./useClientAuth";
import { useTeams } from "./useTeams";
import type { PortalTeam, SocialUser } from "@/types/portal/portalMomentTypes";

export interface HotNewsItem {
  title?: string;
  link?: string;
  published?: string;
  [key: string]: unknown;
}

export function usePortalMomentSocial() {
  const { clientUsername, isClientLoggedIn, openLoginDialog } = useClientAuth();
  const { teams, loadTeams: loadSharedTeams } = useTeams();
  const teamsLoading = ref(false);
  const myCommunityIds = ref<number[]>([]);
  const communityUpdating = ref<number | null>(null);
  const pendingJoinTeamId = ref<number | null>(null);
  const activeCommunity = ref<PortalTeam | null>(null);

  const following = ref<SocialUser[]>([]);
  const followingTotal = ref(0);
  const followersCount = ref(0);
  const socialUpdatingId = ref<string | null>(null);
  const pendingFollowUser = ref<SocialUser | null>(null);

  const hotNews = ref<HotNewsItem[]>([]);
  const newsLoading = ref(false);
  const newsDetailVisible = ref(false);
  const currentNews = ref<HotNewsItem | null>(null);

  async function loadTeams() {
    teamsLoading.value = true;
    try {
      await loadSharedTeams();
    } catch (error) {
      console.error("加载球队社区失败:", error);
    } finally {
      teamsLoading.value = false;
    }
  }

  function isCommunityJoined(teamId: number | string) {
    return myCommunityIds.value.includes(Number(teamId));
  }

  function isFollowing(userId: string) {
    return following.value.some((user) => user.userId === userId);
  }

  function resetSocial() {
    myCommunityIds.value = [];
    following.value = [];
    followingTotal.value = 0;
    followersCount.value = 0;
  }

  async function loadSocial() {
    if (!isClientLoggedIn.value) {
      resetSocial();
      return;
    }
    try {
      const res = await getMySocial();
      if (res.code === 200) {
        myCommunityIds.value = (res.data?.communityTeamIds || []).map(Number);
        following.value = res.data?.following || [];
        followingTotal.value = Number(res.data?.followingTotal ?? following.value.length);
        followersCount.value = Number(res.data?.followersTotal ?? (res.data?.followers || []).length);
      }
    } catch (error) {
      console.error("加载社交数据失败:", error);
    }
  }

  async function updateCommunity(team: PortalTeam, join: boolean) {
    const teamId = Number(team.teamId);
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
      ElMessage.success(join ? `已加入${team.name}社区` : `已退出${team.name}社区`);
    } catch (error) {
      console.error("社区操作失败:", error);
      ElMessage.error("操作失败，请稍后重试");
    } finally {
      communityUpdating.value = null;
    }
  }

  async function toggleCommunity(team: PortalTeam) {
    if (!isClientLoggedIn.value) {
      pendingJoinTeamId.value = Number(team.teamId);
      ElMessage.warning("加入社区需要登录");
      openLoginDialog();
      return;
    }
    await updateCommunity(team, !isCommunityJoined(team.teamId));
  }

  async function joinPendingTeam() {
    const teamId = pendingJoinTeamId.value;
    pendingJoinTeamId.value = null;
    if (teamId === null || isCommunityJoined(teamId)) return;
    const team = teams.value.find((item) => Number(item.teamId) === teamId);
    if (team) {
      await updateCommunity(team, true);
    }
  }

  async function toggleUserFollow(userId: string, userName: string) {
    if (!userId || userId === clientUsername.value) return;
    if (!isClientLoggedIn.value) {
      pendingFollowUser.value = { userId, userName };
      ElMessage.warning("关注用户需要登录");
      openLoginDialog();
      return;
    }
    if (socialUpdatingId.value) return;
    socialUpdatingId.value = userId;
    const currentlyFollowing = isFollowing(userId);
    try {
      const res = currentlyFollowing
        ? await unfollowUser({ targetUserId: userId })
        : await followUser({ targetUserId: userId, targetUserName: userName || userId });
      if (res.code !== 200) {
        ElMessage.error(res.message || "操作失败");
        return;
      }
      following.value = currentlyFollowing
        ? following.value.filter((user) => user.userId !== userId)
        : [{ userId, userName: userName || userId }, ...following.value];
      followingTotal.value = currentlyFollowing
        ? Math.max(0, followingTotal.value - 1)
        : followingTotal.value + 1;
      ElMessage.success(currentlyFollowing ? "已取消关注" : "已关注");
      window.dispatchEvent(new CustomEvent("portal-social-updated"));
    } catch (error) {
      console.error("关注操作失败:", error);
      ElMessage.error("操作失败，请稍后重试");
    } finally {
      socialUpdatingId.value = null;
    }
  }

  async function loadHotNews() {
    newsLoading.value = true;
    try {
      const res = await getNews({ limit: 5 });
      if (res.code === 200) {
        hotNews.value = ((res.data?.news || []) as HotNewsItem[]).slice(0, 5);
      }
    } catch (error) {
      console.error("加载热门推荐失败:", error);
    } finally {
      newsLoading.value = false;
    }
  }

  function openNews(news: HotNewsItem) {
    currentNews.value = news;
    newsDetailVisible.value = true;
  }

  async function refreshSocialCounts() {
    if (!isClientLoggedIn.value || document.visibilityState !== "visible") return;
    try {
      const res = await getMySocial({
        followingPage: 1,
        followingPageSize: 1,
        followerPage: 1,
        followerPageSize: 1,
      });
      if (res.code !== 200) return;
      const data = res.data || {};
      followingTotal.value = Number(data.followingTotal ?? 0);
      followersCount.value = Number(data.followersTotal ?? 0);
    } catch {
      /* 静默 */
    }
  }

  const onSocialVisible = () => {
    if (document.visibilityState === "visible") refreshSocialCounts();
  };

  onMounted(() => {
    loadHotNews();
    loadTeams();
    if (isClientLoggedIn.value) {
      loadSocial();
    }
    document.addEventListener("visibilitychange", onSocialVisible);
    window.addEventListener("focus", refreshSocialCounts);
    window.addEventListener("portal-social-updated", refreshSocialCounts);
  });

  onBeforeUnmount(() => {
    document.removeEventListener("visibilitychange", onSocialVisible);
    window.removeEventListener("focus", refreshSocialCounts);
    window.removeEventListener("portal-social-updated", refreshSocialCounts);
  });

  return {
    teams,
    teamsLoading,
    myCommunityIds,
    communityUpdating,
    pendingJoinTeamId,
    activeCommunity,
    followingTotal,
    followersCount,
    socialUpdatingId,
    pendingFollowUser,
    hotNews,
    newsLoading,
    newsDetailVisible,
    currentNews,
    loadTeams,
    isCommunityJoined,
    isFollowing,
    resetSocial,
    loadSocial,
    toggleCommunity,
    joinPendingTeam,
    toggleUserFollow,
    openNews,
  };
}

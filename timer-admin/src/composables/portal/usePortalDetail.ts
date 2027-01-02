import { ref, watch } from "vue";
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import { useClientAuth } from "@/composables/portal/useClientAuth";

/**
 * 门户详情导航：球员打开统一详情弹窗（需登录），球队跳详情页。
 * 页面里出现球队/球员的位置统一调用 openTeam / openPlayer。
 */
export function usePortalDetail() {
  const router = useRouter();
  const { isClientLoggedIn, openLoginDialog } = useClientAuth();

  const playerVisible = ref(false);
  const activePlayerId = ref<number | null>(null);
  const pendingPlayerId = ref<number | null>(null);

  const openPlayer = (playerId?: number | string | null) => {
    const id = Number(playerId);
    if (!Number.isFinite(id) || id <= 0) return;
    if (!isClientLoggedIn.value) {
      ElMessage.warning("查看球员详情需要登录");
      pendingPlayerId.value = id;
      openLoginDialog();
      return;
    }
    activePlayerId.value = id;
    playerVisible.value = true;
  };

  const openTeam = (teamId?: number | string | null) => {
    const id = Number(teamId);
    if (!Number.isFinite(id) || id <= 0) return;
    router.push({ name: "PortalTeamDetail", params: { teamId: String(id) } });
  };

  watch(isClientLoggedIn, (loggedIn) => {
    if (loggedIn && pendingPlayerId.value) {
      const id = pendingPlayerId.value;
      pendingPlayerId.value = null;
      activePlayerId.value = id;
      playerVisible.value = true;
    }
  });

  return { playerVisible, activePlayerId, openPlayer, openTeam };
}
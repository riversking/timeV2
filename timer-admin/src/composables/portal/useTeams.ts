import { ref } from "vue";
import { getTeamPage } from "@/api/portal";
import type { SportsTeam } from "@/types/portal/portalSports";

/**
 * 球队列表共享缓存：门户各页共用一次拉取结果，并做并发去重。
 * 列表失败不缓存，下一次调用会重试。
 */
const teams = ref<SportsTeam[]>([]);
let loaded = false;
let inflight: Promise<SportsTeam[]> | null = null;

async function loadTeams(): Promise<SportsTeam[]> {
  if (loaded) {
    return teams.value;
  }
  if (inflight) {
    return inflight;
  }
  inflight = getTeamPage({ currentPage: 1, pageSize: 50 })
    .then((res) => {
      if (res.code === 200) {
        teams.value = (res.data?.teams || []) as SportsTeam[];
        loaded = true;
      }
      return teams.value;
    })
    .catch(() => teams.value)
    .finally(() => {
      inflight = null;
    });
  return inflight;
}

export function useTeams() {
  return { teams, loadTeams };
}
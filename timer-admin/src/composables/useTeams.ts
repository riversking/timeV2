import { ref } from "vue";
import { getTeamPage } from "@/api/portal";

/**
 * 球队列表共享缓存：门户各页共用一次拉取结果，并做并发去重。
 * 列表失败不缓存，下一次调用会重试。
 */
const teams = ref<any[]>([]);
let loaded = false;
let inflight: Promise<any[]> | null = null;

async function loadTeams(): Promise<any[]> {
  if (loaded) {
    return teams.value;
  }
  if (inflight) {
    return inflight;
  }
  inflight = getTeamPage({ currentPage: 1, pageSize: 50 })
    .then((res) => {
      if (res.code === 200) {
        teams.value = res.data?.teams || [];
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
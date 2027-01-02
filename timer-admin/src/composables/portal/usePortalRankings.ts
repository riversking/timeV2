import { computed, onMounted, ref } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { ElMessage } from "element-plus";
import { getDailyLeaders, getPlayerStatLeaders, getTeamStandings } from "@/api/portal";
import { useTeams } from "./useTeams";
import type { LeaderTeamRow, RankingRow, StandingRow } from "@/types/portal/portalSports";
import {
  dailyValueOf,
  dailyStatsOf,
  formatGamesBack,
  formatMargin,
  formatPct,
  formatStatValue,
  playerExtraText,
  rankClass,
  statsOf,
  streakClass,
  teamExtraText,
} from "@/utils/portal/portalRankings";

export function usePortalRankings() {
  const mainTabs = [
    { label: "球队排名", value: "team" },
    { label: "球员数据排名", value: "player" },
  ] as const;

  const scopeOptions = [
    { label: "东部", value: "Eastern" },
    { label: "西部", value: "Western" },
    { label: "分区", value: "division" },
  ];

  const divisions = [
    { label: "大西洋", value: "Atlantic" },
    { label: "中部", value: "Central" },
    { label: "东南", value: "Southeast" },
    { label: "西北", value: "Northwest" },
    { label: "太平洋", value: "Pacific" },
    { label: "西南", value: "Southwest" },
  ];

  const scopeTabs = [
    { label: "每日", value: "daily" },
    { label: "赛季", value: "season" },
  ] as const;

  const statTabs = [
    { label: "得分", value: "points" },
    { label: "篮板", value: "rebounds" },
    { label: "助攻", value: "assists" },
    { label: "抢断", value: "steals" },
    { label: "盖帽", value: "blocks" },
    { label: "三分", value: "threePointers" },
    { label: "命中率", value: "fieldGoalPercentage" },
  ];

  const mainTab = ref<"team" | "player">("team");
  const teamScope = ref("Eastern");
  const division = ref("Atlantic");
  const playerScope = ref<"daily" | "season">("daily");
  const statTab = ref("points");

  const standings = ref<StandingRow[]>([]);
  const standingsSeason = ref(0);
  const standingsLoading = ref(false);
  const leadersLoading = ref(false);

  const dailyLeaders = ref<RankingRow[]>([]);
  const dailyTeams = ref<LeaderTeamRow[]>([]);
  const dailyDate = ref("");
  const dailyCache = ref<Record<string, { leaders: RankingRow[]; teams: LeaderTeamRow[]; date: string }>>({});

  const seasonLeaders = ref<RankingRow[]>([]);
  const seasonTeams = ref<LeaderTeamRow[]>([]);
  const playerSeason = ref(0);
  const seasonCache = ref<Record<string, { leaders: RankingRow[]; teams: LeaderTeamRow[]; season: number }>>({});

  let requestSeq = 0;

  const statLabel = computed(
    () => statTabs.find((tab) => tab.value === statTab.value)?.label || "",
  );
  const isDaily = computed(() => playerScope.value === "daily");
  const isPercentage = computed(() => statTab.value === "fieldGoalPercentage");

  const scopeHint = computed(() => {
    if (isPercentage.value) return "投篮命中率 · 前 5";
    return isDaily.value ? "比赛单场数据 · 前 5" : "赛季场均数据 · 前 5";
  });

  const teamScopeHint = computed(() => {
    if (isPercentage.value) return "球队投篮命中率 · 前 5";
    return isDaily.value ? "球队单场数据 · 前 5" : "球队赛季场均数据 · 前 5";
  });

  const featuredValueLabel = computed(() => {
    if (isPercentage.value) return statLabel.value;
    return `${statLabel.value} · ${isDaily.value ? "单场" : "场均"}`;
  });

  const playerSeasonText = computed(() =>
    playerSeason.value
      ? `${playerSeason.value - 1}-${String(playerSeason.value).slice(2)} 赛季`
      : "",
  );

  const playerRows = computed(() => (isDaily.value ? dailyLeaders.value : seasonLeaders.value));
  const leaderTeams = computed(() => (isDaily.value ? dailyTeams.value : seasonTeams.value));
  const featuredPlayer = computed(() => playerRows.value[0]);
  const featuredTeam = computed(() => leaderTeams.value[0]);
  const restPlayers = computed(() => playerRows.value.slice(1, 5));
  const restTeams = computed(() => leaderTeams.value.slice(1, 5));

  const dailyValue = (row: RankingRow) => dailyValueOf(row, statTab.value);
  const playerValue = (row: RankingRow) => (isDaily.value ? dailyValue(row) : row.value || 0);
  const teamValue = (row: LeaderTeamRow) => (isDaily.value ? dailyValue(row) : row.value || 0);
  const formatValue = (value?: number) => formatStatValue(value, isPercentage.value, isDaily.value);
  const dailyStats = (row: RankingRow) => dailyStatsOf(row);
  const playerExtra = (row: RankingRow) => playerExtraText(row, isDaily.value);
  const teamExtra = (row: LeaderTeamRow) => teamExtraText(row, isDaily.value);

  const { loadTeams } = useTeams();
  const teamLogoMap = ref<Record<string, string>>({});
  const teamNameMap = ref<Record<string, string>>({});
  const teamIdMap = ref<Record<string, number>>({});

  const seasonText = computed(() => {
    const s = standingsSeason.value;
    return s ? `${s - 1}-${String(s).slice(2)} 赛季` : "";
  });

  const teamRows = computed(() => {
    if (teamScope.value === "division") {
      return standings.value.filter((t) => t.division === division.value);
    }
    return standings.value.filter((t) => t.conference === teamScope.value);
  });

  const teamRank = (t: StandingRow, idx: number) =>
    teamScope.value === "division" ? t.divisionRank || idx + 1 : t.conferenceRank || idx + 1;

  const teamLogo = (key?: string) => (key ? teamLogoMap.value[key] : "") || "";
  const teamName = (key?: string) => (key ? teamNameMap.value[key] || key : "");

  const fetchStandings = async () => {
    standingsLoading.value = true;
    try {
      const res = await getTeamStandings({});
      if (res.code !== 200) {
        ElMessage.error(res.message || "获取球队排名失败");
        return;
      }
      standings.value = (res.data?.standings || []) as StandingRow[];
      standingsSeason.value = res.data?.season || 0;
    } catch (error) {
      ElMessage.error("获取球队排名失败");
      console.error(error);
    } finally {
      standingsLoading.value = false;
    }
  };

  const applyDaily = (data: { leaders: RankingRow[]; teams: LeaderTeamRow[]; date: string }) => {
    dailyLeaders.value = data.leaders;
    dailyTeams.value = data.teams;
    dailyDate.value = data.date;
  };

  const applySeason = (data: { leaders: RankingRow[]; teams: LeaderTeamRow[]; season: number }) => {
    seasonLeaders.value = data.leaders;
    seasonTeams.value = data.teams;
    playerSeason.value = data.season;
  };

  const fetchDaily = async (statType: string) => {
    const cached = dailyCache.value[statType];
    if (cached) {
      applyDaily(cached);
      return;
    }
    const requestId = ++requestSeq;
    leadersLoading.value = true;
    try {
      const res = await getDailyLeaders({ limit: 5, statType });
      if (requestId !== requestSeq) return;
      if (res.code !== 200) {
        ElMessage.error(res.message || "获取每日数据失败");
        return;
      }
      const data = {
        leaders: (res.data?.leaders || []) as RankingRow[],
        teams: (res.data?.teams || []) as LeaderTeamRow[],
        date: String(res.data?.date || ""),
      };
      dailyCache.value[statType] = data;
      applyDaily(data);
    } catch (error) {
      if (requestId === requestSeq) ElMessage.error("获取每日数据失败");
      console.error(error);
    } finally {
      if (requestId === requestSeq) leadersLoading.value = false;
    }
  };

  const fetchSeason = async (statType: string) => {
    const cached = seasonCache.value[statType];
    if (cached) {
      applySeason(cached);
      return;
    }
    const requestId = ++requestSeq;
    leadersLoading.value = true;
    try {
      const res = await getPlayerStatLeaders({ statType, limit: 5 });
      if (requestId !== requestSeq) return;
      if (res.code !== 200) {
        ElMessage.error(res.message || "获取球员数据排名失败");
        return;
      }
      const data = {
        leaders: (res.data?.leaders || []) as RankingRow[],
        teams: (res.data?.teams || []) as LeaderTeamRow[],
        season: Number(res.data?.season || 0),
      };
      seasonCache.value[statType] = data;
      applySeason(data);
    } catch (error) {
      if (requestId === requestSeq) ElMessage.error("获取球员数据排名失败");
      console.error(error);
    } finally {
      if (requestId === requestSeq) leadersLoading.value = false;
    }
  };

  const loadLeaders = () => {
    if (isDaily.value) {
      fetchDaily(statTab.value);
    } else {
      fetchSeason(statTab.value);
    }
  };

  const switchScope = (scope: "daily" | "season") => {
    if (playerScope.value === scope) return;
    playerScope.value = scope;
    loadLeaders();
  };

  const switchStat = (statType: string) => {
    if (statTab.value === statType) return;
    statTab.value = statType;
    loadLeaders();
  };

  const fetchTeams = async () => {
    try {
      const list = await loadTeams();
      const logos: Record<string, string> = {};
      const names: Record<string, string> = {};
      const ids: Record<string, number> = {};
      for (const t of list) {
        if (!t.key) continue;
        if (t.nbaDotComTeamId) {
          logos[t.key] = nbaTeamLogoUrl(t);
        }
        if (t.name) {
          names[t.key] = t.name;
        }
        if (t.teamId) {
          ids[t.key] = t.teamId;
        }
      }
      teamLogoMap.value = logos;
      teamNameMap.value = names;
      teamIdMap.value = ids;
    } catch (error) {
      console.error("加载球队队标失败:", error);
    }
  };

  onMounted(() => {
    fetchStandings();
    fetchDaily("points");
    fetchTeams();
  });

  return {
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
    standingsSeason,
    standingsLoading,
    leadersLoading,
    dailyLeaders,
    dailyTeams,
    dailyDate,
    seasonLeaders,
    seasonTeams,
    playerSeason,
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
    dailyValue,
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
  };
}

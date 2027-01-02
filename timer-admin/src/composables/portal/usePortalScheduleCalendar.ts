import { computed, ref, watch, type Ref } from "vue";
import { getGameCalendar, getGamePage } from "@/api/portal";
import { WEEKDAYS, dayKey, monthKey } from "@/utils/portal/portalSchedule";
import type { ScheduleGame } from "@/types/portal/portalSports";

export function usePortalScheduleCalendar(options: {
  viewMode: Ref<"list" | "calendar">;
  selectedTeamId: Ref<number | null>;
}) {
  const calendarDate = ref(new Date());
  const calendarMonth = ref("");
  const dayCountMap = ref<Record<string, number>>({});
  const calendarGames = ref<ScheduleGame[]>([]);
  const loadingCalendar = ref(false);
  const loadingDayGames = ref(false);

  const selectedDayText = computed(() => {
    const day = dayKey(calendarDate.value);
    const [y, m, d] = day.split("-").map(Number);
    return `${y}年${m}月${d}日 ${WEEKDAYS[new Date(y, m - 1, d).getDay()]}`;
  });

  /** 日历不做赛季过滤：任何月份的赛程（含往赛季）都能查到 */
  const fetchCalendar = async () => {
    const month = monthKey(calendarDate.value);
    loadingCalendar.value = true;
    try {
      const res = await getGameCalendar({
        season: 0,
        month,
        teamId: options.selectedTeamId.value || 0,
      });
      if (res.code === 200) {
        const map: Record<string, number> = {};
        for (const d of res.data?.days || []) {
          map[d.day] = d.count;
        }
        dayCountMap.value = map;
        calendarMonth.value = month;
      }
    } catch (error) {
      console.error("加载日历失败:", error);
    } finally {
      loadingCalendar.value = false;
    }
  };

  const fetchDayGames = async () => {
    const day = dayKey(calendarDate.value);
    loadingDayGames.value = true;
    try {
      const params: Record<string, unknown> = {
        currentPage: 1,
        pageSize: 50,
        date: day,
      };
      if (options.selectedTeamId.value) {
        params.teamId = options.selectedTeamId.value;
      }
      const res = await getGamePage(params);
      if (res.code === 200) {
        calendarGames.value = (res.data?.games || []) as ScheduleGame[];
      }
    } catch (error) {
      console.error("加载当日比赛失败:", error);
    } finally {
      loadingDayGames.value = false;
    }
  };

  watch(calendarDate, () => {
    if (options.viewMode.value !== "calendar") return;
    if (monthKey(calendarDate.value) !== calendarMonth.value) {
      fetchCalendar();
    }
    fetchDayGames();
  });

  return {
    calendarDate,
    dayCountMap,
    calendarGames,
    loadingCalendar,
    loadingDayGames,
    selectedDayText,
    fetchCalendar,
    fetchDayGames,
  };
}

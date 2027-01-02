import { espnPlayerHeadshotUrl } from "./cdn";
import type { HighlightVideo, PeriodScore, ScheduleGame, TopPlayer } from "@/types/portal/portalSports";
export const WEEKDAYS = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"];

/** 中国观赛日（yyyy-MM-dd）：与后端比赛日口径一致 */
export const chinaToday = () =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai" }).format(new Date());

/** NBA 赛季按结束年份标记（如 2026 年 10 月属于 2027 赛季） */
export const currentSeason = (today: string) => {
  const [y, m] = today.split("-").map(Number);
  return m >= 7 ? y + 1 : y;
};

export const shiftDay = (day: string, delta: number) => {
  const [y, m, d] = day.split("-").map(Number);
  const date = new Date(y, m - 1, d + delta);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(
    date.getDate(),
  ).padStart(2, "0")}`;
};

export const dayLabel = (day: string, today: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) {
    return day || "未知日期";
  }
  const [y, m, d] = day.split("-").map(Number);
  const base = `${y === Number(today.slice(0, 4)) ? "" : `${y}年`}${m}月${d}日 ${
    WEEKDAYS[new Date(y, m - 1, d).getDay()]
  }`;
  if (day === today) {
    return `今天 · ${base}`;
  }
  if (day === shiftDay(today, -1)) {
    return `昨天 · ${base}`;
  }
  if (day === shiftDay(today, 1)) {
    return `明天 · ${base}`;
  }
  return base;
};

export const formatClock = (dt?: string) => {
  if (!dt) return "-";
  const m = dt.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
  return m ? `${m[4]}:${m[5]}` : dt;
};

/** 按（比赛日，开赛时间，id）正序：游标要求比赛日 + id，展示层再按时间细化同日顺序 */
export const sortGames = (list: ScheduleGame[]) =>
  [...list].sort((a, b) => {
    const da = String(a.day || "");
    const db = String(b.day || "");
    if (da !== db) {
      return da < db ? -1 : 1;
    }
    const ta = String(a.dateTime || "");
    const tb = String(b.dateTime || "");
    if (ta !== tb) {
      return ta < tb ? -1 : 1;
    }
    return Number(a.id || 0) - Number(b.id || 0);
  });

export const statusInfo = (
  g: ScheduleGame,
): { text: string; type: "primary" | "warning" | "info" | "success" } => {
  if (g.isClosed) return { text: "已结束", type: "info" };
  if (g.status === "InProgress") return { text: "进行中", type: "warning" };
  if (g.status === "Final") return { text: "已结束", type: "info" };
  return { text: "未开赛", type: "primary" };
};

/** 已结束或进行中的比赛都有比分（未开赛只显示 VS） */
export const hasScore = (g: ScheduleGame) =>
  Boolean(g.isClosed) || g.status === "InProgress" || g.status === "Final";

export const periodLabel = (period: number) => {
  if (!period || period < 1) return "";
  if (period <= 4) return `第${period}节`;
  return period === 5 ? "加时" : `加时${period - 4}`;
};

/** 实时状态文案：优先中场等特殊状态，其次节次+剩余时间 */
export const liveText = (g: ScheduleGame) => {
  if (!g || g.status !== "InProgress") return "";
  const detail = String(g.statusDetail || "");
  if (/halftime/i.test(detail)) return "中场休息";
  const period = Number(g.period || 0);
  const clock = String(g.clock || "");
  if (period > 0) return `${periodLabel(period)}${clock ? ` ${clock}` : ""}`;
  return "进行中";
};

/** 每节比分（详情未同步时为空） */
export const periodsOf = (g?: ScheduleGame): PeriodScore[] => (Array.isArray(g?.periods) ? g.periods! : []);

/** 球队战绩：总战绩 + 本场身份对应的主/客场战绩 */
export const recordText = (g: ScheduleGame, side: "away" | "home") => {
  const record = side === "away" ? g?.awayRecord : g?.homeRecord;
  if (!record) return "";
  const total = `${record.wins ?? 0}-${record.losses ?? 0}`;
  const split =
    side === "away"
      ? `客场 ${record.awayWins ?? 0}-${record.awayLosses ?? 0}`
      : `主场 ${record.homeWins ?? 0}-${record.homeLosses ?? 0}`;
  return `${total} · ${split}`;
};

/** 两队表现最佳球员（后端按得分优先、篮板+助攻次之选出） */
export const topPlayers = (g: ScheduleGame): TopPlayer[] => {
  const players: TopPlayer[] = [];
  if (g?.awayTop) players.push({ ...g.awayTop, team: g.awayTeam, side: "away" });
  if (g?.homeTop) players.push({ ...g.homeTop, team: g.homeTeam, side: "home" });
  return players;
};

export const headshotUrl = (p?: TopPlayer) =>
  p?.headshot ||
  (p?.playerId ? espnPlayerHeadshotUrl(p.playerId) : "");

export const playerShortName = (p?: TopPlayer) => {
  const shortName = String(p?.shortName || "").trim();
  if (shortName) return shortName;
  const parts = String(p?.name || "").trim().split(/\s+/);
  return parts.length > 1 ? `${parts[0][0]}. ${parts[parts.length - 1]}` : String(p?.name || "");
};

export const playerInitial = (p?: TopPlayer) =>
  String(playerShortName(p) || "?").charAt(0).toUpperCase();

export const playerMeta = (p?: TopPlayer) =>
  [p?.jersey ? `#${p.jersey}` : "", p?.team].filter(Boolean).join(" - ");

export const isWinner = (g: ScheduleGame, side: "away" | "home") => {
  if (!hasScore(g)) return false;
  const away = Number(g.awayTeamScore ?? 0);
  const home = Number(g.homeTeamScore ?? 0);
  return side === "away" ? away > home : home > away;
};

/** 首条高光视频（详情同步时写入，卡片做预览+说明） */
export const highlightOf = (g?: ScheduleGame): HighlightVideo | null => {
  const video = g?.highlight;
  return video && video.thumbnail ? video : null;
};

/** 说明文案：与标题重复时用默认文案 */
export const highlightDesc = (g?: ScheduleGame) => {
  const video = highlightOf(g);
  if (!video) return "";
  const desc = String(video.description || "").trim();
  if (!desc || desc === String(video.headline || "").trim()) return "点击播放本场高光";
  return desc;
};

export const monthKey = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;

export const dayKey = (d: Date) =>
  `${monthKey(d)}-${String(d.getDate()).padStart(2, "0")}`;

import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import type { ScheduleGame, SportsTeam, StatLine } from "@/types/portal/portalSports";
export const teamLogo = (t?: SportsTeam | null) =>
  t?.nbaDotComTeamId
    ? nbaTeamLogoUrl(t)
    : "";

export const conferenceLabel = (conf?: string) => {
  if (conf === "Eastern") return "东部";
  if (conf === "Western") return "西部";
  return conf || "-";
};

export const positionLabel = (pos?: string) => {
  const map: Record<string, string> = {
    PG: "控球后卫",
    SG: "得分后卫",
    SF: "小前锋",
    PF: "大前锋",
    C: "中锋",
    G: "后卫",
    F: "前锋",
  };
  return (pos && map[pos]) || pos || "-";
};

export const heightText = (height?: number | string) => {
  const value = Number(height);
  if (!value || value <= 0) return "";
  const inches = value > 100 ? Math.round(value / 2.54) : value;
  return `${Math.floor(inches / 12)}'${inches % 12}"`;
};

export const toFixed = (value: unknown) => Number(value || 0).toFixed(1);

export const statValue = (line: StatLine, mode: "avg" | "total") => {
  if (line.percentage) {
    return `${Number(line.value || 0).toFixed(1)}%`;
  }
  return mode === "total"
    ? Number(line.total || 0).toFixed(0)
    : Number(line.value || 0).toFixed(1);
};

export const statLeagueAvg = (line: StatLine) =>
  line.percentage
    ? `${Number(line.leagueAvg || 0).toFixed(1)}%`
    : Number(line.leagueAvg || 0).toFixed(1);

export const statLeagueMax = (line: StatLine) =>
  line.percentage
    ? `${Number(line.leagueMax || 0).toFixed(1)}%`
    : Number(line.leagueMaxTotal || 0).toFixed(0);

export const barWidth = (line: StatLine, mode: "avg" | "total") => {
  const isTotal = mode === "total" && !line.percentage;
  const raw = isTotal ? Number(line.total || 0) : Number(line.value || 0);
  const max = isTotal ? Number(line.leagueMaxTotal || 0) : Number(line.leagueMax || 0);
  if (!max) return 0;
  return Math.max(3, Math.min(100, (raw / max) * 100));
};

export const leagueMarker = (line: StatLine) => {
  const max = Number(line.leagueMax || 0);
  if (!max) return 0;
  return Math.min(100, Math.max(0, (Number(line.leagueAvg || 0) / max) * 100));
};

export const today = () => {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
};

export const shortDay = (day?: string) => (day ? day.slice(5) : "-");

export const weekday = (day?: string) => {
  if (!day) return "";
  const names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"];
  return names[new Date(`${day}T00:00:00`).getDay()] || "";
};

export const clockText = (g: ScheduleGame) => {
  const dt = g.dateTime || "";
  const m = dt.match(/^\d{4}-\d{2}-\d{2}[T ](\d{2}):(\d{2})/);
  return m ? `${m[1]}:${m[2]}` : "-";
};

export const isHome = (g: ScheduleGame, teamKey: string) => g.homeTeam === teamKey;

export const opponentKey = (g: ScheduleGame, teamKey: string) =>
  isHome(g, teamKey) ? g.awayTeam : g.homeTeam;

export const ourScore = (g: ScheduleGame, teamKey: string) =>
  isHome(g, teamKey) ? g.homeTeamScore : g.awayTeamScore;

export const oppScore = (g: ScheduleGame, teamKey: string) =>
  isHome(g, teamKey) ? g.awayTeamScore : g.homeTeamScore;

export const scoreText = (g: ScheduleGame, teamKey: string) =>
  `${ourScore(g, teamKey) || 0} - ${oppScore(g, teamKey) || 0}`;

export const resultClass = (g: ScheduleGame, teamKey: string) => {
  if (!g.isClosed) return "";
  return (ourScore(g, teamKey) || 0) >= (oppScore(g, teamKey) || 0) ? "win" : "lose";
};

export const statusLabel = (g: ScheduleGame) => {
  if (g.isClosed || g.status === "Final") return "已结束";
  if (g.status === "InProgress") return "进行中";
  if (!g.status || g.status === "Scheduled") return "未开赛";
  return g.status;
};

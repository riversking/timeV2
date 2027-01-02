export interface SportsTeam {
  teamId: number;
  key?: string;
  name: string;
  city?: string;
  conference?: string;
  division?: string;
  nbaDotComTeamId?: number;
  primaryColor?: string;
  [key: string]: unknown;
}

export interface TeamRecord {
  wins?: number;
  losses?: number;
  awayWins?: number;
  awayLosses?: number;
  homeWins?: number;
  homeLosses?: number;
}

export interface PeriodScore {
  period?: number;
  awayScore?: number;
  homeScore?: number;
  [key: string]: unknown;
}

export interface HighlightVideo {
  id?: string | number;
  duration?: number;
  thumbnail?: string;
  headline?: string;
  description?: string;
  mp4?: string;
  webUrl?: string;
  [key: string]: unknown;
}

export interface TopPlayer {
  playerId?: number | string;
  name?: string;
  shortName?: string;
  headshot?: string;
  jersey?: number | string;
  team?: string;
  side?: string;
  points?: number;
  rebounds?: number;
  assists?: number;
  [key: string]: unknown;
}

export interface ScheduleGame {
  gameId?: number | string;
  id?: number | string;
  day?: string;
  dateTime?: string;
  awayTeam?: string;
  homeTeam?: string;
  awayTeamScore?: number | null;
  homeTeamScore?: number | null;
  status?: string;
  statusDetail?: string;
  period?: number;
  clock?: string;
  isClosed?: boolean;
  isLive?: boolean;
  channel?: string;
  periods?: PeriodScore[];
  awayRecord?: TeamRecord | null;
  homeRecord?: TeamRecord | null;
  awayTop?: TopPlayer | null;
  homeTop?: TopPlayer | null;
  highlight?: HighlightVideo | null;
  [key: string]: unknown;
}

export interface StatLine {
  percentage?: boolean;
  value?: number;
  total?: number;
  leagueAvg?: number;
  leagueMax?: number;
  leagueMaxTotal?: number;
  [key: string]: unknown;
}

export interface RankingRow {
  playerId?: number | string;
  name?: string;
  team?: string;
  position?: string;
  games?: number;
  points?: number;
  rebounds?: number;
  assists?: number;
  steals?: number;
  blocks?: number;
  threePointers?: number;
  fieldGoalPercentage?: number;
  value?: number;
  margin?: number;
  photoUrl?: string;
  [key: string]: unknown;
}

export interface StandingRow {
  teamId?: number | string;
  key?: string;
  name?: string;
  city?: string;
  conference?: string;
  division?: string;
  wins?: number;
  losses?: number;
  winPct?: number;
  gamesBack?: number;
  conferenceRank?: number;
  divisionRank?: number;
  lastTenWins?: number;
  lastTenLosses?: number;
  streakDescription?: string;
  pointsPerGameFor?: number;
  pointsPerGameAgainst?: number;
  [key: string]: unknown;
}

export interface LeaderTeamRow {
  team?: string;
  games?: number;
  value?: number;
  points?: number;
  rebounds?: number;
  assists?: number;
  steals?: number;
  blocks?: number;
  threePointers?: number;
  fieldGoalPercentage?: number;
  margin?: number;
  [key: string]: unknown;
}

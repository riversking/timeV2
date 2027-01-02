import type { SportsTeam, StatLine } from "./portalSports";

export interface NewsItem {
  id?: number | string;
  title?: string;
  description?: string;
  content?: string;
  link?: string;
  imageUrl?: string;
  byline?: string;
  published?: string;
  source?: string;
  [key: string]: unknown;
}

export interface PortalPlayer {
  playerId?: number | string;
  id?: number | string;
  firstName?: string;
  lastName?: string;
  team?: string;
  jersey?: number | string;
  photoUrl?: string;
  position?: string;
  positionCategory?: string;
  height?: string | number;
  weight?: string | number;
  birthDate?: string;
  birthCity?: string;
  birthState?: string;
  birthCountry?: string;
  college?: string;
  experience?: number | string;
  salary?: number | string;
  status?: string;
  [key: string]: unknown;
}

export interface PlayerLeagueCompareItem {
  key?: string;
  label?: string;
  rank?: number;
  totalPlayers?: number;
  playerValue?: number;
  leagueAvg?: number;
  leagueMax?: number;
  [key: string]: unknown;
}

export interface PlayerSeasonStat {
  season?: number;
  team?: string;
  games?: number;
  avgPoints?: number;
  avgRebounds?: number;
  avgAssists?: number;
  avgSteals?: number;
  avgBlocks?: number;
  avgThreePointersMade?: number;
  fieldGoalPct?: number;
  leagueCompare?: PlayerLeagueCompareItem[];
  [key: string]: unknown;
}

export interface PlayerHistoryRow {
  season?: number;
  seasonType?: number;
  team?: string;
  avgPoints?: number;
  avgMinutes?: number;
  fieldGoalPct?: number;
  avgFieldGoalsAttempted?: number;
  threePointPct?: number;
  avgThreePointersAttempted?: number;
  freeThrowPct?: number;
  avgFreeThrowsAttempted?: number;
  avgRebounds?: number;
  avgAssists?: number;
  avgSteals?: number;
  avgBlocks?: number;
  avgFouls?: number;
  [key: string]: unknown;
}

export interface PortalSocialUser {
  userId: string;
  userName?: string;
  avatar?: string;
  followed?: boolean;
  [key: string]: unknown;
}

export interface DiscoverUser {
  portalUserId: string;
  username?: string;
  nickname?: string;
  [key: string]: unknown;
}

export interface PortalTeamSummary {
  teamId: number;
  name: string;
  city?: string;
  key?: string;
  [key: string]: unknown;
}

export interface PortalProfileInfo {
  portalUserId?: string;
  username?: string;
  nickname?: string;
  avatar?: string;
  createTime?: string;
  jerseyCustomized?: boolean;
  jerseyNumber?: number | string;
  [key: string]: unknown;
}

export interface PortalSocialState {
  following: PortalSocialUser[];
  followers: PortalSocialUser[];
  followingTotal: number;
  followersTotal: number;
  communityTeamIds?: number[];
  [key: string]: unknown;
}

export interface TeamDetail extends SportsTeam {
  headCoach?: string;
  primaryColor?: string;
  secondaryColor?: string;
}

export interface TeamStatLine extends StatLine {
  key?: string;
  label?: string;
  rank?: number;
}

export interface TeamLeaderPlayer {
  playerId?: number | string;
  rank?: number;
  name?: string;
  photoUrl?: string;
  position?: string;
  games?: number;
  value?: number;
  [key: string]: unknown;
}

export interface TeamLeaderGroup {
  statType: string;
  label: string;
  players: TeamLeaderPlayer[];
  [key: string]: unknown;
}

export interface TeamSeasonStats {
  lines?: TeamStatLine[];
  leaders?: TeamLeaderGroup[];
  [key: string]: unknown;
}

export interface RosterPlayer {
  playerId?: number | string;
  id?: number | string;
  firstName?: string;
  lastName?: string;
  jersey?: number | string;
  photoUrl?: string;
  position?: string;
  height?: number | string;
  weight?: number | string;
  experience?: number | string;
  [key: string]: unknown;
}

export interface Shot {
  made?: boolean;
  x?: number;
  y?: number;
  value?: number;
  type?: string;
  clock?: string;
  text?: string;
  [key: string]: unknown;
}

export interface GameBoxPlayer {
  name?: string;
  played?: boolean;
  starter?: boolean;
  stats?: Array<number | string | null>;
  shots?: Shot[];
  [key: string]: unknown;
}

export interface GameBox {
  team: string;
  columns: string[];
  players: GameBoxPlayer[];
  [key: string]: unknown;
}

export interface SelectedPlayer extends GameBoxPlayer {
  team: string;
  columns: string[];
}

export interface DraftMetadata {
  displayName?: string;
  rounds?: number;
  status?: string;
  updated?: string;
  startDate?: string;
  [key: string]: unknown;
}

export interface DraftPick {
  overall: number;
  round: number;
  traded?: boolean;
  tradeNote?: string;
  status?: string;
  teamId?: string;
  teamAbbr?: string;
  teamName?: string;
  teamLogo?: string;
  athleteId?: string;
  athleteName?: string;
}

export interface DraftRound {
  number: number;
  picks?: DraftPick[];
}

export interface DraftTeam {
  id: string | number;
  name?: string;
  logo?: string;
  record?: string;
  standing?: string;
  pickCount?: number;
}

export interface DraftProspect {
  id?: string | number;
  name?: string;
  position?: string;
  height?: string;
  weight?: string;
}

export interface DraftNews {
  id?: string | number;
  title?: string;
  description?: string;
  image?: string;
  link?: string;
  published?: string;
}

export interface MockPick {
  pick?: number | string;
  teamLogo?: string;
  teamAbbr?: string;
  teamLine?: string;
  player?: string;
  position?: string;
  college?: string;
  blurb?: string;
}

export interface DraftPreviewSource {
  url?: string;
  [key: string]: unknown;
}

export interface DraftSectionLink {
  text?: string;
  url?: string;
}

export interface DraftSectionParagraph {
  label?: string;
  text?: string;
}

export interface DraftSection {
  key?: string;
  title?: string;
  paragraphs?: DraftSectionParagraph[];
  links?: DraftSectionLink[];
}

export interface DraftAthleteDetail {
  headshot?: string;
  name?: string;
  position?: string;
  college?: string;
  collegeLogo?: string;
  height?: string;
  weight?: string;
  overallRank?: number;
  positionRank?: number;
  sections?: DraftSection[];
}

export interface DraftSeasonItem {
  season?: number | string;
  hasData?: boolean;
}

export interface DraftPageData {
  meta?: DraftMetadata;
  season?: number | string;
  rounds?: { rounds?: DraftRound[] };
  teams?: { teams?: DraftTeam[] };
  prospects?: { prospects?: DraftProspect[] };
  news?: { news?: DraftNews[] };
  preview?: { source?: DraftPreviewSource; picks?: MockPick[] };
  [key: string]: unknown;
}

export interface BpiColumn {
  name?: string;
  label?: string;
  displayName?: string;
  description?: string;
}

export interface BpiCategory {
  name: string;
  displayName?: string;
  columns?: BpiColumn[];
}

export interface BpiCategoryValue {
  category?: string;
  totals?: string[];
}

export interface BpiTeam {
  teamId: number | string;
  displayName?: string;
  abbreviation?: string;
  logo?: string;
  categoryValues?: BpiCategoryValue[];
  totals?: string[];
  [key: string]: unknown;
}

export interface TransactionTeamOption {
  id: string | number;
  name?: string;
  abbreviation?: string;
  logo?: string;
  [key: string]: unknown;
}

export interface TransactionItem {
  date?: string;
  teamAbbr?: string;
  teamName?: string;
  logo?: string;
  description?: string;
  [key: string]: unknown;
}

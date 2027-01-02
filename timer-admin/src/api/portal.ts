import clientHttp from "@/services/clientHttp";

const API_PREFIX = "/api/nba-server";
const MOMENT_PREFIX = "/api/moment-server";
const USER_PREFIX = "/api/user-server";

/**
 * 当前门户用户资料（个人主页，需登录）
 */
export async function getPortalProfile() {
  return clientHttp
    .get(`${USER_PREFIX}/portal/me`)
    .then((res) => res.data);
}

/**
 * 发现用户（需登录，排除自己与禁用账号）
 */
export async function discoverPortalUsers(data: {
  currentPage: number;
  pageSize: number;
  keyword?: string;
}) {
  return clientHttp
    .post(`${USER_PREFIX}/portal/discover`, data)
    .then((res) => res.data);
}

/**
 * 选择球衣号码（0-99，需登录）
 */
export async function updatePortalJersey(jerseyNumber: number) {
  return clientHttp
    .post(`${USER_PREFIX}/portal/jersey`, { jerseyNumber })
    .then((res) => res.data);
}

/**
 * 球员分页查询（公开）
 */
export async function getPlayerPage(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/player/getPlayerPage`, data)
    .then((res) => res.data);
}

/**
 * 球队分页查询（公开）
 */
export async function getTeamPage(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/team/getTeamPage`, data)
    .then((res) => res.data);
}

/**
 * 赛程分页查询（公开，支持 season/date/teamId 筛选，按比赛日正序）
 */
export async function getGamePage(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/game/getGamePage`, data)
    .then((res) => res.data);
}

/**
 * 最近的比赛（公开，比赛日不早于当前的最近几场）
 */
export async function getRecentGames() {
  return clientHttp
    .post(`${API_PREFIX}/game/getRecentGames`)
    .then((res) => res.data);
}

/**
 * 比分实时推送流（SSE 长连接，公开；后台发现比分变动主动推送，前台无需轮询）
 */
export function openScoreStream(): EventSource {
  return new EventSource(`${API_PREFIX}/game/scoreStream`);
}

/**
 * 比赛日历（公开，按月汇总每天场次，支持 season/teamId 筛选）
 */
export async function getGameCalendar(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/game/getGameCalendar`, data)
    .then((res) => res.data);
}

/**
 * 比赛详情（公开，含每节比分与双方球员数据，实时取数据源）
 */
export async function getGameDetail(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/game/getGameDetail`, data)
    .then((res) => res.data);
}

/**
 * 球队排名（公开，东西部与分区名次由服务端按胜率计算）
 */
export async function getTeamStandings(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/ranking/getTeamStandings`, data)
    .then((res) => res.data);
}

/**
 * 球员数据排名（公开，value 为场均数值，命中率为百分比）
 */
export async function getPlayerStatLeaders(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/ranking/getPlayerStatLeaders`, data)
    .then((res) => res.data);
}

/**
 * 每日最佳（公开，指定比赛日单场数据榜，date 缺省取最近一个有完赛的比赛日）
 */
export async function getDailyLeaders(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/ranking/getDailyLeaders`, data)
    .then((res) => res.data);
}

/**
 * NBA 新闻资讯（公开，含配图）
 */
export async function getNews(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/news/getNews`, data)
    .then((res) => res.data);
}

/**
 * NBA 新闻详情（公开，返回清洗后的正文 HTML）
 */
export async function getNewsDetail(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/news/getNewsDetail`, data)
    .then((res) => res.data);
}

/**
 * ESPN 交易流水（分页，实时拉取）
 */
export async function getEspnTransactions(data: {
  currentPage?: number;
  pageSize?: number;
  teamId?: string | number;
}) {
  return clientHttp
    .post(`${API_PREFIX}/transaction/getEspnTransactionPage`, data || {})
    .then((res) => res.data);
}

/**
 * ESPN 球队筛选项（交易页下拉）
 */
export async function getEspnTransactionTeams() {
  return clientHttp
    .post(`${API_PREFIX}/transaction/getEspnTeams`, {})
    .then((res) => res.data);
}

/**
 * ESPN BPI：bpi / projections / playoffs 三个维度
 */
export async function getBpi() {
  return clientHttp
    .post(`${API_PREFIX}/bpi/getBpi`, {})
    .then((res) => res.data);
}

/**
 * 选秀页数据（读库优先，缺失时服务端回源 ESPN）
 */
export async function getDraftPage(season?: number) {
  return clientHttp
    .post(`${API_PREFIX}/draft/getDraftPage`, season ? { season } : {}, { timeout: 120000 })
    .then((res) => res.data);
}

/**
 * 可选选秀届次（含是否已入库）
 */
export async function getDraftSeasons() {
  return clientHttp
    .post(`${API_PREFIX}/draft/getDraftSeasons`, {}, { timeout: 30000 })
    .then((res) => res.data);
}

/**
 * 选秀球员资料（点击轮次签位展开，服务端回源 ESPN）
 */
export async function getDraftAthlete(season: number | null, athleteId: string) {
  return clientHttp
    .post(`${API_PREFIX}/draft/getDraftAthlete`, { season, athleteId }, { timeout: 30000 })
    .then((res) => res.data);
}

/**
 * 球员详情（需登录）
 */
export async function getPlayerDetail(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/player/getPlayerDetail`, data)
    .then((res) => res.data);
}

/**
 * 球员单赛季数据（需登录，库内无数据时服务端实时拉取并落库，按赛季倒序）
 */
export async function getPlayerSeasonStats(data: { playerId: number }) {
  return clientHttp
    .post(`${API_PREFIX}/player/getPlayerSeasonStats`, data)
    .then((res) => res.data);
}

/**
 * 球队详情（需登录）
 */
export async function getTeamDetail(data: unknown) {
  return clientHttp
    .post(`${API_PREFIX}/team/getTeamDetail`, data)
    .then((res) => res.data);
}

/**
 * 球队赛季数据（场均/总计 + 联盟排名）
 */
export async function getTeamSeasonStats(data: { teamId: number; season: number }) {
  return clientHttp
    .post(`${API_PREFIX}/team/getTeamSeasonStats`, data)
    .then((res) => res.data);
}

/**
 * 发布动态（需登录，作者身份由网关在报文中注入 loginUser；teamId=0 表示不归属球队社区）
 */
export async function publishMoment(data: {
  content: string;
  images: string[];
  teamId?: number;
}) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/publishMoment`, data)
    .then((res) => res.data);
}

/**
 * 动态分页查询（公开，按 id 倒序；teamId=0 仅主动态，>0 仅该社区文章，两类严格隔离）
 */
export async function getMomentPage(data: {
  currentPage: number;
  pageSize: number;
  userId?: string;
  teamId?: number;
  viewerId?: string;
}) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/getMomentPage`, data)
    .then((res) => res.data);
}

/**
 * 点赞 / 取消点赞（需登录，返回切换后的状态与点赞数）
 */
export async function toggleMomentLike(data: { momentId: number }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/toggleLike`, data)
    .then((res) => res.data);
}

/**
 * 动态详情（公开，含全量图片与分享人）
 */
export async function getMomentDetail(data: { momentId: number; viewerId?: string }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/getMomentDetail`, data)
    .then((res) => res.data);
}

/**
 * 评论分页（公开，按 id 倒序）
 */
export async function getMomentComments(data: {
  momentId: number;
  currentPage: number;
  pageSize: number;
}) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/getCommentPage`, data)
    .then((res) => res.data);
}

/**
 * 发表评论 / 回复评论（需登录，parentId>0 表示回复；返回落库评论与最新评论数）
 */
export async function addMomentComment(data: {
  momentId: number;
  content: string;
  parentId?: number;
}) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/addComment`, data)
    .then((res) => res.data);
}

/**
 * 分享动态（需登录，记录分享人并返回最新分享人数）
 */
export async function recordMomentShare(data: { momentId: number }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/shareMoment`, data)
    .then((res) => res.data);
}

/**
 * 删除动态（需登录，仅能删除本人发布的动态）
 */
export async function deleteMoment(data: { momentId: number }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/deleteMoment`, data)
    .then((res) => res.data);
}

/**
 * 加入球队社区（需登录）
 */
export async function joinCommunity(data: { teamId: number }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/joinCommunity`, data)
    .then((res) => res.data);
}

/**
 * 退出球队社区（需登录）
 */
export async function leaveCommunity(data: { teamId: number }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/leaveCommunity`, data)
    .then((res) => res.data);
}

/**
 * 我的社交数据：加入的社区、我关注的人、我的粉丝（需登录）
 */
export async function getMySocial(params?: {
  followingPage?: number;
  followingPageSize?: number;
  followerPage?: number;
  followerPageSize?: number;
}) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/getMySocial`, params || {})
    .then((res) => res.data);
}

/**
 * 关注用户（需登录）
 */
export async function followUser(data: { targetUserId: string; targetUserName: string }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/followUser`, data)
    .then((res) => res.data);
}

/**
 * 取消关注（需登录）
 */
export async function unfollowUser(data: { targetUserId: string }) {
  return clientHttp
    .post(`${MOMENT_PREFIX}/moment/unfollowUser`, data)
    .then((res) => res.data);
}

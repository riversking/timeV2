export const NBA_CDN_ORIGIN = "https://cdn.nba.com";
export const ESPN_CDN_ORIGIN = "https://a.espncdn.com";

export function nbaTeamLogoUrl(team?: { nbaDotComTeamId?: number | string } | null): string {
  return team?.nbaDotComTeamId
    ? `${NBA_CDN_ORIGIN}/logos/nba/${team.nbaDotComTeamId}/global/L/logo.svg`
    : "";
}

export function espnPlayerHeadshotUrl(playerId: number | string): string {
  return `${ESPN_CDN_ORIGIN}/i/headshots/nba/players/full/${playerId}.png`;
}

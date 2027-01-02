export interface MomentItem {
  id: string | number;
  content: string;
  images?: string[];
  userId: string;
  userName: string;
  createTime: string;
  teamId?: number;
  likeCount?: number;
  commentCount?: number;
  shareCount?: number;
  liked?: boolean;
  status?: string;
  rejectReason?: string;
}

export interface CommentItem {
  id: string | number;
  momentId: string | number;
  userId: string;
  userName: string;
  content: string;
  createTime: string;
  parentId?: number;
  replyToUserId?: string;
  replyToUserName?: string;
  replies?: CommentItem[];
}

export interface MomentShareUser {
  userId: string;
  userName: string;
}

export interface PortalTeam {
  teamId: number;
  name: string;
  nbaDotComTeamId?: number;
}

export interface SocialUser {
  userId: string;
  userName: string;
}

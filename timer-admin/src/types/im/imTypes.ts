export interface Friend {
  requestId: number;
  friendId: string;
  friendName: string;
  friendAvatar?: string;
  status: string;
  remark?: string;
  updateTime?: string;
}

export interface ChatMessage {
  id?: string;
  type: "user" | "ai";
  content: string;
  fromUserId?: string;
}

export interface Group {
  groupId: number;
  groupName: string;
  avatar?: string;
  description?: string;
  announcement?: string;
  maxMembers: number;
  ownerId: string;
  createTime: string;
}

export interface GroupMember {
  id: number;
  groupId: number;
  userId: string;
  username: string;
  avatar?: string;
  role: number;
  nickname?: string;
  joinedAt: string;
}

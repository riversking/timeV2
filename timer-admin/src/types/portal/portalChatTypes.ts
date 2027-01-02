export interface ChatMessage {
  id: string;
  own: boolean;
  content: string;
  fromUserId?: string;
  time?: string;
  timestamp?: number;
}

export interface ActiveChat {
  key: string;
  type: "private" | "group";
  id: string;
  name: string;
  avatar?: string;
}

export interface RecentConversation {
  key: string;
  type: "private" | "group";
  id: string;
  name: string;
  avatar?: string;
  lastMessage: string;
  time: string;
  timestamp: number;
  unread: number;
}

export type ConversationItem =
  | { kind: "sep"; key: string; label: string }
  | { kind: "msg"; key: string; msg: ChatMessage };

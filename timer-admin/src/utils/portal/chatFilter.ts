export type ChatFilter = "all" | "unread" | "read" | "group" | "private";

export interface ChatFilterItem {
  type: "private" | "group";
  name: string;
  lastMessage: string;
  unread: number;
}

export function filterConversations<T extends ChatFilterItem>(
  items: T[],
  filter: ChatFilter,
  keyword: string,
): T[] {
  const q = keyword.trim().toLowerCase();
  return items.filter((conv) => {
    if (filter === "unread" && !conv.unread) return false;
    if (filter === "read" && conv.unread > 0) return false;
    if (filter === "group" && conv.type !== "group") return false;
    if (filter === "private" && conv.type !== "private") return false;
    if (!q) return true;
    return [conv.name, conv.lastMessage].some((text) =>
      String(text || "").toLowerCase().includes(q),
    );
  });
}

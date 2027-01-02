import { describe, expect, it } from "vitest";
import { filterConversations, type ChatFilterItem } from "./chatFilter";

const items: ChatFilterItem[] = [
  { type: "private", name: "Kobe", lastMessage: "hello", unread: 0 },
  { type: "private", name: "LeBron", lastMessage: "trade news", unread: 2 },
  { type: "group", name: "湖人球迷群", lastMessage: "gogogo", unread: 0 },
];

describe("filterConversations", () => {
  it("filters by read state and type", () => {
    expect(filterConversations(items, "unread", "").map((i) => i.name)).toEqual(["LeBron"]);
    expect(filterConversations(items, "read", "").map((i) => i.name)).toEqual(["Kobe", "湖人球迷群"]);
    expect(filterConversations(items, "group", "").map((i) => i.name)).toEqual(["湖人球迷群"]);
    expect(filterConversations(items, "private", "").map((i) => i.name)).toEqual(["Kobe", "LeBron"]);
  });

  it("filters by keyword against name and last message", () => {
    expect(filterConversations(items, "all", "TRADE").map((i) => i.name)).toEqual(["LeBron"]);
    expect(filterConversations(items, "all", "湖人").map((i) => i.name)).toEqual(["湖人球迷群"]);
    expect(filterConversations(items, "all", "none")).toEqual([]);
  });
});

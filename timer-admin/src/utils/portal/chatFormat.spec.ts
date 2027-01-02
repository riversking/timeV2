import { describe, expect, it } from "vitest";
import { avatarClass, initial } from "./chatFormat";

describe("chatFormat", () => {
  it("derives uppercase initial and fallback", () => {
    expect(initial("kobe")).toBe("K");
    expect(initial("  湖人 ")).toBe("湖");
    expect(initial("")).toBe("?");
    expect(initial(undefined)).toBe("?");
  });

  it("assigns deterministic avatar class", () => {
    expect(avatarClass("u1")).toBe(avatarClass("u1"));
    expect(avatarClass("u1")).toMatch(/^a[1-6]$/);
  });
});

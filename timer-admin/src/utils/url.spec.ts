import { describe, expect, it } from "vitest";
import { safeHttpUrl } from "./url";
import { sanitizeHtml } from "./html";

describe("safeHttpUrl", () => {
  it("allows only http/https links", () => {
    expect(safeHttpUrl("https://www.espn.com/nba/story/_/id/1")).toBe(
      "https://www.espn.com/nba/story/_/id/1",
    );
    expect(safeHttpUrl("http://example.com/a")).toBe("http://example.com/a");
    expect(safeHttpUrl("javascript:alert(1)")).toBe("");
    expect(safeHttpUrl("data:text/html,<script>alert(1)</script>")).toBe("");
    expect(safeHttpUrl("")).toBe("");
    expect(safeHttpUrl(null)).toBe("");
  });
});

describe("sanitizeHtml", () => {
  it("strips scripts and event handlers", () => {
    const cleaned = sanitizeHtml(
      '<p onclick="alert(1)">正文</p><script>alert(1)</script><img src="javascript:alert(2)">',
    );
    expect(cleaned).not.toContain("script");
    expect(cleaned).not.toContain("onclick");
    expect(cleaned).not.toContain("javascript:");
  });
});

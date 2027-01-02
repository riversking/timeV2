import { describe, expect, it } from "vitest";
import { hitSourceText, hitSourceType, prettyJson, validateSampleJson } from "./rulePlayground";

describe("rulePlayground", () => {
  it("builds valid sample definition", () => {
    const parsed = JSON.parse(validateSampleJson());
    expect(parsed.key).toBe("leave_gw_demo");
    expect(parsed.nodes.length).toBeGreaterThan(0);
  });

  it("maps hit source and pretty prints JSON", () => {
    expect(hitSourceText("EMBEDDED_RULE")).toBe("内嵌规则命中");
    expect(hitSourceType("DEFAULT_EDGE")).toBe("info");
    expect(prettyJson('{"a":1}')).toContain("\n");
    expect(prettyJson("not json")).toBe("not json");
  });
});

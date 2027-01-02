import { describe, expect, it } from "vitest";
import { approvalResultType, instanceStatusText, riskText, taskStatusType } from "./approvalStatus";

describe("approvalStatus", () => {
  it("maps statuses to text and tag types", () => {
    expect(instanceStatusText("RUNNING")).toBe("运行中");
    expect(approvalResultType("REJECTED")).toBe("danger");
    expect(taskStatusType("PENDING")).toBe("warning");
    expect(riskText("MEDIUM")).toBe("中风险");
  });
});

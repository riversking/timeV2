export interface ApprovalTaskRow {
  taskNo: string;
  taskName: string;
  instanceId: number | string;
  status: string;
  assignee?: string;
  candidateUsers?: string;
  claimedBy?: string;
  claimedTime?: string;
  dueTime?: string;
  priority?: number;
  [key: string]: unknown;
}

export interface ApprovalTrack {
  status: string;
  approveTime?: string;
  taskTime?: string;
  nodeName?: string;
  assignee?: string;
  nextAssignee?: string;
  opinion?: string;
  [key: string]: unknown;
}

export interface FlowInstanceRow {
  id: number;
  instanceNo: string;
  title: string;
  definitionKey?: string;
  definitionVersion?: number;
  status: string;
  initiatorName?: string;
  startTime?: string;
  endTime?: string;
  approvalResult?: string;
  [key: string]: unknown;
}

export interface FlowHistoryRow {
  eventType?: string;
  nodeName?: string;
  taskName?: string;
  operatorName?: string;
  assignee?: string;
  result?: string;
  opinion?: string;
  createTime?: string;
  [key: string]: unknown;
}

export interface FlowDefinitionRow {
  id: number;
  definitionKey: string;
  name: string;
  version: number;
  status: string;
  category?: string;
  description?: string;
  createUser?: string;
  createTime?: string;
  updateTime?: string;
  definitionJson?: string;
  [key: string]: unknown;
}

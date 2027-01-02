import http from "@/services/http";

const API_PREFIX = "/api/im-server";

export async function createTicket() {
  return http
    .post(`${API_PREFIX}/wsTicket/createTicket`, {})
    .then((res) => res.data);
}

export async function getFriendRequestPage(data?: unknown) {
  return http
    .post(`${API_PREFIX}/friend/getFriendRequestPage`, data || {})
    .then((res) => res.data);
}

export async function getFriendPage(data?: unknown) {
  return http
    .post(`${API_PREFIX}/friend/getFriendList`, data || {})
    .then((res) => res.data);
}

export async function getMyGroups(data?: unknown) {
  return http
    .post(`${API_PREFIX}/group/getMyGroups`, data || {})
    .then((res) => res.data);
}

export async function getGroupMembers(data?: unknown) {
  return http
    .post(`${API_PREFIX}/group/getGroupMembers`, data || {})
    .then((res) => res.data);
}

export async function getGroupInfo(data?: unknown) {
  return http
    .post(`${API_PREFIX}/group/getGroupInfo`, data || {})
    .then((res) => res.data);
}

export async function getChatHistory(data: {
  chatType: "private" | "group";
  targetId: string;
  beforeId?: number;
  pageSize?: number;
}) {
  return http
    .post(`${API_PREFIX}/message/getChatHistory`, data)
    .then((res) => res.data);
}

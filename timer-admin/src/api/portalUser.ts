import http from "@/services/http";

const API_PREFIX = "/api/user-server/portal/user";

export async function getPortalUserPage(data: unknown) {
  return http
    .post(`${API_PREFIX}/getPortalUserPage`, data)
    .then((res) => res.data);
}

export async function savePortalUser(data: unknown) {
  return http
    .post(`${API_PREFIX}/savePortalUser`, data)
    .then((res) => res.data);
}

export async function updatePortalUserStatus(data: unknown) {
  return http
    .post(`${API_PREFIX}/updatePortalUserStatus`, data)
    .then((res) => res.data);
}

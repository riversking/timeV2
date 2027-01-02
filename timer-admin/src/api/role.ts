// src/api/role.ts
import http from "@/services/http";

const API_PREFIX = "/api/user-server/role";

export async function getRolePage(data: unknown) {
  return http.post(`${API_PREFIX}/getRolePage`, data).then((res) => res.data);
}

export async function saveRole(data: unknown) {
  return http.post(`${API_PREFIX}/saveRole`, data).then((res) => res.data);
}

export async function getRoleDetail(data: unknown) {
  return http.post(`${API_PREFIX}/getRoleDetail`, data).then((res) => res.data);
}

export async function updateRole(data: unknown) {
  return http.post(`${API_PREFIX}/updateRole`, data).then((res) => res.data);
}

export async function deleteRole(data: unknown) {
  return http.post(`${API_PREFIX}/deleteRole`, data).then((res) => res.data);
}

export async function getRoleUserPage(data: unknown) {
  return http
    .post(`${API_PREFIX}/getRoleUserPage`, data)
    .then((res) => res.data);
}

export async function saveUserRole(data: unknown) {
  return http.post(`${API_PREFIX}/saveUserRole`, data).then((res) => res.data);
}

export async function removeUserRole(data: unknown) {
  return http
    .post(`${API_PREFIX}/removeUserRole`, data)
    .then((res) => res.data);
}

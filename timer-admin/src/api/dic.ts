import http from "@/services/http";

const API_PREFIX = "/api/user-server/dic";

export async function getDicTree(data: unknown) {
  return http.post(`${API_PREFIX}/getDicTree`, data).then((res) => res.data);
}

export async function getDicData(data: unknown) {
  return http.post(`${API_PREFIX}/getDicData`, data).then((res) => res.data);
}

export async function getDicDataDetail(data: unknown) {
  return http
    .post(`${API_PREFIX}/getDicDataDetail`, data)
    .then((res) => res.data);
}

export async function saveDic(data: unknown) {
  return http.post(`${API_PREFIX}/saveDic`, data).then((res) => res.data);
}

export async function updateDic(data: unknown) {
  return http.post(`${API_PREFIX}/updateDic`, data).then((res) => res.data);
}

export async function deleteDic(data: unknown) {
  return http.post(`${API_PREFIX}/deleteDic`, data).then((res) => res.data);
}

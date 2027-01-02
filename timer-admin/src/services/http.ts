import axios from "axios";

const http = axios.create({
  timeout: 10000,
  withCredentials: true,
  headers: {
    "Content-Type": "application/json",
    "X-Requested-With": "XMLHttpRequest",
  },
});

// 响应拦截器：HTTP 401 = 会话彻底失效 → 跳登录
http.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      if (window.location.pathname !== "/login") {
        window.location.href = "/login";
      }
    }
    console.error(
      "API Error:",
      error?.response?.status ?? error?.code ?? "unknown",
      error?.config?.method?.toUpperCase?.(),
      error?.config?.url,
    );
    return Promise.reject(error);
  },
);

export default http;

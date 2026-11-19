import axios from "axios";

// C 端登录态：sessionId 由网关写入 HttpOnly Cookie，前端只保留展示用用户名
const TOKEN_KEY = "nbaClientToken";
const USER_KEY = "nbaClientUser";

// 清理旧版本遗留的 localStorage token（迁移到 HttpOnly Cookie 后不再读取）
localStorage.removeItem(TOKEN_KEY);

export const getClientUser = () => localStorage.getItem(USER_KEY);
export const setClientUser = (username: string) => localStorage.setItem(USER_KEY, username);
export const clearClientAuth = () => {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
};

const clientHttp = axios.create({
  timeout: 15000,
  withCredentials: true,
  headers: {
    "Content-Type": "application/json",
    "X-Requested-With": "XMLHttpRequest",
  },
});

// 401 = C 端会话失效 → 清本地展示状态并广播事件（门户自行处理，不跳后台登录页）
clientHttp.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      clearClientAuth();
      window.dispatchEvent(new CustomEvent("client-unauthorized"));
    }
    return Promise.reject(error);
  },
);

export default clientHttp;
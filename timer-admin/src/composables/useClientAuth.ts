import { ref, computed } from "vue";
import { ElMessage } from "element-plus";
import clientHttp, {
  getClientToken,
  getClientUser,
  setClientToken,
  setClientUser,
  clearClientAuth,
} from "@/services/clientHttp";

const API_PREFIX = "/api/user-server";

// 模块级单例：整个应用共享同一份 C 端登录态
const clientToken = ref<string | null>(getClientToken());
const clientUsername = ref<string | null>(getClientUser());
const loginDialogVisible = ref(false);

const isClientLoggedIn = computed(() => !!clientToken.value);

// clientHttp 401 时广播：清状态并提示（多次并发只合并提示）
window.addEventListener("client-unauthorized", () => {
  if (!clientToken.value) return;
  clientToken.value = null;
  clientUsername.value = null;
  ElMessage({ message: "登录已过期，请重新登录", type: "warning", grouping: true });
});

export function useClientAuth() {
  /** C 端登录：独立用户表与 portal 会话域，与后台管理登录互不影响 */
  const clientLogin = async (username: string, password: string) => {
    const res = await clientHttp
      .post(`${API_PREFIX}/portal/login`, { username, password })
      .then((r) => r.data);
    if (res.code === 200 && res.data?.token) {
      setClientToken(res.data.token);
      setClientUser(username);
      clientToken.value = res.data.token;
      clientUsername.value = username;
      return true;
    }
    throw new Error(res.message || "登录失败");
  };

  /** 获取注册图片验证码 */
  const fetchCaptcha = async (): Promise<{ captchaId: string; imageBase64: string }> => {
    const res = await clientHttp
      .get(`${API_PREFIX}/portal/captcha`)
      .then((r) => r.data);
    if (res.code !== 200 || !res.data?.captchaId) {
      throw new Error(res.message || "获取验证码失败");
    }
    return res.data;
  };

  /** C 端注册：独立用户表，成功即自动登录 */
  const clientRegister = async (
    username: string,
    password: string,
    captchaId: string,
    captchaCode: string,
  ) => {
    const res = await clientHttp
      .post(`${API_PREFIX}/portal/register`, { username, password, captchaId, captchaCode })
      .then((r) => r.data);
    if (res.code === 200 && res.data?.token) {
      setClientToken(res.data.token);
      setClientUser(username);
      clientToken.value = res.data.token;
      clientUsername.value = username;
      return true;
    }
    throw new Error(res.message || "注册失败");
  };

  /** C 端退出：通知网关吊销会话（失败不阻断本地清理），不跳后台登录页 */
  const clientLogout = async () => {
    try {
      await clientHttp.post(`/api/logout`, {});
    } catch {
      // 会话已失效/网络异常时忽略，本地清理继续
    }
    clearClientAuth();
    clientToken.value = null;
    clientUsername.value = null;
  };

  /** 打开登录弹窗（详情门控处调用） */
  const openLoginDialog = () => {
    loginDialogVisible.value = true;
  };

  const closeLoginDialog = () => {
    loginDialogVisible.value = false;
  };

  return {
    clientToken,
    clientUsername,
    isClientLoggedIn,
    loginDialogVisible,
    clientLogin,
    clientRegister,
    fetchCaptcha,
    clientLogout,
    openLoginDialog,
    closeLoginDialog,
  };
}

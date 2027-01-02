<template>
  <el-dialog
    v-model="visible"
    width="420px"
    :show-close="true"
    align-center
    class="client-login-dialog"
    :close-on-click-modal="false"
  >
    <template #header>
      <div class="dialog-title">
        <span class="logo-dot"></span>
        {{ isRegister ? "注册 NBA 数据中心" : "登录 NBA 数据中心" }}
      </div>
    </template>

    <el-form @submit.prevent="handleSubmit" :model="form" label-position="top">
      <el-form-item label="用户名">
        <el-input
          v-model="form.username"
          placeholder="3-32 位，字母开头，可含数字/下划线"
          clearable
          size="large"
        />
      </el-form-item>
      <el-form-item label="密码">
        <el-input
          v-model="form.password"
          type="password"
          placeholder="8-64 位，需包含字母和数字"
          show-password
          size="large"
        />
      </el-form-item>
      <el-form-item v-if="isRegister" label="确认密码">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          placeholder="请再次输入密码"
          show-password
          size="large"
        />
      </el-form-item>
      <el-form-item v-if="isRegister" label="验证码" required>
        <div class="captcha-row">
          <el-input
            v-model="form.captchaCode"
            placeholder="输入图片中的字符"
            maxlength="4"
            clearable
          />
          <img
            v-if="captchaImage"
            :src="captchaImage"
            class="captcha-img"
            title="点击刷新"
            alt="验证码"
            @click="loadCaptcha"
          />
          <div v-else class="captcha-img captcha-placeholder" @click="loadCaptcha">
            点击加载
          </div>
        </div>
      </el-form-item>
      <div v-if="error" class="error-tip">{{ error }}</div>
      <el-button
        type="primary"
        native-type="submit"
        :loading="loading"
        :disabled="!canSubmit"
        size="large"
        class="login-btn"
      >
        {{ loading ? (isRegister ? "注册中..." : "登录中...") : isRegister ? "注 册" : "登 录" }}
      </el-button>
      <div class="switch-line">
        <template v-if="isRegister">
          已有账号？
          <a @click="switchMode('login')">返回登录</a>
        </template>
        <template v-else>
          没有账号？
          <a @click="switchMode('register')">立即注册</a>
        </template>
      </div>
    </el-form>

    <!-- 安全验证：点击登录且账号密码已填写后弹出 -->
    <el-dialog
      v-model="sliderDialogVisible"
      title="安全验证"
      width="360px"
      align-center
      append-to-body
      :close-on-click-modal="false"
      class="slider-verify-dialog"
    >
      <p class="slider-tip">请拖动滑块完成验证，验证通过后将自动登录</p>
      <SliderCaptcha
        ref="sliderRef"
        @success="onSliderSuccess"
        @reset="sliderTicket = ''"
      />
    </el-dialog>
  </el-dialog>
</template>

<script setup lang="ts">
import { asErrorInfo } from "@/utils/error";
import { computed, nextTick, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import SliderCaptcha from "@/components/auth/SliderCaptcha.vue";
import { useClientAuth } from "@/composables/portal/useClientAuth";

const { loginDialogVisible, clientLogin, clientRegister, fetchCaptcha, closeLoginDialog } =
  useClientAuth();

const visible = ref(false);
const mode = ref<"login" | "register">("login");
const isRegister = computed(() => mode.value === "register");

const captchaId = ref("");
const captchaImage = ref("");
const captchaLoading = ref(false);

const sliderRef = ref<InstanceType<typeof SliderCaptcha> | null>(null);
const sliderTicket = ref("");
const sliderDialogVisible = ref(false);

const onSliderSuccess = (ticket: string) => {
  sliderTicket.value = ticket;
  sliderDialogVisible.value = false;
  // 验证通过后直接继续登录，无需再次点击
  doLogin();
};

const refreshSlider = () => {
  sliderTicket.value = "";
  nextTick(() => sliderRef.value?.refresh());
};

const loadCaptcha = async () => {
  if (captchaLoading.value) return;
  captchaLoading.value = true;
  try {
    const data = await fetchCaptcha();
    captchaId.value = data.captchaId;
    captchaImage.value = `data:image/png;base64,${data.imageBase64}`;
  } catch (err) {
    captchaId.value = "";
    captchaImage.value = "";
    error.value = asErrorInfo(err).message || "获取验证码失败";
  } finally {
    captchaLoading.value = false;
  }
};

// 与全局登录弹窗状态双向同步
watch(loginDialogVisible, (val) => {
  visible.value = val;
  if (val) {
    error.value = null;
    mode.value = "login";
    form.value.confirmPassword = "";
    form.value.captchaCode = "";
    captchaId.value = "";
    captchaImage.value = "";
    sliderTicket.value = "";
    sliderDialogVisible.value = false;
    refreshSlider();
  }
});
watch(visible, (val) => {
  if (!val) {
    sliderDialogVisible.value = false;
  }
  if (!val && loginDialogVisible.value) {
    closeLoginDialog();
  }
});

const form = ref({ username: "", password: "", confirmPassword: "", captchaCode: "" });
const loading = ref(false);
const error = ref<string | null>(null);

const canSubmit = computed(() => {
  if (!form.value.username || !form.value.password) {
    return false;
  }
  if (!isRegister.value) {
    return true;
  }
  return !!form.value.confirmPassword && !!form.value.captchaCode;
});

const switchMode = (next: "login" | "register") => {
  mode.value = next;
  error.value = null;
  form.value.confirmPassword = "";
  form.value.captchaCode = "";
  sliderTicket.value = "";
  sliderDialogVisible.value = false;
  if (next === "register") {
    loadCaptcha();
  } else {
    refreshSlider();
  }
};

/** 打开安全验证弹窗时刷新挑战，避免使用过期题目 */
const openSliderVerify = () => {
  sliderTicket.value = "";
  sliderDialogVisible.value = true;
  nextTick(() => sliderRef.value?.refresh());
};

const doLogin = async () => {
  error.value = null;
  loading.value = true;
  try {
    await clientLogin(form.value.username, form.value.password, sliderTicket.value);
    ElMessage.success("登录成功！");
    closeLoginDialog();
    form.value.password = "";
    sliderTicket.value = "";
  } catch (err) {
    // 登录票据一次性消费，失败后需重新滑块验证
    sliderTicket.value = "";
    refreshSlider();
    const info = asErrorInfo(err);
    if (info.response?.status === 401 || info.response?.status === 400) {
      error.value = "用户名或密码错误";
    } else if (info.message && !info.response) {
      error.value = info.message;
    } else {
      error.value = "网络异常，请稍后再试";
    }
  } finally {
    loading.value = false;
  }
};

const doRegister = async () => {
  error.value = null;
  if (form.value.password !== form.value.confirmPassword) {
    error.value = "两次输入的密码不一致";
    return;
  }
  if (!captchaId.value || !form.value.captchaCode) {
    error.value = "请先获取并输入图片验证码";
    return;
  }
  loading.value = true;
  try {
    await clientRegister(
      form.value.username,
      form.value.password,
      captchaId.value,
      form.value.captchaCode,
    );
    ElMessage.success("注册成功，已自动登录！");
    closeLoginDialog();
    form.value.password = "";
    form.value.confirmPassword = "";
    form.value.captchaCode = "";
  } catch (err) {
    // 验证码一次性消费，失败后刷新
    form.value.captchaCode = "";
    loadCaptcha();
    const info = asErrorInfo(err);
    if (info.response?.status === 401 || info.response?.status === 400) {
      error.value = "用户名或密码错误";
    } else if (info.message && !info.response) {
      error.value = info.message;
    } else {
      error.value = "网络异常，请稍后再试";
    }
  } finally {
    loading.value = false;
  }
};

const handleSubmit = () => {
  if (isRegister.value) {
    return doRegister();
  }
  error.value = null;
  if (!form.value.username || !form.value.password) {
    error.value = "请输入用户名和密码";
    return;
  }
  // 账号密码填写完成后再弹出安全验证
  if (!sliderTicket.value) {
    openSliderVerify();
    return;
  }
  return doLogin();
};
</script>

<style scoped>
.dialog-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 700;
  color: #1e293b;
}

.logo-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--portal-brand-strong), #ea580c);
  box-shadow: 0 0 8px rgba(249, 115, 22, 0.7);
}

.error-tip {
  margin: -8px 0 12px;
  color: #f56c6c;
  font-size: 13px;
}

.slider-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--portal-text-muted);
}

.login-btn {
  width: 100%;
  margin-top: 4px;
  background: linear-gradient(135deg, var(--portal-brand-strong), #ea580c);
  border: none;
  font-weight: 600;
  letter-spacing: 4px;
}

.login-btn:hover,
.login-btn:focus {
  background: linear-gradient(135deg, var(--portal-brand), var(--portal-brand-strong));
}

.switch-line {
  margin-top: 14px;
  text-align: center;
  font-size: 13px;
  color: var(--portal-text-muted);
}

.switch-line a {
  color: #ea580c;
  cursor: pointer;
  font-weight: 600;
}

.captcha-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.captcha-img {
  height: 38px;
  width: 112px;
  border-radius: 6px;
  border: 1px solid #dcdfe6;
  cursor: pointer;
  object-fit: cover;
  flex-shrink: 0;
}

.captcha-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--portal-text-secondary);
  background: #f5f7fa;
}
</style>
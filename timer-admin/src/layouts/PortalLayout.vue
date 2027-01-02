<template>
  <div class="portal-layout">
    <!-- 顶部导航 -->
    <header class="portal-header">
      <div class="header-inner">
        <router-link to="/portal" class="brand">
          <span class="brand-logo" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
              <circle cx="12" cy="12" r="9" />
              <path d="M3.5 12h17M12 3.5c3.2 2.4 3.2 14.6 0 17M12 3.5c-3.2 2.4-3.2 14.6 0 17" />
              <path d="M5.6 5.7c3.8 3.4 9 3.4 12.8 0M5.6 18.3c3.8-3.4 9-3.4 12.8 0" />
            </svg>
          </span>
          <span class="brand-name">NBA 数据中心</span>
        </router-link>

        <nav class="nav-menu">
          <router-link
            v-for="item in navItems"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ active: isActive(item.path) }"
          >
            {{ item.label }}
          </router-link>
        </nav>

        <div class="header-right">
          <!-- 未登录：默认头像入口（点击弹登录框），替代原“登录”文字按钮 -->
          <button
            v-if="!isClientLoggedIn"
            type="button"
            class="avatar-entry"
            title="登录"
            aria-label="登录"
            @click="openLoginDialog"
          >
            <el-icon :size="18"><User /></el-icon>
          </button>
          <div v-else class="user-area">
            <button type="button" class="user-chip" title="我的主页" @click="goProfile">
              <span class="avatar">{{ (clientUsername || "U").charAt(0).toUpperCase() }}</span>
              {{ clientUsername }}
            </button>
            <el-dropdown trigger="click" @command="handleCommand">
              <button type="button" class="user-more" title="更多" aria-label="更多">
                <el-icon class="arrow"><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">我的主页</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
      </div>
    </header>

    <!-- 内容区 -->
    <main class="portal-main">
      <router-view />
    </main>

    <footer class="portal-footer">
      <span>NBA 数据中心 · 数据来源 ESPN · 仅供学习交流</span>
    </footer>

    <!-- C 端登录弹窗（全局挂载一次） -->
    <ClientLoginDialog />
    <!-- 悬浮 AI 助手（全门户可用，可拖动） -->
    <PortalAiAssistant />
    <!-- 右下角上拉式聊天抽屉（全门户可用） -->
    <PortalChatDrawer />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from "vue";
import { useRouter, useRoute } from "vue-router";
import { ElMessage, ElMessageBox } from "element-plus";
import { ArrowDown, User } from "@element-plus/icons-vue";
import { useClientAuth } from "@/composables/portal/useClientAuth";
import { loadPortalMenus, type PortalMenuItem } from "@/utils/portal/portalMenu";
import ClientLoginDialog from "@/components/auth/ClientLoginDialog.vue";
import PortalAiAssistant from "@/components/portal/PortalAiAssistant.vue";
import PortalChatDrawer from "@/components/portal/PortalChatDrawer.vue";

const router = useRouter();
const route = useRoute();
const { clientUsername, isClientLoggedIn, clientLogout, openLoginDialog } = useClientAuth();

// 导航项来自后台菜单配置（menu_scope=2），接口失败自动回落内置菜单
const navItems = ref<PortalMenuItem[]>([]);

onMounted(async () => {
  navItems.value = await loadPortalMenus();
});

const isActive = (path: string) => {
  if (path === "/portal") {
    return route.path === "/portal";
  }
  return route.path.startsWith(path);
};

const goProfile = () => {
  router.push("/portal/profile");
};

const handleCommand = async (command: string) => {
  if (command === "profile") {
    goProfile();
    return;
  }
  if (command === "logout") {
    try {
      await ElMessageBox.confirm("确定退出登录吗？", "提示", {
        confirmButtonText: "退出",
        cancelButtonText: "取消",
        type: "warning",
      });
    } catch {
      return;
    }
    await clientLogout();
    ElMessage.success("已退出登录");
    // 个人主页依赖登录态，退出后回首页避免停留在空态
    if (route.path === "/portal/profile") {
      router.push("/portal");
    }
  }
};
</script>

<style scoped src="./PortalLayout.css"></style>

<template>
  <el-container
    class="admin-layout"
    style="height: 100vh; background: linear-gradient(135deg, #0f172a, #1e293b)"
  >
    <!-- 顶部头部 - 深蓝色科技感主题 -->
    <el-header
      style="
        background: linear-gradient(135deg, #0f172a, #1e293b);
        color: #e2e8f0;
        display: flex;
        align-items: center;
        padding: 0 20px;
        box-shadow: 0 2px 12px rgba(0, 0, 0, 0.3);
        border-bottom: 1px solid #2d3748;
        position: relative;
        height: 60px;
      "
    >
      <div style="display: flex; align-items: center; flex: 1; min-width: 0">
        <button
          v-if="isMobile"
          type="button"
          class="menu-toggle"
          aria-label="打开菜单"
          :aria-expanded="mobileMenuOpen"
          @click="mobileMenuOpen = !mobileMenuOpen"
        >
          ☰
        </button>
        <el-icon style="font-size: 24px; margin-right: 15px; color: #4cc9f0">
        </el-icon>
        <span
          style="
            font-family: 'Orbitron', 'Arial', sans-serif;
            font-size: 20px;
            font-weight: 700;
            letter-spacing: 1px;
            text-shadow: 0 0 15px rgba(76, 201, 240, 0.7),
              0 0 30px rgba(106, 137, 247, 0.5);
            background: linear-gradient(90deg, #4cc9f0, #6a89f7);
            background-clip: text; /* ✅ 标准属性 (Firefox/Edge/Chrome) */
            color: transparent; /* ✅ 标准属性 (所有浏览器) */
            margin-right: 12px;
            line-height: 36px;
            height: 36px;
          "
          >timer admin</span
        >
      </div>

      <div style="display: flex; align-items: center; gap: 15px">
        <el-tooltip content="搜索" placement="bottom">
          <el-input
            v-model="searchQuery"
            class="admin-search"
            placeholder="搜索..."
            size="small"
            style="width: 200px"
            :suffix-icon="Search"
          />
        </el-tooltip>

        <el-dropdown>
          <span style="cursor: pointer; display: flex; align-items: center">
            <el-avatar
              :size="32"
              src="/avatar-default.svg"
            />
            <span class="username-label" style="margin-left: 8px; color: #e2e8f0">{{ username }}</span>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="showChangePasswordModal = true">修改密码</el-dropdown-item>
              <el-dropdown-item @click="showUserCenter">个人中心</el-dropdown-item>
              <el-dropdown-item>设置</el-dropdown-item>
              <el-dropdown-item divided @click="logout"
                >退出登录</el-dropdown-item
              >
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <!-- 科技感光效 -->
      <div
        style="
          position: absolute;
          top: 0;
          left: 0;
          right: 0;
          height: 2px;
          background: linear-gradient(90deg, #4cc9f0, #6a89f7, #4cc9f0);
          opacity: 0.7;
          box-shadow: 0 0 15px rgba(76, 201, 240, 0.5);
        "
      ></div>
    </el-header>

    <div
      v-if="isMobile && mobileMenuOpen"
      class="admin-aside-mask"
      @click="mobileMenuOpen = false"
    ></div>
    <el-container>
      <!-- 侧边菜单 - 深蓝色科技感主题 -->
      <el-aside
        width="200px"
        class="admin-aside"
        :class="{ 'mobile-open': mobileMenuOpen }"
        style="border-right: 1px solid #2d3748; height: calc(100vh - 60px)"
      >
        <el-menu
          :default-active="route.path"
          class="el-menu-vertical"
          background-color="linear-gradient(135deg, #0f172a, #1e293b)"
          text-color="#e2e8f0"
          active-text-color="#4cc9f0"
          :router="true"
        >
          <template v-for="item in menuList" :key="item.routePath">
            <el-menu-item v-if="!item.children" :index="item.routePath">
              {{ item.menuName }}
            </el-menu-item>
            <el-sub-menu v-else :index="item.routePath">
              <template #title>{{ item.menuName }}</template>
              <el-menu-item
                v-for="child in item.children"
                :key="child.routePath"
                :index="child.routePath"
              >
                {{ child.menuName }}
              </el-menu-item>
            </el-sub-menu>
          </template>
        </el-menu>
      </el-aside>

      <!-- 主内容区域 - 修复撑满问题 -->
      <el-container
        style="
          height: calc(100vh - 60px);
          display: flex;
          flex-direction: column;
        "
      >
        <el-main
          class="admin-main"
          style="
            background: #ffffff;
            color: #333333;
            padding: 20px;
            box-shadow: 0 4px 20px rgba(0, 0, 0, 0.05);
            border-radius: 16px;
            min-height: 100%;
            height: 100%;
            position: relative;
            flex: 1;
          "
        >
          <div
            style="
              position: absolute;
              top: 0;
              left: 0;
              right: 0;
              height: 2px;
              background: linear-gradient(90deg, #4cc9f0, #6a89f7, #4cc9f0);
              opacity: 0.4;
            "
          ></div>

          <!-- 面包屑 -->
          <el-breadcrumb separator="/" style="margin-bottom: 20px">
            <el-breadcrumb-item
              v-for="(crumb, index) in breadcrumbs"
              :key="index"
              :to="crumb.path ? { path: crumb.path } : undefined"
            >
              {{ crumb.title }}
            </el-breadcrumb-item>
          </el-breadcrumb>

          <router-view v-slot="{ Component, route }">
            <!-- 注意  v-if="route.meta.isKeepAlive"放在keep-alive标签上不会生效 -->
            <keep-alive>
              <component
                :is="Component"
                :key="route.name"
                v-if="route.meta.isKeepAlive"
              ></component>
            </keep-alive>
            <component
              :is="Component"
              :key="route.name"
              v-if="!route.meta.isKeepAlive"
            ></component>
          </router-view>
        </el-main>
      </el-container>
    </el-container>
    <ResetPasswordModal
      v-model="showChangePasswordModal"
      @change-success="showChangePasswordModal = false"
    />
  </el-container>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch } from "vue";
import { useRouter, useRoute } from "vue-router";
import { useUserStore } from "@/store/user";
import { Search } from "@element-plus/icons-vue";
import { MenuTreeVO } from "@/proto";
import { getCurrentUser } from "@/api/user";
import ResetPasswordModal from "@/views/users/ResetPasswordModal.vue"; // Import the new component

const router = useRouter();
const route = useRoute();
const userStore = useUserStore();
const menuList = ref<MenuTreeVO[]>([]);
const breadcrumbs = ref<{ title: string; path?: string }[]>([]);
const username = ref("");

// 默认展开所有菜单
const defaultOpeneds = ref<string[]>([]);
const showChangePasswordModal = ref(false); // Add ref for modal visibility
const isMobile = ref(window.innerWidth < 768);
const mobileMenuOpen = ref(false);

const onResize = () => {
  isMobile.value = window.innerWidth < 768;
  if (!isMobile.value) {
    mobileMenuOpen.value = false;
  }
};


// 生成面包屑
const generateBreadcrumbs = (path: string) => {
  breadcrumbs.value = [];

  // 添加首页
  breadcrumbs.value.push({ title: "", path: "/" });

  // 递归获取父级菜单路径
  const buildBreadcrumbTrail = (
    menuItems: MenuTreeVO[],
    targetPath: string,
    trail: MenuTreeVO[] = []
  ): MenuTreeVO[] | null => {
    for (const item of menuItems) {
      const currentTrail = [...trail, item];

      if (item.routePath === targetPath) {
        return currentTrail;
      }

      if (item.children) {
        const result = buildBreadcrumbTrail(
          item.children,
          targetPath,
          currentTrail
        );
        if (result) return result;
      }
    }
    return null;
  };

  const trail = buildBreadcrumbTrail(userStore.menuList, path);

  if (trail) {
    trail.forEach((item) => {
      // 使用 breadcrumbTitle 如果存在，否则使用 menuName
      const title = item.meta?.breadcrumbTitle || item.menuName;
      breadcrumbs.value.push({ title, path: item.routePath });
    });
  } else if (path !== "/") {
    // 如果没找到对应菜单，直接使用路径名作为面包屑
    const pathSegments = path.split("/").filter((segment) => segment);
    let currentPath = "";

    pathSegments.forEach((segment) => {
      currentPath += "/" + segment;
      breadcrumbs.value.push({
        title: "首页",
        path: currentPath,
      });
    });
  }
};

// 监听路由变化生成面包屑
watch(
  () => route.path,
  (newPath) => {
    mobileMenuOpen.value = false;
    generateBreadcrumbs(newPath);
  },
  { immediate: true }
);

// 获取菜单数据后设置默认展开
onMounted(() => {
  if (!userStore.menuList.length) {
    menuList.value = userStore.menuList;
  } else {
    const interval = setInterval(() => {
      if (userStore.menuList.length) {
        menuList.value = userStore.menuList;
        clearInterval(interval);
      }
    }, 100);
  }
  fetchCurrenntUser();
  window.addEventListener("resize", onResize);
  onResize();
});

onBeforeUnmount(() => {
  window.removeEventListener("resize", onResize);
});

const showUserCenter = () => {
  router.push('/users/userCenter');
};
const logout = async () => {
  // 走 store 登出：销毁服务端会话（logoutApi）+ 清理本地 session 并跳转登录
  await userStore.logout();
};

const fetchCurrenntUser = async () => {
  try {
    const res = await getCurrentUser();
    username.value = res.data.username;
  } catch (error) {
    console.error(error);
  }
};

const searchQuery = ref("");
</script>

<style>

/* 深蓝色科技感主题样式 */
.el-header {
  font-size: 16px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.3);
  border-bottom: 1px solid #2d3748;
  height: 60px;
}

.el-aside {
  border-right: 1px solid #2d3748;
  height: calc(100vh - 60px);
  overflow-y: auto;
}

.el-menu {
  border-right: none;
  border-radius: 0;
  overflow-x: hidden;
  overflow-y: auto;
  height: 100%;
}

.el-menu-item {
  height: 44px;
  line-height: 44px;
  padding-left: 32px !important;
  transition: all 0.2s;
  border-radius: 0;
}

.el-sub-menu__title {
  height: 44px;
  line-height: 44px;
  padding-left: 22px !important;
  transition: all 0.2s;
  border-radius: 0;
}

/* 悬停效果 - 科技感渐变 */
.el-menu-item:hover,
.el-sub-menu__title:hover {
  background-color: rgba(76, 201, 240, 0.15) !important;
  color: #4cc9f0 !important;
  box-shadow: 0 0 15px rgba(76, 201, 240, 0.3);
  border-radius: 0;
}

/* 激活项效果 - 科技感强调 */
.el-menu-item.is-active,
.el-sub-menu__title.is-active {
  background-color: rgba(76, 201, 240, 0.25) !important;
  color: #4cc9f0 !important;
  box-shadow: 0 0 20px rgba(76, 201, 240, 0.4);
  border-radius: 0;
}

/* 路由链接样式 */
.el-menu-item a,
.el-sub-menu__title a {
  color: inherit;
  text-decoration: none;
  display: block;
  width: 100%;
  height: 100%;
  padding: 0 18px;
  transition: all 0.2s;
}

/* 科技感光效 - 侧边菜单 */
.el-menu-item::after,
.el-sub-menu__title::after {
  content: "";
  position: absolute;
  width: 3px;
  height: 100%;
  background: linear-gradient(to bottom, #4cc9f0, #6a89f7);
  right: 0;
  top: 0;
  opacity: 0;
  transition: opacity 0.3s;
}

.el-menu-item.is-active::after,
.el-sub-menu__title.is-active::after {
  opacity: 1;
}

/* 悬停光效 */
.el-menu-item:hover::after,
.el-sub-menu__title:hover::after {
  opacity: 0.7;
}

/* 主内容区域 - 修复撑满问题 */
.el-main {
  border-radius: 16px;
  overflow: auto; /* 改为 auto 允许滚动 */
  transition: all 0.3s ease;
  min-height: calc(100vh - 60px);
  height: auto;
  position: relative;
  flex: 1;
  background: #ffffff;
  color: #333333;
  padding: 20px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.05);
}

/* 注意：hover 不能用 transform 位移
   transform 会让 .el-main 成为 fixed 元素的 containing block，
   页内未 teleport 的 el-dialog overlay 会改为以 .el-main 为参照定位；
   鼠标进出触发 hover 切换时，弹窗会在"局部/全屏"之间跳变 */
.el-main:hover {
  box-shadow: 0 12px 30px rgba(0, 0, 0, 0.1);
}

/* 科技感光效 - 主内容区域 */
.el-main::before {
  content: "";
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 1px;
  background: linear-gradient(90deg, #4cc9f0, #6a89f7, #4cc9f0);
  opacity: 0.3;
}

span.timer-admin-text {
  font-family: "Orbitron", "Arial", sans-serif;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 1px;
  text-shadow: 0 0 15px rgba(76, 201, 240, 0.7),
    0 0 30px rgba(106, 137, 247, 0.5);
  background: linear-gradient(90deg, #4cc9f0, #6a89f7);
  background-clip: text;
  color: transparent;
  -webkit-text-fill-color: transparent;
  margin-right: 12px;
  line-height: 36px;
  height: 36px;
}
</style>
<style>
.menu-toggle {
  display: none;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  margin-right: 8px;
  border: 1px solid rgba(148, 163, 184, 0.35);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.06);
  color: #e2e8f0;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
  flex-shrink: 0;
}

.menu-toggle:focus-visible {
  outline: 2px solid #4cc9f0;
  outline-offset: 2px;
}

@media (max-width: 900px) {
  .admin-search {
    width: 140px !important;
  }

  .username-label {
    display: none;
  }
}

@media (max-width: 767px) {
  .menu-toggle {
    display: inline-flex;
  }

  .admin-aside {
    position: fixed !important;
    top: 60px;
    bottom: 0;
    left: 0;
    z-index: 1100;
    height: auto !important;
    background: linear-gradient(135deg, #0f172a, #1e293b);
    transform: translateX(-100%);
    transition: transform 0.2s ease;
  }

  .admin-aside.mobile-open {
    transform: translateX(0);
  }

  .admin-aside-mask {
    position: fixed;
    inset: 60px 0 0;
    z-index: 1050;
    background: rgba(2, 6, 23, 0.55);
  }

  .admin-main {
    padding: 12px !important;
    border-radius: 0 !important;
  }
}
</style>

<style>

@media (max-width: 767px) {
  .admin-main {
    overflow-x: auto;
  }

  .admin-main .el-table {
    min-width: 720px;
  }
}

</style>

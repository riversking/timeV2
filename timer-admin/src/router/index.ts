import { createRouter, createWebHistory, RouteRecordRaw } from "vue-router";
import { useUserStore } from "@/store/user";
import { MenuTreeVO } from "@/proto";
import { loadPortalMenus } from "@/utils/portalMenu";

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: "/login",
      name: "Login",
      component: () => import("@/components/Login.vue"),
    },
    // C 端门户：独立布局，无需登录即可访问（详情门控在页面内处理，登录态与后台管理隔离）
    // 菜单页子路由由 ensurePortalRoutes 按后台菜单配置（menu_scope=2）动态注册；非菜单页（如比赛详情）静态注册
    {
      path: "/portal",
      name: "PortalRoot",
      component: () => import("@/layouts/PortalLayout.vue"),
      children: [
        {
          path: "game/:gameId",
          name: "PortalGameDetail",
          component: () => import("@/views/portal/PortalGameDetail.vue"),
        },
        {
          path: "team/:teamId",
          name: "PortalTeamDetail",
          component: () => import("@/views/portal/PortalTeamDetail.vue"),
        },
        {
          path: "profile",
          name: "PortalProfile",
          component: () => import("@/views/portal/PortalProfile.vue"),
        },
        {
          path: "transactions",
          name: "PortalTransactions",
          component: () => import("@/views/portal/PortalTransactions.vue"),
        },
        {
          path: "bpi",
          name: "PortalBpi",
          component: () => import("@/views/portal/PortalBpi.vue"),
        },
      ],
    },
    {
      path: "/home",
      name: "Home",
      component: () => import("@/views/Home.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/",
      name: "Root",
      component: () => import("@/views/Home.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/users/userCenter",
      name: "UserCenter",
      component: () => import("@/views/users/UserCenter.vue"),
      meta: {
        title: "个人中心",
        hideSidebar: true, // 这个标记告诉Home.vue不显示侧边栏
        hideBreadcrumbs: true, // 可选：也可以隐藏面包屑
      },
    },
    {
      path: "/:dynamicPath(.*)",
      name: "DynamicRouteLoader",
      component: () => import("@/views/404.vue"), // 临时组件，将在路由守卫中被替换
      meta: { requiresAuth: true, isDynamicLoader: true },
    },
  ],
});

export async function setupDynamicRoutes() {
  const userStore = useUserStore();
  if (userStore.menuList.length && userStore.isMenuLoaded) {
    return;
  }
  userStore.setIsMenuLoaded(true);
  try {
    const userStore = useUserStore();
    if (!userStore.isLoggedIn()) {
      return;
    }
    const menuData = await userStore.fetchMenu();
    console.log("Menu Data in setupDynamicRoutes:", menuData);
    if (!Array.isArray(menuData)) {
      return;
    }

    // ✅ 修复: 规范化菜单路径
    const menuItems = menuData
      .map((item: any) => {
        console.log("Normalized Path in setupDynamicRoutes:", item.routePath);
        return {
          ...item,
          routePath:
            item.routePath && item.routePath.startsWith("/")
              ? item.routePath
              : item.routePath
                ? `/${item.routePath}`
                : undefined,
        };
      })
      .filter((item: any) => item.routePath);
    const routes = convertToRoutes(menuItems);
    routes.forEach((route) => {
      router.addRoute(route);
    });
    userStore.setMenuRoutes(menuItems);
  } catch (error) {
    console.error("动态添加路由失败:", error);
  } finally {
    userStore.setIsMenuLoaded(false);
  }
}

function convertToRoutes(menuList: MenuTreeVO[]): RouteRecordRaw[] {
  const modules = import.meta.glob("/src/views/**/*.vue");
  return menuList
    .map((item) => {
      console.log("Normalized Path:", item.component);
      const componentPath = !item.children
        ? () => import(`@/layouts/DefaultLayout.vue`)
        : modules[`/src/views${item.component}.vue`] ||
          (() => import(`@/views/404.vue`));
      console.log("componentPath:", componentPath);

      return {
        path: item.routePath.startsWith("/")
          ? item.routePath
          : `/${item.routePath}`,
        name: item.menuName,
        component: componentPath,
        children: item.children ? convertToRoutes(item.children) : [],
        meta: { keepAlive: true, isKeepAlive: true },
      };
    })
    .filter(Boolean);
}

/** 门户菜单全路径 → 相对 /portal 的子路径；非 /portal 前缀返回 null */
function portalChildPath(fullPath: string): string | null {
  if (fullPath === "/portal") return "";
  if (fullPath.startsWith("/portal/")) return fullPath.slice("/portal/".length);
  return null;
}

let portalRoutesReady = false;

/**
 * 按后台菜单配置注册门户子路由（只执行一次，失败回落内置菜单由 loadPortalMenus 保证）
 * 以后新增门户页面只需在后台配置 menu_scope=2 的菜单，无需改代码
 */
export async function ensurePortalRoutes() {
  if (portalRoutesReady) return;
  portalRoutesReady = true;
  const menus = await loadPortalMenus();
  const modules = import.meta.glob("/src/views/**/*.vue");
  menus.forEach((item) => {
    const childPath = portalChildPath(item.path);
    if (childPath === null) return;
    // 静态路由已覆盖（如比赛详情/交易）时跳过；门户首页是父路由的默认子路由，
    // 不能因父路由本身占用 /portal 而跳过，否则首页空白
    if (childPath !== "" && router.getRoutes().some((route) => route.path === item.path)) {
      return;
    }
    const key = `/src/views${item.component}.vue`;
    const component =
      (item.component && modules[key]) || (() => import("@/views/404.vue"));
    router.addRoute("PortalRoot", {
      path: childPath,
      name: item.path === "/portal" ? "PortalHome" : `Portal${item.path.slice("/portal".length)}`,
      component,
    });
  });
}

const PORTAL_FAVICON = "/nba-favicon.svg";
const DEFAULT_FAVICON = "/vite.svg";

function applyFavicon(path: string) {
  const href = path === "/portal" || path.startsWith("/portal/") ? PORTAL_FAVICON : DEFAULT_FAVICON;
  let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]');
  if (!link) {
    link = document.createElement("link");
    link.rel = "icon";
    document.head.appendChild(link);
  }
  if (link.getAttribute("href") !== href) {
    link.setAttribute("href", href);
  }
}

router.afterEach((to) => {
  applyFavicon(to.path);
});

router.beforeEach(async (to, from, next) => {
  const userStore = useUserStore();

  // C 端门户：公开访问，不做后台登录拦截（列表/新闻/赛程免登录，详情由页面内门控）
  if (to.path === "/portal" || to.path.startsWith("/portal/")) {
    const terminalBefore = to.matched[to.matched.length - 1];
    await ensurePortalRoutes();
    // 首次导航时路由刚注册（或父路由新增了默认子路由）：按新路由表重新解析
    const afterMatched = router.resolve(to.fullPath).matched;
    const terminalAfter = afterMatched[afterMatched.length - 1];
    if (terminalAfter !== terminalBefore) {
      next({ path: to.fullPath, replace: true });
      return;
    }
    next();
    return;
  }

  // 已登录 → 访问 /login 就跳首页
  if (userStore.isLoggedIn() && to.path === "/login") {
    next("/");
    return;
  }

  // 未登录 + 非登录页 → 先尝试通过 cookie 恢复登录态
  if (!userStore.isLoggedIn() && to.path !== "/login") {
    const ok = await userStore.initAuth();
    if (!ok) {
      next("/login");
      return;
    }
  }
  if (
    !userStore.menuList.length &&
    !userStore.isMenuLoaded &&
    to.path !== "/login"
  ) {
    try {
      console.log("用户登录，正在加载菜单...");
      // 菜单加载完成后继续导航
      // 检查当前路由是否已经存在，如果不存在，尝试重新加载菜单
      const routeExists =
        router.hasRoute(to.name as string) ||
        router.getRoutes().some((route) => route.path === to.path);

      if (routeExists && userStore.isLoggedIn() && to.path !== "/login") {
        try {
          const newRouteExists =
            router.hasRoute(to.name as string) ||
            router.getRoutes().some((route) => route.path === to.path);
          if (newRouteExists) {
            await setupDynamicRoutes();
            next(to.fullPath);
          } else {
            console.warn(`路由仍然不存在: ${to.path}`);
            next("/home");
          }
        } catch (error) {
          console.error("重新加载菜单失败:", error);
          next("/login");
          return;
        }
      } else {
        await setupDynamicRoutes();
        next();
      }
      return;
    } catch (error) {
      console.error("路由守卫中加载菜单失败:", error);
      next("/login");
      return;
    }
  }
  next();
});

export default router;

import { nextTick, onBeforeUnmount, onMounted, ref, watch, type Ref } from "vue";
import type { RouteLocationNormalizedLoaded, Router } from "vue-router";

export function usePortalChatWindow(options: {
  route: RouteLocationNormalizedLoaded;
  router: Router;
  isChatPage: Ref<boolean>;
  activeChat: Ref<{ key: string } | null>;
  keyword: Ref<string>;
  drawerRef: Ref<HTMLElement | null>;
  drawerHeight: Ref<number>;
  fullHeight: Ref<number>;
  isOpen: Ref<boolean>;
  showNewChat: Ref<boolean>;
  showCreateGroup: Ref<boolean>;
  contextMenu: Ref<unknown>;
  showEmoji: Ref<boolean>;
  closeNewChatModal: () => void;
  closeCreateGroupModal: () => void;
  closeContextMenu: () => void;
  closeDrawer: () => void;
}) {
  let chatPageOrigin = "/portal";

  const focusChatPage = () => {
    nextTick(() => {
      const target = options.drawerRef.value?.querySelector<HTMLElement>("button, input, select");
      target?.focus();
    });
  };

  const openChatPage = () => {
    if (options.route.path === "/portal/chat") return;
    chatPageOrigin = options.route.fullPath || "/portal";
    options.router.push("/portal/chat").catch(() => undefined);
  };

  const closeChatPage = () => {
    if (options.route.path === "/portal/chat") {
      const target = chatPageOrigin && chatPageOrigin !== "/portal/chat" ? chatPageOrigin : "/portal";
      options.router.push(target).catch(() => undefined);
    } else {
      options.isChatPage.value = false;
    }
  };

  const toggleChatPage = () => {
    if (options.isChatPage.value) {
      closeChatPage();
      return;
    }
    openChatPage();
  };

  watch(
    () => options.route.path,
    (path) => {
      if (path === "/portal/chat") {
        options.isChatPage.value = true;
        options.drawerHeight.value = options.fullHeight.value;
        focusChatPage();
      } else if (options.isChatPage.value) {
        options.isChatPage.value = false;
      }
    },
    { immediate: true },
  );

  const backToList = () => {
    options.activeChat.value = null;
    options.drawerHeight.value = options.fullHeight.value;
    options.keyword.value = "";
  };

  const focusableSelector =
    'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

  const trapFocus = (event: KeyboardEvent) => {
    if (event.key !== "Tab" || !options.isChatPage.value || !options.drawerRef.value) return;
    const nodes = Array.from(
      options.drawerRef.value.querySelectorAll<HTMLElement>(focusableSelector),
    ).filter((el) => el.offsetParent !== null);
    if (!nodes.length) return;
    const first = nodes[0];
    const last = nodes[nodes.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  };

  const onKeydown = (event: KeyboardEvent) => {
    trapFocus(event);
    if (event.key !== "Escape") return;
    if (options.showNewChat.value) {
      options.closeNewChatModal();
      return;
    }
    if (options.showCreateGroup.value) {
      options.closeCreateGroupModal();
      return;
    }
    if (options.contextMenu.value) {
      options.closeContextMenu();
      return;
    }
    if (options.showEmoji.value) {
      options.showEmoji.value = false;
      return;
    }
    if (options.isChatPage.value) {
      closeChatPage();
      return;
    }
    if (options.isOpen.value) options.closeDrawer();
  };

  onMounted(() => {
    window.addEventListener("keydown", onKeydown);
  });

  onBeforeUnmount(() => {
    window.removeEventListener("keydown", onKeydown);
  });

  return { openChatPage, closeChatPage, toggleChatPage, backToList, focusChatPage };
}

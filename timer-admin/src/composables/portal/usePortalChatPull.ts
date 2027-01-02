import { computed, onBeforeUnmount, onMounted, ref, type Ref } from "vue";

export const PULL_HEIGHT = 46;
const PANEL_MAX_HEIGHT = 642;
const CHAT_PANEL_MAX_HEIGHT = 734;
const LIST_WIDTH = 392;
const CHAT_WIDTH = 620;

interface PullOptions {
  activeChat: Ref<{ key: string } | null>;
  isLoggedIn: Ref<boolean>;
  openLoginDialog: () => void;
  onOpen: () => void;
  onClose: () => void;
  onOpened: () => void;
}

export function usePortalChatPull(options: PullOptions) {
  const viewportHeight = ref(window.innerHeight);
  const drawerHeight = ref(PULL_HEIGHT);
  const isDragging = ref(false);
  let dragStartY = 0;
  let dragStartHeight = PULL_HEIGHT;
  let dragMoved = false;

  const fullHeight = computed(() =>
    Math.min(
      PULL_HEIGHT + (options.activeChat.value ? CHAT_PANEL_MAX_HEIGHT : PANEL_MAX_HEIGHT),
      Math.max(240, viewportHeight.value - 40),
    ),
  );
  const drawerWidth = computed(() =>
    Math.min(options.activeChat.value ? CHAT_WIDTH : LIST_WIDTH, window.innerWidth - 24),
  );
  const panelHeight = computed(() => fullHeight.value - PULL_HEIGHT);
  const drawerTranslate = computed(() =>
    Math.max(0, fullHeight.value - drawerHeight.value),
  );
  const isOpen = computed(() => drawerHeight.value > PULL_HEIGHT + 4);

  const detachPointerListeners = () => {
    window.removeEventListener("pointermove", onPullPointerMove);
    window.removeEventListener("pointerup", onPullPointerUp);
    window.removeEventListener("pointercancel", onPullPointerUp);
  };

  const onPullPointerMove = (event: PointerEvent) => {
    if (!isDragging.value) return;
    const delta = dragStartY - event.clientY;
    if (Math.abs(delta) > 8) dragMoved = true;
    drawerHeight.value = Math.max(
      PULL_HEIGHT,
      Math.min(fullHeight.value, dragStartHeight + delta),
    );
  };

  const onPullPointerUp = () => {
    if (!isDragging.value) return;
    isDragging.value = false;
    detachPointerListeners();
    if (!dragMoved) {
      if (isOpen.value) options.onClose();
      else options.onOpen();
      return;
    }
    const range = fullHeight.value - PULL_HEIGHT;
    const shouldOpen = range > 0 && drawerHeight.value - PULL_HEIGHT > range * 0.25;
    if (shouldOpen) {
      drawerHeight.value = fullHeight.value;
      options.onOpened();
    } else {
      drawerHeight.value = PULL_HEIGHT;
    }
  };

  const onPullPointerDown = (event: PointerEvent) => {
    if (event.button !== undefined && event.button !== 0) return;
    if (!options.isLoggedIn.value) {
      options.openLoginDialog();
      return;
    }
    isDragging.value = true;
    dragMoved = false;
    dragStartY = event.clientY;
    dragStartHeight = drawerHeight.value;
    (event.currentTarget as HTMLElement).setPointerCapture?.(event.pointerId);
    window.addEventListener("pointermove", onPullPointerMove);
    window.addEventListener("pointerup", onPullPointerUp);
    window.addEventListener("pointercancel", onPullPointerUp);
  };

  const onResize = () => {
    const opened = isOpen.value;
    viewportHeight.value = window.innerHeight;
    if (!isDragging.value) {
      drawerHeight.value = opened ? fullHeight.value : PULL_HEIGHT;
    }
  };

  onMounted(() => {
    window.addEventListener("resize", onResize);
    onResize();
  });
  onBeforeUnmount(() => {
    window.removeEventListener("resize", onResize);
    detachPointerListeners();
  });

  return {
    fullHeight,
    drawerWidth,
    panelHeight,
    drawerHeight,
    drawerTranslate,
    isOpen,
    isDragging,
    onPullPointerDown,
  };
}

import { onBeforeUnmount, onMounted, reactive, ref } from "vue";

const BUBBLE_SIZE = 56;
const PANEL_WIDTH = 920;
const PANEL_HEIGHT = 680;
const CHAT_DRAWER_SPACE = 428;

export function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), Math.max(min, max));
}

function loadPosition(key: string, fallback: () => { x: number; y: number }) {
  try {
    const raw = localStorage.getItem(key);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (typeof parsed.x === "number" && typeof parsed.y === "number") {
        return {
          x: clamp(parsed.x, 8, window.innerWidth - BUBBLE_SIZE - 8),
          y: clamp(parsed.y, 8, window.innerHeight - BUBBLE_SIZE - 8),
        };
      }
    }
  } catch {
    /* ignore */
  }
  return fallback();
}

function savePosition(key: string, pos: { x: number; y: number }) {
  localStorage.setItem(key, JSON.stringify(pos));
}

function panelWidth() {
  return Math.min(PANEL_WIDTH, window.innerWidth - 16);
}

function panelHeight() {
  return Math.min(PANEL_HEIGHT, window.innerHeight - 24);
}

export function useAssistantDrag(options: { onBubbleClick: () => void }) {
  const sphereRef = ref<HTMLElement | null>(null);
  let sphereTiltX = 0;
  let sphereTiltY = 0;
  let sphereHovering = false;
  let sphereRaf = 0;

  const bubblePos = reactive(loadPosition("ai-bubble-pos", () => ({
    x: Math.max(
      12,
      window.innerWidth - BUBBLE_SIZE - (window.innerWidth >= 860 ? CHAT_DRAWER_SPACE : 24),
    ),
    y: Math.max(12, window.innerHeight - BUBBLE_SIZE - 32),
  })));

  if (
    window.innerWidth >= 860 &&
    bubblePos.x + BUBBLE_SIZE > window.innerWidth - 416 &&
    bubblePos.y + BUBBLE_SIZE > window.innerHeight - 50
  ) {
    bubblePos.x = Math.max(12, window.innerWidth - BUBBLE_SIZE - CHAT_DRAWER_SPACE);
  }

  const panelPos = reactive(loadPosition("ai-panel-pos", () => ({
    x: clamp(bubblePos.x - PANEL_WIDTH + BUBBLE_SIZE, 8, window.innerWidth - PANEL_WIDTH - 8),
    y: Math.max(8, bubblePos.y - PANEL_HEIGHT + BUBBLE_SIZE),
  })));

  function renderSphere() {
    const el = sphereRef.value;
    if (!el) {
      return;
    }
    el.style.transform = `rotateX(${sphereTiltX.toFixed(2)}deg) rotateY(${sphereTiltY.toFixed(2)}deg)`;
  }

  function sphereDecay() {
    if (!sphereHovering) {
      sphereTiltX *= 0.9;
      sphereTiltY *= 0.9;
      if (Math.abs(sphereTiltX) < 0.05 && Math.abs(sphereTiltY) < 0.05) {
        sphereTiltX = 0;
        sphereTiltY = 0;
        renderSphere();
        sphereRaf = 0;
        return;
      }
      renderSphere();
    }
    sphereRaf = requestAnimationFrame(sphereDecay);
  }

  function startSphereLoop() {
    if (!sphereRaf) {
      sphereRaf = requestAnimationFrame(sphereDecay);
    }
  }

  function onBallEnter() {
    sphereHovering = true;
  }

  function onBallMove(e: PointerEvent) {
    if (!sphereHovering) {
      return;
    }
    const el = e.currentTarget as HTMLElement | null;
    if (!el) {
      return;
    }
    const rect = el.getBoundingClientRect();
    const dx = e.clientX - (rect.left + rect.width / 2);
    const dy = e.clientY - (rect.top + rect.height / 2);
    sphereTiltY = clamp(dx * 0.4, -18, 18);
    sphereTiltX = clamp(-dy * 0.4, -18, 18);
    renderSphere();
  }

  function onBallLeave() {
    sphereHovering = false;
    startSphereLoop();
  }

  let dragTarget: "bubble" | "panel" | null = null;
  let dragStartX = 0;
  let dragStartY = 0;
  let dragOriginX = 0;
  let dragOriginY = 0;
  let dragMoved = false;

  function startDrag(event: PointerEvent, target: "bubble" | "panel") {
    if (event.button !== undefined && event.button !== 0) return;
    dragTarget = target;
    dragMoved = false;
    dragStartX = event.clientX;
    dragStartY = event.clientY;
    const pos = target === "bubble" ? bubblePos : panelPos;
    dragOriginX = pos.x;
    dragOriginY = pos.y;
    window.addEventListener("pointermove", onDragMove);
    window.addEventListener("pointerup", onDragEnd);
  }

  function onDragMove(event: PointerEvent) {
    if (!dragTarget) return;
    const dx = event.clientX - dragStartX;
    const dy = event.clientY - dragStartY;
    if (Math.abs(dx) + Math.abs(dy) > 4) dragMoved = true;
    const isBubble = dragTarget === "bubble";
    const pos = isBubble ? bubblePos : panelPos;
    const width = isBubble ? BUBBLE_SIZE : panelWidth();
    const height = isBubble ? BUBBLE_SIZE : panelHeight();
    pos.x = clamp(dragOriginX + dx, 8, window.innerWidth - width - 8);
    pos.y = clamp(dragOriginY + dy, 8, window.innerHeight - height - 8);
  }

  function onDragEnd() {
    if (dragTarget === "bubble") {
      savePosition("ai-bubble-pos", bubblePos);
      if (!dragMoved) options.onBubbleClick();
    } else if (dragTarget === "panel") {
      savePosition("ai-panel-pos", panelPos);
    }
    dragTarget = null;
    window.removeEventListener("pointermove", onDragMove);
    window.removeEventListener("pointerup", onDragEnd);
  }

  function onResize() {
    bubblePos.x = clamp(bubblePos.x, 8, window.innerWidth - BUBBLE_SIZE - 8);
    bubblePos.y = clamp(bubblePos.y, 8, window.innerHeight - BUBBLE_SIZE - 8);
    panelPos.x = clamp(panelPos.x, 8, window.innerWidth - panelWidth() - 8);
    panelPos.y = clamp(panelPos.y, 8, window.innerHeight - panelHeight() - 8);
  }

  onMounted(() => {
    window.addEventListener("resize", onResize);
    onResize();
  });

  onBeforeUnmount(() => {
    window.removeEventListener("resize", onResize);
    if (sphereRaf) cancelAnimationFrame(sphereRaf);
    window.removeEventListener("pointermove", onDragMove);
    window.removeEventListener("pointerup", onDragEnd);
  });

  return {
    bubblePos,
    panelPos,
    sphereRef,
    startDrag,
    onBallEnter,
    onBallMove,
    onBallLeave,
  };
}

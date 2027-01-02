<template>
  <div class="slider-captcha">
    <div class="slider-stage" :style="{ width: `${width}px`, height: `${height}px` }">
      <img
        v-if="background"
        :src="`data:image/png;base64,${background}`"
        class="slider-bg"
        alt=""
        draggable="false"
      />
      <img
        v-if="piece"
        :src="`data:image/png;base64,${piece}`"
        class="slider-piece"
        alt=""
        draggable="false"
        :style="{
          left: `${offset}px`,
          top: `${pieceY}px`,
          width: `${pieceSize}px`,
          height: `${pieceSize}px`,
        }"
      />
      <div v-if="state === 'loading'" class="stage-mask">加载中…</div>
      <div v-else-if="state === 'success'" class="stage-mask success">✓ 验证通过</div>
      <div v-else-if="state === 'fail'" class="stage-mask fail">✕ 验证失败</div>
      <button v-else-if="loadError" type="button" class="stage-mask fail clickable" @click="refresh">
        {{ loadError }}，点击重试
      </button>
    </div>
    <div class="slider-track" :class="{ verified: state === 'success' }">
      <div class="slider-fill" :style="{ width: `${offset + handleSize}px` }"></div>
      <div
        class="slider-handle"
        :class="{ disabled: !draggable, verified: state === 'success' }"
        :style="{ transform: `translateX(${offset}px)` }"
        role="slider"
        tabindex="0"
        aria-label="拖动滑块完成拼图验证"
        :aria-valuemin="0"
        :aria-valuemax="Math.round(maxOffset)"
        :aria-valuenow="Math.round(offset)"
        :aria-disabled="!draggable"
        @pointerdown.prevent="onDown"
        @pointermove.prevent="onMove"
        @pointerup.prevent="onUp"
        @pointercancel.prevent="onUp"
        @keydown="onKeydown"
      >
        {{ handleText }}
      </div>
      <span class="slider-tip">{{ tip }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { asErrorInfo } from "@/utils/error";
import { computed, onMounted, ref } from "vue";
import { useClientAuth } from "@/composables/portal/useClientAuth";

type SliderState = "loading" | "idle" | "verifying" | "success" | "fail";

const emit = defineEmits<{
  (e: "success", ticket: string): void;
  (e: "reset"): void;
}>();

const { fetchSliderCaptcha, verifySliderCaptcha } = useClientAuth();

const handleSize = 44;
const width = ref(320);
const height = ref(160);
const pieceSize = ref(50);
const pieceY = ref(40);
const offset = ref(0);
const captchaId = ref("");
const background = ref("");
const piece = ref("");
const state = ref<SliderState>("idle");
const loadError = ref("");

let dragging = false;
let startX = 0;
let startOffset = 0;

const maxOffset = computed(() => Math.max(0, width.value - pieceSize.value));
const draggable = computed(() => state.value === "idle" && !loadError.value);
const handleText = computed(() => {
  if (state.value === "success") return "✓";
  if (state.value === "verifying") return "…";
  if (state.value === "fail") return "✕";
  return "→";
});
const tip = computed(() => {
  if (state.value === "success") return "验证通过";
  if (state.value === "verifying") return "验证中…";
  if (state.value === "fail") return "验证失败，正在刷新";
  return "向右拖动滑块完成拼图";
});

const clamp = (value: number) => Math.min(Math.max(value, 0), maxOffset.value);

const refresh = async () => {
  if (state.value === "loading") return;
  state.value = "loading";
  loadError.value = "";
  offset.value = 0;
  captchaId.value = "";
  emit("reset");
  try {
    const data = await fetchSliderCaptcha();
    captchaId.value = data.captchaId;
    background.value = data.background;
    piece.value = data.piece;
    pieceY.value = data.pieceY;
    width.value = data.width;
    height.value = data.height;
    pieceSize.value = data.pieceSize;
    state.value = "idle";
  } catch (err) {
    state.value = "idle";
    loadError.value = asErrorInfo(err).message || "加载失败";
  }
};

const onDown = (event: PointerEvent) => {
  if (!draggable.value) return;
  dragging = true;
  startX = event.clientX;
  startOffset = offset.value;
  try {
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
  } catch {
    // 部分环境（合成事件/指针已释放）不支持捕获，不影响拖动逻辑
  }
};

const onMove = (event: PointerEvent) => {
  if (!dragging) return;
  offset.value = clamp(startOffset + event.clientX - startX);
};

const submitVerify = async () => {
  if (!draggable.value) return;
  if (offset.value < 8) {
    offset.value = 0;
    return;
  }
  state.value = "verifying";
  try {
    const ticket = await verifySliderCaptcha(captchaId.value, Math.round(offset.value));
    state.value = "success";
    emit("success", ticket);
  } catch {
    state.value = "fail";
    emit("reset");
    window.setTimeout(refresh, 700);
  }
};

const onUp = async () => {
  if (!dragging) return;
  dragging = false;
  await submitVerify();
};

const onKeydown = (event: KeyboardEvent) => {
  if (!draggable.value) return;
  const step = Math.max(4, Math.round(maxOffset.value / 40));
  switch (event.key) {
    case "ArrowRight":
    case "ArrowUp":
      event.preventDefault();
      offset.value = clamp(offset.value + step);
      break;
    case "ArrowLeft":
    case "ArrowDown":
      event.preventDefault();
      offset.value = clamp(offset.value - step);
      break;
    case "Home":
      event.preventDefault();
      offset.value = 0;
      break;
    case "End":
      event.preventDefault();
      offset.value = maxOffset.value;
      break;
    case "Enter":
    case " ":
      event.preventDefault();
      void submitVerify();
      break;
    default:
      break;
  }
};

onMounted(refresh);

defineExpose({ refresh });
</script>

<style scoped>
.slider-captcha {
  width: 100%;
}

.slider-stage {
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  background: var(--portal-text);
  user-select: none;
}

.slider-bg {
  display: block;
  width: 100%;
  height: 100%;
}

.slider-piece {
  position: absolute;
  filter: drop-shadow(0 2px 6px rgba(15, 23, 42, 0.45));
  transition: none;
}

.stage-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 600;
  color: #fff;
  background: rgba(15, 23, 42, 0.45);
}

.stage-mask.success {
  background: rgba(22, 163, 74, 0.55);
}

.stage-mask.fail {
  background: rgba(220, 38, 38, 0.55);
}

.stage-mask.clickable {
  cursor: pointer;
  width: 100%;
  border: none;
  font: inherit;
}

.slider-handle:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}

.slider-track {
  position: relative;
  height: 44px;
  margin-top: 10px;
  border-radius: 22px;
  background: var(--portal-text);
  border: 1px solid #e2e8f0;
  overflow: hidden;
}

.slider-track.verified {
  border-color: #86efac;
  background: #f0fdf4;
}

.slider-fill {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  max-width: 100%;
  background: linear-gradient(135deg, var(--portal-brand), var(--portal-brand-strong));
  opacity: 0.28;
}

.slider-handle {
  position: absolute;
  left: 0;
  top: 0;
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  background: linear-gradient(135deg, var(--portal-brand), #ea580c);
  box-shadow: 0 2px 8px rgba(234, 88, 12, 0.45);
  cursor: grab;
  touch-action: none;
  z-index: 2;
}

.slider-handle.disabled {
  cursor: not-allowed;
}

.slider-handle.verified {
  background: linear-gradient(135deg, #4ade80, #16a34a);
  box-shadow: 0 2px 8px rgba(22, 163, 74, 0.45);
}

.slider-tip {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: var(--portal-text-secondary);
  pointer-events: none;
}

.slider-track.verified .slider-tip {
  color: #16a34a;
  font-weight: 600;
}
</style>
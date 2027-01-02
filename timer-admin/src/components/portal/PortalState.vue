<template>
  <div class="portal-state" :class="state" role="status">
    <template v-if="state === 'loading'">
      <span class="state-spinner" aria-hidden="true"></span>
      <p>{{ text || "加载中…" }}</p>
    </template>
    <template v-else-if="state === 'error'">
      <p>{{ text || "加载失败，请稍后重试" }}</p>
      <button v-if="retryText !== ''" type="button" class="state-retry" @click="emit('retry')">
        {{ retryText || "重试" }}
      </button>
    </template>
    <el-empty v-else :description="text || '暂无数据'" :image-size="80" />
  </div>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    state: "loading" | "empty" | "error";
    text?: string;
    retryText?: string;
  }>(),
  {
    text: "",
    retryText: "重试",
  },
);

const emit = defineEmits<{
  (e: "retry"): void;
}>();
</script>

<style scoped>
.portal-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 180px;
  padding: 24px 12px;
  color: var(--portal-text-secondary);
  font-size: 13px;
  text-align: center;
}

.portal-state p {
  margin: 0;
}

.portal-state.error {
  color: #fca5a5;
}

.state-spinner {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 2px solid rgba(148, 163, 184, 0.25);
  border-top-color: var(--portal-brand);
  animation: portal-state-spin 0.8s linear infinite;
}

.state-retry {
  padding: 7px 16px;
  border-radius: 8px;
  border: 1px solid rgba(251, 146, 60, 0.45);
  background: rgba(249, 115, 22, 0.12);
  color: var(--portal-brand);
  font: inherit;
  cursor: pointer;
}

.state-retry:hover {
  background: rgba(249, 115, 22, 0.22);
}

.state-retry:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}

@keyframes portal-state-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>

<template>
  <el-config-provider :locale="zhCn">
    <div id="app">
      <router-view />
    </div>
  </el-config-provider>
</template>

<script setup lang="ts">
import zhCn from "element-plus/es/locale/lang/zh-cn";
</script>

<style>
:root {
  --portal-bg: #0f172a;
  --portal-surface: #16233a;
  --portal-surface-soft: rgba(30, 41, 59, 0.75);
  --portal-brand: #fb923c;
  --portal-brand-strong: #f97316;
  --portal-text: #f1f5f9;
  --portal-text-secondary: #94a3b8;
  --portal-text-muted: #94a3b8;
  --portal-border: rgba(255, 255, 255, 0.08);
  --admin-bg: #0f172a;
  --admin-bg-alt: #1e293b;
  --admin-accent: #4cc9f0;
  --admin-accent-alt: #6a89f7;
}

/* 重置默认样式 */
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

html,
body {
  height: 100%;
  min-height: 100vh;
  background-color: #0f172a; /* 设置默认背景色为深蓝 */
}

#app {
  min-height: 100vh;
  height: auto;
  background: linear-gradient(135deg, #0f172a, #1e293b); /* 统一背景 */
}
</style>
import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import Components from "unplugin-vue-components/vite";
import { ElementPlusResolver } from "unplugin-vue-components/resolvers";
import { fileURLToPath, URL } from "node:url";

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue({
      template: {
        compilerOptions: {
          isCustomElement: (tag) => tag.startsWith("em-"),
        },
      },
    }),
    Components({
      resolvers: [ElementPlusResolver({ importStyle: "css" })],
      dts: "src/components.d.ts",
    }),
  ],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  build: {
    chunkSizeWarningLimit: 1200,
    rollupOptions: {
      output: {
        manualChunks: {
          "vue-vendor": ["vue", "vue-router", "pinia"],
        },
      },
    },
  },
  server: {
    host: "0.0.0.0",
    port: 5173,
    proxy: {
      "/api": {
        target: "http://localhost:8006", // 后端地址
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ""), // 去掉前缀
      },
      "/websocket": {
        target: "ws://localhost:8006", // 后端真实 WebSocket 服务地址
        ws: true, // 必须设置为 true
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/websocket/, ""), // 剥离代理标识
      },
    },
  },
});

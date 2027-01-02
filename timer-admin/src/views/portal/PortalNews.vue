<template>
  <div class="portal-news">
    <!-- 页面头 -->
    <div class="page-header">
      <div>
        <h1 class="page-title">资讯中心</h1>
        <p class="page-sub">NBA 最新动态</p>
      </div>
      <span class="source-tag">来源 ESPN</span>
    </div>

    <div class="news-layout">
      <div class="news-main">
        <PortalState
          v-if="loadingNews && !news.length"
          state="loading"
          text="正在加载新闻…"
        />
        <div v-else v-loading="loadingNews" class="news-list">
          <div
            v-for="n in news"
            :key="n.link"
            class="news-item"
            role="button"
            tabindex="0"
            @click="openDetail(n)"
            @keydown.enter.prevent="openDetail(n)"
            @keydown.space.prevent="openDetail(n)"
          >
            <div class="news-thumb">
              <img
                v-if="n.imageUrl"
                :src="n.imageUrl"
                :alt="n.title || '新闻图片'"
              class="thumb-img"
                loading="lazy"
                @error="onImgError"
              />
              <div v-else class="thumb-placeholder">🏀</div>
            </div>
            <div class="news-content">
              <h2 class="news-title">{{ n.title }}</h2>
              <p class="news-desc">{{ n.description }}</p>
              <span class="news-time">{{ formatTime(n.published) }}</span>
            </div>
          </div>
        </div>

        <!-- 滚动到底部自动加载更多 -->
        <div ref="sentinelRef" class="load-sentinel">
          <div v-if="loadingMore" class="load-status">
            <el-icon class="is-loading" :size="16"><Loading /></el-icon>
            <span>正在加载更多…</span>
          </div>
          <div v-else-if="!hasMore && news.length" class="load-end">
            — 没有更多了 —
          </div>
        </div>

        <PortalState
          v-if="loadError && !loadingNews && !news.length"
          state="error"
          :text="loadError"
          @retry="loadNews(true)"
        />
        <PortalState
          v-else-if="!loadingNews && !news.length"
          state="empty"
          text="暂无新闻，稍后再来看看"
        />
      </div>
    </div>

    <!-- 新闻详情弹窗（站内渲染，不跳转） -->
    <NewsDetailDialog v-model="detailVisible" :news="currentNews" />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick } from "vue";
import { Loading } from "@element-plus/icons-vue";
import { getNews } from "@/api/portal";
import NewsDetailDialog from "@/components/portal/NewsDetailDialog.vue";
import PortalState from "@/components/portal/PortalState.vue";
import { formatMonthDayTime as formatTime } from "@/utils/format";
import type { NewsItem } from "@/types/portal/portalEntities";

/** 每次滚动的加载条数 */
const PAGE_SIZE = 10;
/** 距底部多少像素内触发加载 */
const TRIGGER_MARGIN = 300;

const news = ref<NewsItem[]>([]);
const loadingNews = ref(false);
const loadingMore = ref(false);
const hasMore = ref(true);
const loadError = ref("");
const sentinelRef = ref<HTMLElement | null>(null);

// 详情弹窗：点击列表项站内渲染，不跳转 ESPN
const detailVisible = ref(false);
const currentNews = ref<NewsItem | null>(null);

const openDetail = (n: NewsItem) => {
  currentNews.value = n;
  detailVisible.value = true;
};

/**
 * 滚动加载：每次请求「已展示数 + PAGE_SIZE」条，后端按 limit 截取列表前缀，
 * 响应整体替换（前缀覆盖已展示项，key 稳定不会闪烁）
 */
const loadNews = async (first: boolean) => {
  if (first) {
    loadingNews.value = true;
    loadError.value = "";
  } else {
    loadingMore.value = true;
  }
  const targetLimit = (first ? 0 : news.value.length) + PAGE_SIZE;
  try {
    const res = await getNews({ limit: targetLimit });
    if (res.code === 200) {
      const batch = (res.data?.news || []) as NewsItem[];
      if (batch.length) {
        news.value = batch;
        hasMore.value = batch.length >= targetLimit;
      } else if (first) {
        news.value = [];
        hasMore.value = false;
      }
      // 非首次空批次视为数据源瞬断：保留现状，下次滚动重试
    }
  } catch {
    if (first) loadError.value = "加载新闻失败，请稍后重试";
  } finally {
    loadingNews.value = false;
    loadingMore.value = false;
    nextTick(maybeLoadMore);
  }
};

/**
 * 底部哨兵进入触发区则加载下一页。
 * 不用 IntersectionObserver：图片懒加载会异步撑高布局，交叉状态可能不再翻转导致加载停摆
 */
const maybeLoadMore = () => {
  if (!sentinelRef.value || loadingNews.value || loadingMore.value || !hasMore.value) {
    return;
  }
  if (sentinelRef.value.getBoundingClientRect().top <= window.innerHeight + TRIGGER_MARGIN) {
    loadNews(false);
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

onMounted(() => {
  loadNews(true);
  window.addEventListener("scroll", maybeLoadMore, { passive: true });
  window.addEventListener("resize", maybeLoadMore, { passive: true });
});

onUnmounted(() => {
  window.removeEventListener("scroll", maybeLoadMore);
  window.removeEventListener("resize", maybeLoadMore);
});
</script>

<style scoped src="./PortalNews.css"></style>

<style scoped>
.news-item:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}
</style>

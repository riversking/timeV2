<template>
  <el-dialog
    v-model="visible"
    width="min(880px, 92vw)"
    align-center
    append-to-body
    destroy-on-close
    class="highlights-dialog"
    @closed="stopVideo"
  >
    <template #header>
      <div class="hl-header">
        <div class="hl-title">高光时刻</div>
        <div class="hl-sub">{{ title }}</div>
      </div>
    </template>

    <div v-loading="loading" class="hl-body">
      <template v-if="videos.length">
        <div class="hl-player">
          <video
            ref="videoRef"
            :key="active.id"
            :src="active.mp4"
            :poster="active.thumbnail"
            controls
            playsinline
            preload="metadata"
          ></video>
        </div>

        <div class="hl-meta">
          <div class="hl-headline">{{ active.headline }}</div>
          <div v-if="active.description" class="hl-desc">{{ active.description }}</div>
          <div class="hl-actions">
            <span class="hl-duration">{{ durationText(active.duration) }}</span>
            <a
              v-if="safeHttpUrl(active.webUrl)"
              :href="safeHttpUrl(active.webUrl)"
              target="_blank"
              rel="noopener noreferrer"
            >
              在 ESPN 打开
            </a>
          </div>
        </div>

        <div class="hl-list">
          <button
            v-for="(video, index) in videos"
            :key="video.id"
            type="button"
            class="hl-item"
            :class="{ active: index === activeIndex }"
            @click="select(index)"
          >
            <img :src="video.thumbnail" alt="" loading="lazy" />
            <span class="hl-item-duration">{{ durationText(video.duration) }}</span>
            <span class="hl-item-title">{{ video.headline }}</span>
          </button>
        </div>
      </template>

      <el-empty v-else-if="!loading" description="本场暂无高光视频" :image-size="80">
        <el-button type="primary" plain @click="openDetail">查看比赛详情</el-button>
      </el-empty>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { errorMessage } from "@/utils/error";
import { computed, nextTick, ref } from "vue";
import { ElMessage } from "element-plus";
import { getGameDetail } from "@/api/portal";
import { safeHttpUrl } from "@/utils/url";
import type { HighlightVideo, ScheduleGame } from "@/types/portal/portalSports";

const emit = defineEmits<{
  (e: "open-detail", game: ScheduleGame): void;
}>();

const visible = ref(false);
const loading = ref(false);
const game = ref<ScheduleGame | null>(null);
const videos = ref<HighlightVideo[]>([]);
const activeIndex = ref(0);
const videoRef = ref<HTMLVideoElement | null>(null);

const active = computed<HighlightVideo>(() => videos.value[activeIndex.value] || {});

const title = computed(() => {
  const g = game.value;
  if (!g) return "";
  return `${g.awayTeam} ${g.awayTeamScore ?? 0} - ${g.homeTeamScore ?? 0} ${g.homeTeam}`;
});

const durationText = (seconds?: number) => {
  const total = Math.max(0, Number(seconds || 0));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${String(s).padStart(2, "0")}`;
};

const stopVideo = () => {
  videoRef.value?.pause();
};

const select = (index: number) => {
  activeIndex.value = index;
  nextTick(() => {
    videoRef.value?.load();
  });
};

const openDetail = () => {
  const current = game.value;
  visible.value = false;
  if (current) {
    emit("open-detail", current);
  }
};

const open = async (g: ScheduleGame) => {
  game.value = g;
  videos.value = [];
  activeIndex.value = 0;
  visible.value = true;
  loading.value = true;
  try {
    const res = await getGameDetail({ gameId: Number(g.gameId) });
    const list: HighlightVideo[] = res?.code === 200 ? res.data?.detail?.videos || [] : [];
    videos.value = list.filter((video) => !!video.mp4);
  } catch (error) {
    ElMessage.error(errorMessage(error, "加载高光视频失败"));
  } finally {
    loading.value = false;
  }
};

defineExpose({ open });
</script>

<style scoped>
.hl-header {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.hl-title {
  font-size: 18px;
  font-weight: 800;
  color: #f1f5f9;
}

.hl-sub {
  font-size: 12px;
  color: #94a3b8;
}

.hl-body {
  min-height: 320px;
}

.hl-player video {
  display: block;
  width: 100%;
  max-height: 440px;
  background: #000;
  border-radius: 10px;
}

.hl-meta {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.hl-headline {
  font-size: 15px;
  font-weight: 700;
  color: #e2e8f0;
}

.hl-desc {
  font-size: 12.5px;
  color: #94a3b8;
}

.hl-actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 2px;
  font-size: 12px;
}

.hl-duration {
  color: #64748b;
}

.hl-actions a {
  color: #fb923c;
  font-weight: 600;
  text-decoration: none;
}

.hl-actions a:hover {
  text-decoration: underline;
}

.hl-list {
  display: flex;
  gap: 10px;
  margin-top: 16px;
  padding-bottom: 6px;
  overflow-x: auto;
}

.hl-item {
  position: relative;
  width: 156px;
  flex-shrink: 0;
  padding: 0;
  border: 1px solid rgba(148, 163, 184, 0.22);
  border-radius: 9px;
  background: rgba(30, 41, 59, 0.7);
  overflow: hidden;
  cursor: pointer;
  text-align: left;
  transition: border-color 0.2s ease;
}

.hl-item:hover,
.hl-item.active {
  border-color: rgba(249, 115, 22, 0.7);
}

.hl-item img {
  display: block;
  width: 100%;
  aspect-ratio: 16 / 9;
  object-fit: cover;
  background: #0f172a;
}

.hl-item-duration {
  position: absolute;
  right: 6px;
  top: 6px;
  padding: 1px 5px;
  border-radius: 4px;
  background: rgba(15, 23, 42, 0.8);
  font-size: 10px;
  color: #e2e8f0;
}

.hl-item-title {
  display: block;
  padding: 7px 8px 8px;
  font-size: 11.5px;
  line-height: 1.35;
  color: #cbd5e1;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
</style>

<style>
.highlights-dialog.el-dialog {
  background: #0f172a;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
}

.highlights-dialog .el-dialog__header {
  padding-bottom: 10px;
}

.highlights-dialog .el-dialog__body {
  padding-top: 4px;
}

.highlights-dialog .el-dialog__headerbtn .el-dialog__close {
  color: #94a3b8;
}

.highlights-dialog .el-dialog__headerbtn:hover .el-dialog__close {
  color: #fb923c;
}

.highlights-dialog .el-empty__description p {
  color: #94a3b8;
}
</style>
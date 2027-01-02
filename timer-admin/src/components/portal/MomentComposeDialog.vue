<template>
    <!-- 发布弹窗 -->
    <el-dialog
      v-model="visible"
      width="560px"
      align-center
      class="compose-dialog"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="dialog-title">
          <span class="logo-dot"></span>
          {{ activeCommunity ? `发布到${activeCommunity.name}社区` : "发布动态" }}
        </div>
      </template>

      <div v-if="activeCommunity" class="compose-community">
        <span class="compose-community-label">发布到</span>
        <span class="compose-team">
          <img
            v-if="communityLogo"
            :src="communityLogo"
            alt=""
            @error="onImgError"
          />
          {{ activeCommunity.name }}社区
        </span>
      </div>

      <el-input
        v-model="contentModel"
        type="textarea"
        :rows="5"
        :maxlength="MAX_CONTENT"
        show-word-limit
        resize="none"
        placeholder="分享比赛感受、球员表现或你的篮球故事…"
        class="compose-input"
      />

      <div v-if="draftImages.length" class="draft-images">
        <div v-for="(url, index) in draftImages" :key="`${url}-${index}`" class="draft-image">
          <el-image :src="url" fit="cover">
            <template #error>
              <div class="image-error">加载失败</div>
            </template>
          </el-image>
          <button class="draft-remove" title="移除图片" @click="emit('remove-image', index)">
            <el-icon :size="12"><Close /></el-icon>
          </button>
        </div>
      </div>

      <div class="image-input-row">
        <el-input
          v-model="imageUrlModel"
          placeholder="粘贴图片链接（https）"
          clearable
          @keyup.enter="emit('add-image')"
        />
        <el-button :disabled="draftImages.length >= MAX_IMAGES" @click="emit('add-image')">
          添加图片
        </el-button>
      </div>

      <div class="compose-meta">
        <span>{{ draftImages.length }}/{{ MAX_IMAGES }} 张图片</span>
        <span>图片仅支持 https 外链</span>
      </div>

      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button
          class="publish-btn"
          type="primary"
          :loading="publishing"
          @click="emit('publish')"
        >
          发布
        </el-button>
      </template>
    </el-dialog>

</template>

<script setup lang="ts">
import { computed } from "vue";
import { nbaTeamLogoUrl } from "@/utils/portal/cdn";
import { Close } from "@element-plus/icons-vue";

interface ComposeCommunity {
  teamId: number | string;
  name: string;
  nbaDotComTeamId?: number;
}

const props = defineProps<{
  activeCommunity: ComposeCommunity | null;
  content: string;
  imageUrl: string;
  draftImages: string[];
  publishing: boolean;
}>();

const emit = defineEmits<{
  (e: "add-image"): void;
  (e: "remove-image", index: number): void;
  (e: "publish"): void;
  (e: "update:content", value: string): void;
  (e: "update:imageUrl", value: string): void;
}>();

const visible = defineModel<boolean>({ default: false });

const MAX_CONTENT = 1000;
const MAX_IMAGES = 9;

const contentModel = computed({
  get: () => props.content,
  set: (value: string) => emit("update:content", value),
});

const imageUrlModel = computed({
  get: () => props.imageUrl,
  set: (value: string) => emit("update:imageUrl", value),
});

const communityLogo = computed(() =>
  props.activeCommunity?.nbaDotComTeamId
    ? nbaTeamLogoUrl(props.activeCommunity)
    : "",
);

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};
</script>

<style scoped>
.dialog-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 700;
  color: #1e293b;
}

.logo-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--portal-brand-strong), #ea580c);
  box-shadow: 0 0 8px rgba(249, 115, 22, 0.7);
}

.compose-community {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.compose-community-label {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--portal-text-muted);
}

.compose-team {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid rgba(249, 115, 22, 0.3);
  background: rgba(249, 115, 22, 0.08);
  color: #ea580c;
  font-size: 13px;
  font-weight: 600;
}

.compose-team img {
  width: 18px;
  height: 18px;
  object-fit: contain;
}

.compose-input :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.65;
}

.draft-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.draft-image {
  position: relative;
  width: 76px;
  height: 76px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
}

.draft-image :deep(.el-image) {
  width: 100%;
  height: 100%;
  display: block;
}

.draft-image .image-error {
  color: var(--portal-text-secondary);
  background: #f8fafc;
}

.draft-remove {
  position: absolute;
  top: 3px;
  right: 3px;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 50%;
  background: rgba(15, 23, 42, 0.75);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.2s;
}

.draft-remove:hover {
  background: rgba(239, 68, 68, 0.9);
}

.image-input-row {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}

.image-input-row :deep(.el-button) {
  flex-shrink: 0;
}

.compose-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
  font-size: 12px;
  color: var(--portal-text-secondary);
}

.publish-btn {
  background: linear-gradient(135deg, var(--portal-brand-strong), #ea580c);
  border: none;
}

.publish-btn:hover {
  background: linear-gradient(135deg, var(--portal-brand), var(--portal-brand-strong));
}
</style>

<template>
    <!-- 快捷评论：只写评论，不展示评论列表 -->
    <el-dialog
      v-model="visible"
      width="480px"
      align-center
      append-to-body
      class="comment-dialog"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="dialog-title">
          <span class="logo-dot"></span>
          写评论
        </div>
      </template>

      <div v-if="moment" class="quick-moment">
        <span class="avatar quick-avatar">
          {{ initial(moment.userName || moment.userId) }}
        </span>
        <div class="quick-moment-main">
          <span class="quick-author">{{ moment.userName || moment.userId }}</span>
          <span class="quick-content">{{ moment.content || "分享了一条动态" }}</span>
        </div>
      </div>

      <el-input
        v-model="content"
        type="textarea"
        :rows="3"
        :maxlength="MAX_COMMENT"
        show-word-limit
        resize="none"
        placeholder="写下你的评论…"
        class="compose-input"
      />

      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button
          class="comment-submit"
          type="primary"
          :loading="submitting"
          @click="$emit('submit')"
        >
          发送
        </el-button>
      </template>
    </el-dialog>
</template>

<script setup lang="ts">
const MAX_COMMENT = 500;

interface QuickMoment {
  userName?: string;
  userId: string;
  content?: string;
}

const visible = defineModel<boolean>("visible", { required: true });
const content = defineModel<string>("content", { required: true });

const props = defineProps<{
  moment: QuickMoment | null;
  submitting: boolean;
}>();

const emit = defineEmits<{
  submit: [];
}>();

function initial(name?: string | null) {
  return (name || "U").charAt(0).toUpperCase();
}
</script>

<style scoped src="./MomentQuickCommentDialog.css"></style>

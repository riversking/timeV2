<template>
        <div class="input-area">
          <div class="input-wrapper">
            <!-- 透明遮罩：点击空白处关闭 -->
            <div
              v-if="showEmoji"
              class="emoji-backdrop"
              @click="showEmoji = false"
            ></div>
            <el-input
              ref="msgInputRef"
              v-model="userMessage"
              placeholder="请输入消息..."
              @keyup.enter="$emit('send')"
              :disabled="disabled"
            >
              <template #suffix>
                <span class="emoji-trigger" @click.stop="showEmoji = !showEmoji"
                  >😀</span
                >
              </template>
            </el-input>
            <div
              ref="emojiContainerRef"
              class="emoji-popup"
              v-show="showEmoji"
            ></div>
          </div>
          <el-button
            type="primary"
            @click="$emit('send')"
            :disabled="disabled"
            >发送</el-button
          >
        </div>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from "vue";
import data from "@emoji-mart/data";
import { init, Picker } from "emoji-mart";

init({ data });

const userMessage = defineModel<string>("userMessage", { required: true });

const props = defineProps<{
  disabled: boolean;
}>();

const emit = defineEmits<{
  send: [];
}>();

const showEmoji = ref(false);
const msgInputRef = ref<{ focus: () => void } | null>(null);
const emojiContainerRef = ref<HTMLElement | null>(null);
let pickerInstance: HTMLElement | null = null;

const onSelectEmoji = (emojiData: { native?: string }) => {
  userMessage.value += emojiData.native || "";
  showEmoji.value = false;
  nextTick(() => {
    msgInputRef.value?.focus();
  });
};

watch(showEmoji, (val) => {
  if (val) {
    nextTick(() => {
      if (!pickerInstance && emojiContainerRef.value) {
        pickerInstance = new Picker({ onEmojiSelect: onSelectEmoji }) as unknown as HTMLElement;
        emojiContainerRef.value.appendChild(pickerInstance);
      }
    });
  } else {
    if (pickerInstance) {
      pickerInstance.remove();
      pickerInstance = null;
    }
  }
});

</script>

<style scoped src="./ImChatComposer.css"></style>

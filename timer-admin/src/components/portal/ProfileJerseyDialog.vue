<template>
  <!-- 球衣号码选择 -->
    <el-dialog
      v-model="visible"
      title="选择球衣号码"
      width="520px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div class="jersey-grid">
        <div
          v-for="n in 100"
          :key="n"
          class="jersey-cell"
          :class="{ active: pickedNumber === n - 1 }"
          @click="pickedNumber = n - 1"
        >
          {{ n - 1 }}
        </div>
      </div>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">确定</el-button>
      </template>
    </el-dialog>
</template>

<script setup lang="ts">
const visible = defineModel<boolean>("visible", { required: true });
const pickedNumber = defineModel<number>("pickedNumber", { required: true });

const props = defineProps<{
  saving: boolean;
  save: () => void;
}>();
</script>

<style scoped src="./ProfileJerseyDialog.css"></style>

<template>
  <div class="review-center">
    <div class="header">
      <h1 class="title">动态审核</h1>
      <div class="header-actions">
        <el-radio-group v-model="query.scope" @change="handleScopeChange">
          <el-radio-button label="MINE">我的待审</el-radio-button>
          <el-radio-button label="ALL">全部待审</el-radio-button>
        </el-radio-group>
        <el-button :icon="Refresh" @click="fetchData">刷新</el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索标题 / 业务键"
        clearable
        class="keyword-input"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.riskLevel" placeholder="风险等级" clearable class="risk-select">
        <el-option label="低风险" value="LOW" />
        <el-option label="中风险" value="MEDIUM" />
        <el-option label="高风险" value="HIGH" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <div class="batch-bar">
      <span class="selected-count">已选 {{ selected.length }} 条</span>
      <el-button
        type="primary"
        plain
        :disabled="!selected.length || actionLoading"
        :loading="actionLoading"
        @click="handleBatchClaim"
      >
        批量认领
      </el-button>
      <el-button
        type="success"
        :disabled="!selected.length || actionLoading"
        :loading="actionLoading"
        @click="handleBatchApprove"
      >
        批量通过
      </el-button>
      <el-button
        type="danger"
        :disabled="!selected.length || actionLoading"
        :loading="actionLoading"
        @click="openBatchReject"
      >
        批量驳回
      </el-button>
      <span class="batch-tip">单批最多 50 条</span>
    </div>

    <el-table
      ref="tableRef"
      v-loading="loading"
      :data="rows"
      row-key="taskNo"
      empty-text="暂无待审动态"
      :header-cell-style="{ background: '#f5f7fa', color: '#333' }"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="46" reserve-selection />
      <el-table-column label="动态内容" min-width="320">
        <template #default="{ row }">
          <div class="moment-cell">
            <div v-if="row.images && row.images.length" class="moment-images">
              <el-image
                v-for="(img, index) in row.images.slice(0, 2)"
                :key="img"
                :src="img"
                :preview-src-list="row.images"
                :initial-index="Number(index)"
                fit="cover"
                class="moment-thumb"
              />
            </div>
            <div class="moment-text">
              <div class="moment-preview">{{ row.contentPreview || "（无文本内容）" }}</div>
              <div class="moment-meta">
                <span>{{ row.authorName || "-" }}</span>
                <span class="dot">·</span>
                <span>{{ row.businessKey }}</span>
              </div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="风险" width="90">
        <template #default="{ row }">
          <el-tag :type="riskTagType(row.riskLevel)" size="small" effect="plain">
            {{ riskText(row.riskLevel) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'CLAIMED' ? 'warning' : 'info'" size="small" effect="plain">
            {{ row.status === "CLAIMED" ? "已认领" : "待认领" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="assignee" label="认领人" width="120" show-overflow-tooltip />
      <el-table-column prop="createTime" label="提交时间" width="170" />
      <el-table-column label="操作" width="250" fixed="right">
        <template #default="{ row }">
          <el-button size="small" plain @click="openPreview(row)">预览</el-button>
          <el-button
            size="small"
            type="primary"
            plain
            :disabled="row.status === 'CLAIMED' || actionLoading"
            @click="handleClaimOne(row)"
          >
            认领
          </el-button>
          <el-button
            size="small"
            type="success"
            :disabled="actionLoading"
            @click="handleApproveOne(row)"
          >
            通过
          </el-button>
          <el-button
            size="small"
            type="danger"
            :disabled="actionLoading"
            @click="openReject([row.taskNo])"
          >
            驳回
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination">
      <el-pagination
        v-model:current-page="query.currentPage"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="fetchData"
        @size-change="handleSearch"
      />
    </div>

    <el-dialog v-model="previewVisible" title="动态预览" width="620px">
      <div v-if="preview" class="preview-dialog">
        <div class="preview-meta">
          {{ preview.authorName || "-" }} · {{ preview.businessKey }}
        </div>
        <div class="preview-content">{{ preview.contentPreview }}</div>
        <div v-if="preview.images && preview.images.length" class="preview-images">
          <el-image
            v-for="(img, index) in preview.images"
            :key="img"
            :src="img"
            :preview-src-list="preview.images"
            :initial-index="Number(index)"
            fit="cover"
            class="preview-image"
          />
        </div>
      </div>
    </el-dialog>

    <el-dialog v-model="rejectVisible" :title="`驳回动态（${rejectTargets.length} 条）`" width="460px">
      <el-input
        v-model="rejectComment"
        type="textarea"
        :rows="4"
        maxlength="200"
        show-word-limit
        placeholder="请填写驳回原因（必填），将通知作者"
      />
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button
          type="danger"
          :loading="actionLoading"
          :disabled="!rejectComment.trim()"
          @click="submitReject"
        >
          确认驳回
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="failureVisible" title="部分处理失败" width="520px">
      <el-table :data="failures" size="small">
        <el-table-column prop="taskNo" label="任务号" width="190" />
        <el-table-column prop="code" label="错误码" width="150" />
        <el-table-column prop="message" label="原因" min-width="160" show-overflow-tooltip />
      </el-table>
      <template #footer>
        <el-button type="primary" @click="failureVisible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { Refresh } from "@element-plus/icons-vue";
import {
  batchApproveReview,
  batchClaimReview,
  batchRejectReview,
  getReviewPage,
  type BatchFailure,
  type BatchReviewRes,
  type ReviewTask,
} from "@/api/review";

interface ReviewPageData {
  records: ReviewTask[];
  total: number;
}

interface ApiResult<T> {
  code: number;
  message?: string;
  data?: T;
}

const MAX_BATCH = 50;

const loading = ref(false);
const actionLoading = ref(false);
const rows = ref<ReviewTask[]>([]);
const total = ref(0);
const selected = ref<ReviewTask[]>([]);
const tableRef = ref<{ clearSelection: () => void } | null>(null);

const query = reactive({
  currentPage: 1,
  pageSize: 20,
  keyword: "",
  riskLevel: "",
  scope: "MINE" as "MINE" | "ALL",
});

const previewVisible = ref(false);
const preview = ref<ReviewTask | null>(null);
const rejectVisible = ref(false);
const rejectComment = ref("");
const rejectTargets = ref<string[]>([]);
const failures = ref<BatchFailure[]>([]);
const failureVisible = ref(false);

const selectedTaskNos = computed(() => selected.value.map((item: ReviewTask) => item.taskNo));

const riskTagType = (risk: string) =>
  risk === "HIGH" ? "danger" : risk === "MEDIUM" ? "warning" : "success";

const riskText = (risk: string) =>
  risk === "HIGH" ? "高风险" : risk === "MEDIUM" ? "中风险" : risk === "LOW" ? "低风险" : "-";

const fetchData = async () => {
  loading.value = true;
  try {
    const res = (await getReviewPage({
      currentPage: query.currentPage,
      pageSize: query.pageSize,
      keyword: query.keyword.trim(),
      riskLevel: query.riskLevel,
      scope: query.scope,
    })) as ApiResult<ReviewPageData>;
    if (res.code === 200) {
      rows.value = res.data?.records || [];
      total.value = res.data?.total || 0;
    } else {
      ElMessage.error(res.message || "加载审核列表失败");
    }
  } catch (error: any) {
    ElMessage.error(error?.message || "加载审核列表失败");
  } finally {
    loading.value = false;
  }
};

const handleSearch = () => {
  query.currentPage = 1;
  fetchData();
};

const handleReset = () => {
  query.keyword = "";
  query.riskLevel = "";
  query.currentPage = 1;
  fetchData();
};

const handleScopeChange = () => {
  tableRef.value?.clearSelection();
  query.currentPage = 1;
  fetchData();
};

const handleSelectionChange = (list: ReviewTask[]) => {
  selected.value = list;
};

const openPreview = (row: ReviewTask) => {
  preview.value = row;
  previewVisible.value = true;
};

const ensureBatchSize = (taskNos: string[]) => {
  if (!taskNos.length) {
    ElMessage.warning("请先选择要处理的动态");
    return false;
  }
  if (taskNos.length > MAX_BATCH) {
    ElMessage.warning(`单批最多处理 ${MAX_BATCH} 条，请分批操作`);
    return false;
  }
  return true;
};

const runBatch = async (
  action: (taskNos: string[], comment?: string) => Promise<unknown>,
  taskNos: string[],
  comment?: string,
) => {
  if (!ensureBatchSize(taskNos)) {
    return;
  }
  actionLoading.value = true;
  try {
    const res = (await action(taskNos, comment)) as ApiResult<BatchReviewRes>;
    if (res.code !== 200) {
      ElMessage.error(res.message || "操作失败");
      return;
    }
    const success = res.data?.success || [];
    const failed = res.data?.failures || [];
    if (success.length) {
      ElMessage.success(`成功处理 ${success.length} 条`);
    }
    if (failed.length) {
      failures.value = failed;
      failureVisible.value = true;
    }
    rejectVisible.value = false;
    rejectComment.value = "";
    tableRef.value?.clearSelection();
    await fetchData();
  } catch (error: any) {
    ElMessage.error(error?.message || "操作失败");
  } finally {
    actionLoading.value = false;
  }
};

const handleBatchClaim = () =>
  runBatch((taskNos) => batchClaimReview({ taskNos }), selectedTaskNos.value);

const handleBatchApprove = async () => {
  const taskNos = selectedTaskNos.value;
  if (!ensureBatchSize(taskNos)) {
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确认通过选中的 ${taskNos.length} 条动态？通过后将立即对外可见。`,
      "批量通过",
      { type: "warning", confirmButtonText: "确认通过", cancelButtonText: "取消" },
    );
  } catch {
    return;
  }
  await runBatch((ids, comment) => batchApproveReview({ taskNos: ids, comment }), taskNos);
};

const openBatchReject = () => {
  if (!ensureBatchSize(selectedTaskNos.value)) {
    return;
  }
  openReject(selectedTaskNos.value);
};

const openReject = (taskNos: string[]) => {
  rejectTargets.value = taskNos;
  rejectComment.value = "";
  rejectVisible.value = true;
};

const submitReject = async () => {
  const comment = rejectComment.value.trim();
  if (!comment) {
    ElMessage.warning("请填写驳回原因");
    return;
  }
  await runBatch(
    (ids, reason) => batchRejectReview({ taskNos: ids, comment: reason || "" }),
    rejectTargets.value,
    comment,
  );
};

const handleClaimOne = (row: ReviewTask) =>
  runBatch((taskNos) => batchClaimReview({ taskNos }), [row.taskNo]);

const handleApproveOne = async (row: ReviewTask) => {
  try {
    await ElMessageBox.confirm(
      "确认通过该动态？通过后将立即对外可见。",
      "通过审核",
      { type: "warning", confirmButtonText: "确认通过", cancelButtonText: "取消" },
    );
  } catch {
    return;
  }
  await runBatch((ids, comment) => batchApproveReview({ taskNos: ids, comment }), [row.taskNo]);
};

onMounted(fetchData);
</script>

<style scoped>
.review-center {
  padding: 20px;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.title {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: #1f2937;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.keyword-input {
  width: 260px;
}

.risk-select {
  width: 140px;
}

.batch-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  margin-bottom: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.selected-count {
  font-size: 13px;
  font-weight: 600;
  color: #374151;
}

.batch-tip {
  margin-left: auto;
  font-size: 12px;
  color: #9ca3af;
}

.moment-cell {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.moment-images {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}

.moment-thumb {
  width: 52px;
  height: 52px;
  border-radius: 6px;
}

.moment-text {
  min-width: 0;
}

.moment-preview {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  font-size: 13px;
  line-height: 1.5;
  color: #1f2937;
}

.moment-meta {
  margin-top: 4px;
  font-size: 12px;
  color: #9ca3af;
}

.dot {
  margin: 0 4px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

.preview-dialog {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.preview-meta {
  font-size: 12px;
  color: #6b7280;
}

.preview-content {
  font-size: 14px;
  line-height: 1.7;
  color: #1f2937;
  white-space: pre-wrap;
}

.preview-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.preview-image {
  width: 120px;
  height: 120px;
  border-radius: 8px;
}
</style>
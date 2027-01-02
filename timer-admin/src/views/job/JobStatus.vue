<template>
  <div class="task-dashboard">
    <!-- 统计卡片区域 -->
    <el-row :gutter="20" class="stats-row">
      <el-col :span="8">
        <el-card class="stat-card success-card" shadow="hover">
          <div class="stat-content">
            <div class="stat-icon">
              <el-icon :size="40" color="#52c41a">
                <CircleCheckFilled />
              </el-icon>
            </div>
            <div class="stat-info">
              <div class="stat-value success-text">{{ totalSuccess }}</div>
              <div class="stat-label">总成功次数</div>
            </div>
          </div>
          <div class="stat-trend">
            <el-tag type="success" size="default">
              <el-icon><Top /></el-icon>
              {{ successRate }}% 成功率
            </el-tag>
          </div>
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card class="stat-card failure-card" shadow="hover">
          <div class="stat-content">
            <div class="stat-icon">
              <el-icon :size="40" color="#ff4d4f">
                <CircleCloseFilled />
              </el-icon>
            </div>
            <div class="stat-info">
              <div class="stat-value failure-text">{{ totalFailure }}</div>
              <div class="stat-label">总失败次数</div>
            </div>
          </div>
          <div class="stat-trend">
            <el-tag type="danger" size="small">
              <el-icon><Bottom /></el-icon>
              {{ failureRate }}% 失败率
            </el-tag>
          </div>
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card class="stat-card total-card" shadow="hover">
          <div class="stat-content">
            <div class="stat-icon">
              <el-icon :size="40" color="#1890ff">
                <List />
              </el-icon>
            </div>
            <div class="stat-info">
              <div class="stat-value total-text">{{ totalCount }}</div>
              <div class="stat-label">总任务数</div>
            </div>
          </div>
          <div class="stat-trend">
            <el-tag type="primary" size="small">
              <el-icon><Clock /></el-icon>
              实时更新
            </el-tag>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 图表和状态区域 -->
    <el-row :gutter="20" class="chart-row">
      <!-- 任务执行趋势图 -->
      <el-col :span="12">
        <el-card class="chart-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span class="card-title">
                <el-icon><TrendCharts /></el-icon>
                任务执行趋势
              </span>
              <el-select v-model="timeRange" aria-label="时间范围" size="small" style="width: 120px">
                <el-option label="最近 7 天" value="7" />
                <el-option label="最近 30 天" value="30" />
                <el-option label="最近 90 天" value="90" />
              </el-select>
            </div>
          </template>

          <div class="chart-container">
            <div class="bar-chart">
              <div
                v-for="(item, index) in trendData"
                :key="index"
                class="bar-item"
              >
                <div class="bar-label">{{ item.monthDay }}</div>
                <div class="bar-wrapper">
                  <div
                    class="bar-success"
                    :style="{ height: item.successPercent + '%' }"
                  >
                    <span class="bar-value">{{ item.successCount }}</span>
                  </div>
                  <div
                    class="bar-failure"
                    :style="{ height: item.failurePercent + '%' }"
                  >
                    <span class="bar-value">{{ item.failureCount }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div class="chart-legend">
            <div class="legend-item">
              <span class="legend-dot success-dot"></span>
              <span>成功</span>
            </div>
            <div class="legend-item">
              <span class="legend-dot failure-dot"></span>
              <span>失败</span>
            </div>
          </div>
        </el-card>
      </el-col>

      <!-- 执行器状态 -->
      <el-col :span="12">
        <el-card class="chart-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span class="card-title">
                <el-icon><Cpu /></el-icon>
                执行器状态
              </span>
              <el-button
                type="primary"
                size="small"
                @click="refreshExecutorStatus"
              >
                <el-icon><Refresh /></el-icon>
                刷新
              </el-button>
            </div>
          </template>

          <div class="executor-list">
            <div
              v-for="executor in executorData"
              :key="executor.schedulerName"
              class="executor-item"
            >
              <div class="executor-info">
                <div class="executor-name">
                  <el-icon
                    :size="18"
                    :color="
                      executor.status === 'COMPLATED' ? '#52c41a' : '#ff4d4f'
                    "
                  >
                    <Monitor v-if="executor.status === 'COMPLATED'" />
                    <WarnTriangleFilled v-else />
                  </el-icon>
                  <span>{{ executor.schedulerName }}</span>
                </div>
                <div class="executor-detail">
                  <span class="executor-ip">{{ executor.ip }}</span>
                  <el-tag
                    :type="
                      executor.status === 'COMPLATED' ? 'success' : 'danger'
                    "
                    size="small"
                    effect="plain"
                  >
                    {{ executor.status === "COMPLATED" ? "在线" : "离线" }}
                  </el-tag>
                </div>
              </div>

              <div class="executor-stats">
                <div class="executor-stat">
                  <div class="stat-label-small">执行次数</div>
                  <div class="stat-value-small">
                    {{ executor.jobCount }}
                  </div>
                </div>
                <div class="executor-stat">
                  <div class="stat-label-small">成功率</div>
                  <div
                    class="stat-value-small"
                    :class="
                      executor.successFullyCount >= 90
                        ? 'success-text'
                        : 'warning-text'
                    "
                  >
                    {{ executor.successFullyCount }}%
                  </div>
                </div>
                <div class="executor-stat">
                  <div class="stat-label-small">内存</div>
                  <div class="progress-bar">
                    <div
                      class="progress-fill"
                      :style="{ width: executor.usedMemory + '%' }"
                      :class="getMemoryUsageClass(executor.usedMemory)"
                    ></div>
                    <span class="progress-text"
                      >{{ executor.usedMemory }}%</span
                    >
                  </div>
                </div>
              </div>
            </div>

            <el-empty
              v-if="executorData.length === 0"
              description="暂无执行器数据"
            />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 最近任务列表 -->
    <el-row class="table-row">
      <el-col :span="24">
        <el-card class="table-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span class="card-title">
                <el-icon><Document /></el-icon>
                最近任务执行记录
              </span>
              <el-button type="primary" size="small" @click="viewAllTasks">
                查看全部
                <el-icon><ArrowRight /></el-icon>
              </el-button>
            </div>
          </template>

          <el-table :data="recentTasks" style="width: 100%" size="small" stripe>
            <el-table-column prop="taskName" label="任务名称" min-width="150" />
            <el-table-column prop="executor" label="执行器" width="120" />
            <el-table-column prop="startTime" label="开始时间" width="160" />
            <el-table-column prop="duration" label="执行时长" width="100" />
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag
                  :type="
                    row.status === 'success'
                      ? 'success'
                      : row.status === 'failure'
                        ? 'danger'
                        : 'warning'
                  "
                  size="small"
                  effect="plain"
                >
                  {{
                    row.status === "success"
                      ? "成功"
                      : row.status === "failure"
                        ? "失败"
                        : "进行中"
                  }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              prop="message"
              label="执行信息"
              min-width="200"
              show-overflow-tooltip
            />
          </el-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onActivated } from "vue";
import { useRouter } from "vue-router";
import {
  CircleCheckFilled,
  CircleCloseFilled,
  TrendCharts,
  Monitor,
  Top,
  Bottom,
  Clock,
  Refresh,
  Document,
  ArrowRight,
  List,
  WarnTriangleFilled,
  Cpu,
} from "@element-plus/icons-vue";
import {
  ElCard,
  ElRow,
  ElCol,
  ElIcon,
  ElTag,
  ElSelect,
  ElOption,
  ElButton,
  ElTable,
  ElTableColumn,
  ElEmpty,
  ElMessage,
} from "element-plus";
import {
  getJobExecutionCounts,
  getJobExecutionByDate,
  getSchedules,
} from "@/api/job";

const router = useRouter();

// 统计数据
const totalSuccess = ref(0);
const totalFailure = ref(0);
const totalCount = ref(0);
const successRate = ref(0);
const failureRate = ref(0);

// 时间范围选择
const timeRange = ref("7");

interface JobExecution {
  successCount: string;
  failureCount: string;
  monthDay: string;
  successPercent: string;
  failurePercent: string;
}

// 趋势图数据
const trendData = ref<JobExecution[]>();

// 执行器数据
interface Executor {
  id: number;
  schedulerName: string;
  ip: string;
  status: "COMPLATED" | "FAUILURE" | "RUNNING";
  maxMemory: string;
  usedMemory: string;
  totalMemory: string;
  freeMemory: string;
  cpuCores: string;
  cpuUsage: string;
  jobCount: string;
  successFullyCount: number;
}

const executorData = ref<Executor[]>([]);

// 最近任务数据
interface TaskRecord {
  taskName: string;
  executor: string;
  startTime: string;
  duration: string;
  status: "success" | "failure" | "running";
  message: string;
}

const recentTasks = ref<TaskRecord[]>([]);

// 刷新执行器状态
const refreshExecutorStatus = async () => {
  const ok = await handleSchedules();
  if (ok) {
    ElMessage.success("执行器状态已更新");
  }
};

// 获取 CPU 使用率样式类
const getCpuUsageClass = (usage?: number | string) => {
  const value = Number(usage || 0);
  if (value >= 80) return "progress-danger";
  if (value >= 60) return "progress-warning";
  return "progress-success";
};

// 获取内存使用率样式类
const getMemoryUsageClass = (usage?: number | string) => {
  const value = Number(usage || 0);
  if (value >= 80) return "progress-danger";
  if (value >= 60) return "progress-warning";
  return "progress-success";
};

// 查看全部任务
const viewAllTasks = () => {
  router.push("/job/jobList");
};

const handleJobExecutionCounts = async () => {
  try {
    const res = await getJobExecutionCounts();
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return;
    }
    const list = res.data.jobExecutionCounts;
    if (list.length === 0) {
      return;
    }
    list.forEach((item: { status?: string; count?: number; rate?: number }) => {
      if (item.status === "COMPLETED") {
        totalSuccess.value = item.count ?? 0;
        successRate.value = item.rate ?? 0;
      } else if (item.status === "FAILED") {
        totalFailure.value = item.count ?? 0;
        failureRate.value = item.rate ?? 0;
      }
    });
    totalCount.value = res.data.totalCount;
  } catch (error) {
    ElMessage.error("获取任务执行次数失败");
  }
};

const handleJobExecutionByDate = async () => {
  try {
    const res = await getJobExecutionByDate({
      time: timeRange.value,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return;
    }
    trendData.value = res.data.jobDateExecutions;
  } catch (error) {
    ElMessage.error("获取任务执行次数失败");
  }
};

const handleSchedules = async (): Promise<boolean> => {
  try {
    const res = await getSchedules();
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return false;
    }
    executorData.value = res.data.schedules;
    return true;
  } catch (error) {
    ElMessage.error("获取执行器列表失败");
    return false;
  }
};

// 加载数据：布局实际未启用 keep-alive（meta 键不一致），onActivated 不会触发，挂载时直接加载
onMounted(() => {
  handleJobExecutionCounts();
  handleJobExecutionByDate();
  handleSchedules();
});

onActivated(() => {
  handleJobExecutionCounts();
  handleJobExecutionByDate();
  handleSchedules();
});
</script>

<style scoped src="./JobStatus.css"></style>

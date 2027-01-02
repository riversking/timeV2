<template>
  <div class="portal-user-container">
    <div class="header">
      <h1 class="title">门户用户管理</h1>
      <div class="header-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon> 新建账号
        </el-button>
      </div>
    </div>

    <div class="search-bar">
      <el-input
        v-model="query.username"
        placeholder="搜索用户名"
        clearable
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.nickname"
        placeholder="搜索昵称"
        clearable
        @keyup.enter="handleSearch"
      />
      <el-button type="default" @click="handleSearch">
        <el-icon><Search /></el-icon> 搜索
      </el-button>
    </div>

    <div class="table-container">
      <el-table
        :data="users"
        style="width: 100%"
        :header-cell-style="{ background: '#f5f7fa', color: '#333' }"
        :cell-style="{ backgroundColor: '#ffffff', color: '#333' }"
        v-loading="loading"
      >
        <el-table-column prop="username" label="用户名" min-width="150" />
        <el-table-column prop="portalUserId" label="用户ID" min-width="200" />
        <el-table-column prop="nickname" label="昵称" min-width="140" />
        <el-table-column prop="phone" label="手机号" min-width="140" />
        <el-table-column prop="isDisable" label="状态" width="110">
          <template #default="{ row }">
            <el-switch
              v-model="row.isDisable"
              active-value="1"
              inactive-value="0"
              @change="handleStatusChange(row)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="190" />
      </el-table>
    </div>

    <div class="pagination">
      <el-pagination
        v-model:current-page="currentPage"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="handleSizeChange"
        @current-change="handleCurrentChange"
      />
    </div>

    <el-dialog
      v-model="createVisible"
      title="新建门户账号"
      width="480px"
      append-to-body
      destroy-on-close
    >
      <el-form :model="form" label-position="top">
        <el-form-item label="用户名" required>
          <el-input
            v-model="form.username"
            placeholder="3-32 位，字母开头，可含数字/下划线"
            clearable
          />
        </el-form-item>
        <el-form-item label="密码" required>
          <el-input
            v-model="form.password"
            type="password"
            placeholder="8-64 位，需包含字母和数字"
            show-password
          />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="不填默认与用户名一致" clearable />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="可选" clearable />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onActivated, onMounted, reactive, ref } from "vue";
import { ElMessage } from "element-plus";
import { Plus, Search } from "@element-plus/icons-vue";
import {
  getPortalUserPage,
  savePortalUser,
  updatePortalUserStatus,
} from "@/api/portalUser";

interface PortalUserRow {
  id: number;
  username: string;
  portalUserId: string;
  nickname?: string;
  phone?: string;
  isDisable: string;
  createTime?: string;
  [key: string]: unknown;
}

const query = reactive({ username: "", nickname: "" });
const currentPage = ref(1);
const pageSize = ref(10);
const total = ref(0);
const users = ref<PortalUserRow[]>([]);
const loading = ref(false);

const createVisible = ref(false);
const saving = ref(false);
const form = reactive({ username: "", password: "", nickname: "", phone: "" });

const fetchList = async () => {
  loading.value = true;
  try {
    const res = await getPortalUserPage({
      currentPage: currentPage.value,
      pageSize: pageSize.value,
      username: query.username || undefined,
      nickname: query.nickname || undefined,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载门户用户失败");
      return;
    }
    users.value = (res.data?.users || []) as PortalUserRow[];
    total.value = res.data?.total || 0;
  } catch (error) {
    ElMessage.error("加载门户用户失败");
  } finally {
    loading.value = false;
  }
};

const handleSearch = () => {
  currentPage.value = 1;
  fetchList();
};

const handleSizeChange = (size: number) => {
  pageSize.value = size;
  fetchList();
};

const handleCurrentChange = (page: number) => {
  currentPage.value = page;
  fetchList();
};

const openCreate = () => {
  form.username = "";
  form.password = "";
  form.nickname = "";
  form.phone = "";
  createVisible.value = true;
};

const handleCreate = async () => {
  if (!form.username || !form.password) {
    ElMessage.warning("用户名和密码不能为空");
    return;
  }
  saving.value = true;
  try {
    const res = await savePortalUser({
      username: form.username,
      password: form.password,
      nickname: form.nickname || undefined,
      phone: form.phone || undefined,
    });
    if (res.code !== 200) {
      ElMessage.error(res.message || "创建失败");
      return;
    }
    ElMessage.success("创建成功");
    createVisible.value = false;
    fetchList();
  } catch (error) {
    ElMessage.error("创建失败");
  } finally {
    saving.value = false;
  }
};

const handleStatusChange = async (row: PortalUserRow) => {
  const next = row.isDisable;
  try {
    const res = await updatePortalUserStatus({ id: row.id, isDisable: next });
    if (res.code !== 200) {
      row.isDisable = next === "1" ? "0" : "1";
      ElMessage.error(res.message || "操作失败");
      return;
    }
    ElMessage.success(next === "1" ? "已禁用" : "已启用");
  } catch (error) {
    row.isDisable = next === "1" ? "0" : "1";
    ElMessage.error("操作失败");
  }
};

// 布局未启用 keep-alive，挂载时直接加载；onActivated 兼容将来启用缓存
onMounted(fetchList);
onActivated(fetchList);
</script>

<style scoped>
.portal-user-container {
  background: #ffffff;
  min-height: 0;
  padding: 20px;
  color: #333333;
}

.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
  padding-bottom: 15px;
  border-bottom: 1px solid #e0e6ed;
}

.title {
  font-size: 24px;
  font-weight: 600;
  color: #1e293b;
  margin: 0;
}

.header-actions {
  display: flex;
  gap: 12px;
}

.search-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
  padding: 16px;
  background: white;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.table-container {
  background: white;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  overflow: hidden;
  margin-bottom: 20px;
}

.pagination {
  margin-top: 20px;
  display: flex;
  justify-content: right;
}
</style>

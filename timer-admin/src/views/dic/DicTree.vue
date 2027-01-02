<template>
  <div class="app-container">
    <div class="filter-container">
      <el-input
        v-model="searchKeyword"
        placeholder="搜索词典项..."
        style="width: 200px; margin-right: 10px"
        class="filter-item"
        :prefix-icon="Search"
        @keyup.enter="handleFilter"
      />
      <el-button
        class="filter-item"
        type="primary"
        :icon="Search"
        @click="handleFilter"
      >
        搜索
      </el-button>
      <el-button
        class="filter-item"
        style="margin-left: 10px"
        type="primary"
        :icon="Plus"
        @click="handleCreate"
      >
        添加字典
      </el-button>
    </div>

    <el-row :gutter="20">
      <el-col :span="6">
        <div class="tree-container">
          <el-tree-v2
            ref="treeRef"
            :data="dictionaryTree"
            node-key="id"
            :props="treeProps"
            :expand-on-click-node="false"
            :highlight-current="true"
            :default-expanded-keys="expandedKeys"
            :height="treeHeight"
            @node-click="handleNodeClick"
            class="scrollable-tree"
          >
            <template #default="{ node, data }">
              <div class="custom-tree-node">
                <el-icon class="node-icon">
                  <component :is="getNodeIcon(data.type)" />
                </el-icon>
                <span class="node-label">{{ node.label }}</span>
                <span
                  class="node-badge"
                  v-if="data.children && data.children.length"
                >
                  {{ data.children.length }}
                </span>
              </div>
            </template>
          </el-tree-v2>
        </div>
      </el-col>
      <el-col :span="18">
        <el-card
          v-if="selectedDictionary"
          class="box-card"
          style="overflow: hidden"
        >
          <template #header>
            <div class="card-header">
              <span>{{ selectedDictionary.dicValue }}</span>
              <div class="header-actions">
                <el-button
                  type="primary"
                  size="small"
                  :icon="Edit"
                  @click="handleEditCurrentDic"
                  style="margin-left: 10px"
                >
                  编辑
                </el-button>
              </div>
            </div>
          </template>

          <el-tabs v-model="activeTab" type="border-card">
            <el-tab-pane label="基础信息" name="basic">
              <el-descriptions :column="2" border>
                <el-descriptions-item label="字典编码">
                  <span class="code-field">{{
                    selectedDictionary.dicKey
                  }}</span>
                </el-descriptions-item>
                <el-descriptions-item label="字典名称">
                  <el-tag>{{ selectedDictionary.dicValue }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="创建时间">
                  {{ formatDate(selectedDictionary.createTime) }}
                </el-descriptions-item>
                <el-descriptions-item label="更新时间">
                  {{ formatDate(selectedDictionary.updateTime) }}
                </el-descriptions-item>
                <el-descriptions-item label="排序">
                  {{ selectedDictionary.sort || 0 }}
                </el-descriptions-item>
                <el-descriptions-item label="备注" :span="2">
                  {{ selectedDictionary.remark || "无" }}
                </el-descriptions-item>
              </el-descriptions>
            </el-tab-pane>

            <el-tab-pane label="子项列表" name="children">
              <div class="tab-content">
                <div class="items-header">
                  <h3>字典子项列表</h3>
                  <el-button
                    type="primary"
                    size="small"
                    @click="handleAddChild"
                  >
                    <el-icon><Plus /></el-icon>
                    新增子项
                  </el-button>
                </div>
                <div class="table-container">
                  <el-table
                    :data="selectedDictionary.children"
                    style="width: 100%"
                    stripe
                    height="100%"
                  >
                    <el-table-column prop="dicValue" label="名称" />
                    <el-table-column prop="dicKey" label="编码" />
                    <el-table-column prop="dicDesc" label="描述" />
                    <el-table-column label="操作" width="150">
                      <template #default="{ row }">
                        <el-button
                          type="primary"
                          link
                          size="small"
                          @click="handleEditDic(row)"
                          >编辑</el-button
                        >
                        <el-button
                          type="danger"
                          link
                          size="small"
                          @click="handleDeleteDic(row)"
                          >删除</el-button
                        >
                      </template>
                    </el-table-column>
                  </el-table>
                </div>
              </div>
            </el-tab-pane>
          </el-tabs>
        </el-card>
        <el-empty v-else description="请选择字典项查看详情" />
      </el-col>
    </el-row>
    <AddDicModal
      v-model="showAddDicModal"
      :dic-data="editingDic"
      :parent-id="selectedParentId"
      @save="handleSaveDic"
      @edit="handleEdit"
    />
  </div>
</template>
<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed, type Component } from "vue";
import {
  Collection,
  Search,
  Folder,
  Document,
  Setting,
  Plus,
  MessageBox,
  Edit,
} from "@element-plus/icons-vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  getDicTree,
  saveDic,
  updateDic,
  getDicDataDetail,
  getDicData,
  deleteDic,
} from "@/api/dic";
import AddDicModal from "./AddDicModal.vue"; // 引入新增字典弹框组件

interface DicTree {
  id: number;
  parentId: number | null;
  children?: DicTree[];
  dicKey: string;
  dicValue: string;
  sort: number;
  type?: string;
  remark?: string;
  createTime?: string;
  updateTime?: string;
  desc?: string;
  [key: string]: unknown;
}

interface DicFormPayload {
  id?: number;
  dicKey: string;
  dicValue: string;
  sort: number;
  dicDesc?: string;
  parentId?: number | null;
}

const containerHeight = ref(0);
const searchKeyword = ref("");
const dictionaryTree = ref<DicTree[]>([]);
const selectedDictionary = ref<DicTree | null>(null);
const expandedKeys = ref([1]);
const activeTab = ref("basic"); // 添加 tab 活动状态
const showAddDicModal = ref(false); // 控制新增字典弹框显示
const editingDic = ref<DicFormPayload | null>(null); // 编辑的字典数据
const selectedParentId = ref<number | null>(null); // 选中的父级ID
const newDicKey = ref("");
const treeProps = {
  label: "dicKey",
  children: "children",
};

// 动态计算树形高度
const treeHeight = computed(() => {
  // 直接使用 containerHeight，减去 padding（10px * 2 = 20px）
  return Math.max(containerHeight.value - 20, 300);
});

// 计算容器高度 - 修改为获取 tree-container 的实际高度
const calculateContainerHeight = () => {
  const treeContainer = document.querySelector(".tree-container");
  if (treeContainer) {
    // 直接获取容器的 clientHeight（包含 padding）
    containerHeight.value = treeContainer.clientHeight;
  }
};

const handleResize = () => {
  calculateContainerHeight();
};

onMounted(async () => {
  await fetchDicTree();
  calculateContainerHeight();
  window.addEventListener("resize", handleResize);
});

onUnmounted(() => {
  window.removeEventListener("resize", handleResize);
});

const fetchDicTree = async () => {
  try {
    const res = await getDicTree({ key: searchKeyword.value });
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return;
    }
    dictionaryTree.value = res.data as DicTree[];
  } catch (error) {
    ElMessage.error("获取字典树失败");
  }
};

const handleFilter = () => {
  fetchDicTree();
};

const handleNodeClick = async (raw: unknown) => {
  const data = raw as DicTree;
  try {
    const dicKey = data.dicKey;
    const res = await getDicDataDetail({ dicKey: dicKey });
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return;
    }
    selectedDictionary.value = res.data;
    const children = await getDicData({ dicKey: dicKey });
    if (children.code !== 200) {
      ElMessage.error(children.message);
      return;
    }
    if (selectedDictionary.value) {
      selectedDictionary.value.children = children.data.dicData as DicTree[];
    }
    newDicKey.value = res.data.dicKey;
  } catch (error) {
    ElMessage.error("获取字典树失败");
  } finally {
    activeTab.value = "basic";
  }
};

const handleEditCurrentDic = async () => {
  try {
    const res = await getDicDataDetail({ dicKey: newDicKey.value });
    if (res.code != 200) {
      ElMessage.error(res.message);
      return;
    }
    selectedDictionary.value = res.data as DicTree;
    const children = await getDicData({ dicKey: newDicKey.value });
    if (children.code !== 200) {
      ElMessage.error(children.message);
      return;
    }
    editingDic.value = { ...(res.data as DicFormPayload) };
  } catch (error) {
    ElMessage.error("获取字典数据失败");
  } finally {
    showAddDicModal.value = true;
  }
};

// 获取节点图标
const getNodeIcon = (type: string) => {
  const iconMap: Record<string, Component> = {
    folder: Folder,
    document: Document,
    setting: Setting,
  };
  return iconMap[type] || Document;
};

// 格式化日期
const formatDate = (dateString?: string) => {
  if (!dateString) return "-";
  return new Date(dateString).toLocaleString("zh-CN");
};

const handleCreate = () => {
  editingDic.value = null;
  selectedParentId.value = null;
  showAddDicModal.value = true;
};

const handleAddChild = () => {
  editingDic.value = null;
  selectedParentId.value = selectedDictionary.value?.id || null;
  showAddDicModal.value = true;
};

const handleEditDic = async (dicData: DicTree) => {
  try {
    const res = await getDicDataDetail({ dicKey: dicData.dicKey });
    if (res.code !== 200) {
      ElMessage.error(res.message);
      return;
    }
    editingDic.value = { ...(res.data as DicFormPayload) };
    selectedParentId.value = dicData.parentId;
  } catch (error) {
  } finally {
    showAddDicModal.value = true;
  }
};

const handleSaveDic = async (dicData: DicFormPayload) => {
  // 这里调用 API 保存字典
  try {
    const param = { ...dicData, parentId: selectedParentId.value };
    const res = await saveDic(param);
    if (res.code != 200) {
      ElMessage.error(res.message);
      return;
    }
    ElMessage.success("字典保存成功");
    fetchDicTree();
    fetchDicData();
  } catch (error) {
    console.error("保存字典失败:", error);
    ElMessage.error("保存字典失败");
  } finally {
    showAddDicModal.value = false;
  }
};

const handleEdit = async (dicData: DicFormPayload) => {
  // 这里调用 API 更新字典
  try {
    const param = { ...dicData, parentId: selectedParentId.value };
    const res = await updateDic(param);
    if (res.code != 200) {
      ElMessage.error(res.message);
      return;
    }
    ElMessage.success("字典更新成功");
    fetchDicTree();
    fetchDicData();
  } catch (error) {
    console.error("更新字典失败:", error);
    ElMessage.error("更新字典失败");
  } finally {
    showAddDicModal.value = false;
  }
};

const fetchDicData = async () => {
  try {
    const res = await getDicData({ dicKey: newDicKey.value });
    if (res.code != 200) {
      ElMessage.error(res.message);
      return;
    }
    selectedDictionary.value = res.data as DicTree;
    const children = await getDicData({ dicKey: newDicKey.value });
    if (children.code !== 200) {
      ElMessage.error(children.message);
      return;
    }
    selectedDictionary.value.children = children.data.dicData as DicTree[];
  } catch (error) {
    ElMessage.error("获取字典数据失败");
  }
};

const handleDeleteDic = async (dicData: DicTree) => {
  await ElMessageBox.confirm(
    `确定要删除菜单 "${dicData.dicValue}" 吗？`,
    "确认删除",
    {
      confirmButtonText: "确定",
      cancelButtonText: "取消",
      type: "warning",
    }
  );
  try {
    const res = await deleteDic(dicData);
    if (res.code != 200) {
      ElMessage.error(res.message);
      return;
    }
    ElMessage.success("字典删除成功");
    fetchDicTree();
    fetchDicData();
  } catch (error) {
    console.error("删除字典失败:", error);
    ElMessage.error("删除字典失败");
  }
};
</script>

<style scoped src="./DicTree.css"></style>

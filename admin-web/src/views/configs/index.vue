<template>
  <div class="page-card">
    <h3 class="page-title">运营配置</h3>
    <p class="page-desc">
      大模型 API、地图 Key、提醒与免打扰默认配置（仅管理员可改）
    </p>

    <div class="toolbar">
      <el-button :loading="loading" @click="load">
        <el-icon><Refresh /></el-icon>
        <span>刷新</span>
      </el-button>
      <span class="toolbar-tip">共 {{ list.length }} 项配置</span>
    </div>

    <el-table :data="list" v-loading="loading" border stripe>
      <el-table-column prop="configKey" label="配置键" min-width="220" />
      <el-table-column
        prop="configValue"
        label="配置值"
        min-width="280"
        show-overflow-tooltip
      />
      <el-table-column
        prop="remark"
        label="说明"
        min-width="220"
        show-overflow-tooltip
      />
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="修改配置" width="480px">
      <el-form label-position="top">
        <el-form-item label="配置键">
          <el-input v-model="editing.configKey" disabled />
        </el-form-item>
        <el-form-item label="配置值">
          <el-input v-model="editing.configValue" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save"
          >保存</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh } from '@element-plus/icons-vue';
import http from '@/utils/request';

const list = ref([]);
const loading = ref(false);
const saving = ref(false);
const dialogVisible = ref(false);
const editing = reactive({ configKey: '', configValue: '' });

async function load() {
  loading.value = true;
  try {
    list.value = await http.get('/admin/configs');
  } finally {
    loading.value = false;
  }
}

function openEdit(row) {
  editing.configKey = row.configKey;
  editing.configValue = row.configValue;
  dialogVisible.value = true;
}

async function save() {
  saving.value = true;
  try {
    await http.put(
      `/admin/configs/${encodeURIComponent(editing.configKey)}`,
      null,
      {
        params: { value: editing.configValue }
      }
    );
    ElMessage.success('已保存');
    dialogVisible.value = false;
    load();
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.toolbar-tip {
  font-size: 12px;
  color: var(--wx-text-2);
}
</style>

<template>
  <div class="configs-page">
    <!-- 管理员：API Key 与模型配置（参照 system 项目格式，保持粗野主义视觉风格） -->
    <div v-if="isAdmin" class="page-card" data-test="secret-config-card">
      <div class="head-row">
        <div>
          <h3 class="page-title">API Key 与模型配置</h3>
          <p class="page-desc">
            写入后立即生效并保存到数据库（优先于环境变量）；页面只显示掩码，不回显完整 Key
          </p>
        </div>
        <div class="head-actions">
          <span class="role-pill admin">管理员权限</span>
          <el-button :loading="loading" @click="load">
            <el-icon><Refresh /></el-icon>
            <span>刷新</span>
          </el-button>
        </div>
      </div>

      <div v-if="!groupedItems.length" class="empty-tip">暂无运行时配置</div>
      <div v-else class="group-list">
        <div v-for="grp in groupedItems" :key="grp.group" class="key-group">
          <div class="group-title">{{ grp.group }}</div>
          <div class="key-rows">
            <div
              v-for="item in grp.items"
              :key="item.target"
              class="key-row"
              :data-test="`runtime-row-${item.target}`"
            >
              <span class="key-label">{{ item.label }}</span>
              <span
                class="key-mask"
                :class="{ configured: item.configured }"
              >
                {{
                  item.sensitive
                    ? item.maskedValue || '未配置'
                    : item.value || '未配置'
                }}
              </span>
              <el-input
                v-model="keyForm[item.target]"
                :type="item.sensitive ? 'password' : 'text'"
                :show-password="item.sensitive"
                size="small"
                class="key-input"
                :placeholder="
                  item.sensitive
                    ? `粘贴新的 ${item.label}`
                    : item.placeholder || `输入 ${item.label}`
                "
              />
              <el-button
                size="small"
                type="primary"
                :loading="savingTarget === item.target"
                :disabled="!String(keyForm[item.target] || '').trim()"
                @click="saveRuntimeItem(item)"
              >
                保存
              </el-button>
            </div>
          </div>
        </div>
      </div>

      <p class="config-note">
        密钥保存在 <code>sys_config</code> 表，重启后仍生效；清空输入框不会删除已保存的 Key，如需更换请填入新值并点击保存。
      </p>
    </div>

    <!-- 非管理员：严格隐藏所有 API Key 敏感配置 -->
    <div v-else class="page-card readonly-card" data-test="non-admin-banner">
      <div class="head-row">
        <div>
          <h3 class="page-title">运营配置</h3>
          <p class="page-desc" style="margin-bottom: 0">
            非管理员权限：API Key 等敏感密钥配置已隐藏（共 {{ hiddenSecretCount }} 项受保护），仅展示公开的通用运营配置（只读）。
          </p>
        </div>
        <div class="head-actions">
          <span class="role-pill readonly">只读视图</span>
          <el-button :loading="loading" @click="load">
            <el-icon><Refresh /></el-icon>
            <span>刷新</span>
          </el-button>
        </div>
      </div>
    </div>

    <!-- 通用运营配置表 -->
    <div class="page-card">
      <div class="head-row">
        <div>
          <h3 class="page-title">通用运营配置</h3>
          <p class="page-desc">
            {{
              isAdmin
                ? '提醒、公告及系统参数配置（仅管理员可改；敏感 Key 仅显示掩码）'
                : '公开的系统公告与默认规则（仅管理员可修改）'
            }}
          </p>
        </div>
        <span class="toolbar-tip">共 {{ visibleConfigs.length }} 项配置</span>
      </div>

      <el-table :data="visibleConfigs" v-loading="loading" border stripe>
        <el-table-column prop="configKey" label="配置键" min-width="220" />
        <el-table-column label="配置值" min-width="280" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="isSensitiveKey(row.configKey)" class="table-mask">
              {{ row.configValue || '未配置' }}
            </span>
            <span v-else>{{ row.configValue }}</span>
          </template>
        </el-table-column>
        <el-table-column
          prop="remark"
          label="说明"
          min-width="220"
          show-overflow-tooltip
        />
        <el-table-column v-if="isAdmin" label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" title="修改配置" width="480px">
      <el-form label-position="top">
        <el-form-item label="配置键">
          <el-input v-model="editing.configKey" disabled />
        </el-form-item>
        <el-form-item label="配置值">
          <el-input
            v-if="editing.sensitive"
            v-model="editing.configValue"
            type="password"
            show-password
            placeholder="请输入新的密钥（当前仅展示掩码，不回显完整值）"
          />
          <el-input
            v-else
            v-model="editing.configValue"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveTableConfig">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh } from '@element-plus/icons-vue';
import http from '@/utils/request';

const SENSITIVE_TOKENS = [
  'api-key',
  'api_key',
  'apikey',
  'secret',
  'token',
  'password',
  'access-key',
  'access_key'
];

const list = ref([]);
const runtime = reactive({
  isAdmin: false,
  canManageSecrets: false,
  hiddenSecretCount: 0,
  items: []
});
const keyForm = reactive({});
const savingTarget = ref('');
const loading = ref(false);
const saving = ref(false);
const dialogVisible = ref(false);
const editing = reactive({ configKey: '', configValue: '', sensitive: false });

const isAdmin = computed(
  () => Boolean(runtime.isAdmin) && Boolean(runtime.canManageSecrets)
);

const hiddenSecretCount = computed(() => Number(runtime.hiddenSecretCount || 0));

function isSensitiveKey(key) {
  const lower = String(key || '').toLowerCase();
  return SENSITIVE_TOKENS.some((tok) => lower.includes(tok));
}

const groupedItems = computed(() => {
  const map = new Map();
  for (const item of runtime.items || []) {
    if (!isAdmin.value && item.sensitive) continue;
    const g = item.group || '其他配置';
    if (!map.has(g)) map.set(g, []);
    map.get(g).push(item);
  }
  return Array.from(map.entries()).map(([group, items]) => ({ group, items }));
});

const visibleConfigs = computed(() => {
  const rows = Array.isArray(list.value) ? list.value : [];
  if (isAdmin.value) return rows;
  return rows.filter((row) => !isSensitiveKey(row.configKey));
});

async function load() {
  loading.value = true;
  try {
    const [rt, cfgRows] = await Promise.all([
      http.get('/admin/configs/runtime'),
      http.get('/admin/configs')
    ]);
    runtime.isAdmin = Boolean(rt && rt.isAdmin);
    runtime.canManageSecrets = Boolean(rt && rt.canManageSecrets);
    runtime.hiddenSecretCount = Number((rt && rt.hiddenSecretCount) || 0);
    runtime.items = Array.isArray(rt && rt.items) ? rt.items : [];
    list.value = Array.isArray(cfgRows) ? cfgRows : [];
  } finally {
    loading.value = false;
  }
}

async function saveRuntimeItem(item) {
  const val = String(keyForm[item.target] || '').trim();
  if (!val) {
    ElMessage.warning(`请输入 ${item.label}`);
    return;
  }
  savingTarget.value = item.target;
  try {
    await http.put('/admin/configs/secrets', {
      target: item.target,
      value: val
    });
    keyForm[item.target] = '';
    ElMessage.success(`${item.label} 已保存并立即生效`);
    await load();
  } finally {
    savingTarget.value = '';
  }
}

function openEdit(row) {
  const sensitive = isSensitiveKey(row.configKey);
  editing.configKey = row.configKey;
  editing.sensitive = sensitive;
  editing.configValue = sensitive ? '' : row.configValue;
  dialogVisible.value = true;
}

async function saveTableConfig() {
  const val = String(editing.configValue || '').trim();
  if (editing.sensitive && !val) {
    ElMessage.warning('请输入新的密钥');
    return;
  }
  saving.value = true;
  try {
    await http.put(
      `/admin/configs/${encodeURIComponent(editing.configKey)}`,
      null,
      { params: { value: val } }
    );
    ElMessage.success('已保存');
    dialogVisible.value = false;
    await load();
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<style scoped>
.configs-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}
.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
.role-pill {
  font-family: var(--font-display);
  font-size: 12px;
  font-weight: 800;
  padding: 5px 12px;
  border: 2px solid #000000;
  border-radius: 0;
  white-space: nowrap;
}
.role-pill.admin {
  background: #000000;
  color: #ffffff;
}
.role-pill.readonly {
  background: #ffffff;
  color: #000000;
}
.group-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.key-group {
  border: 2px solid #000000;
  background: #ffffff;
  padding: 14px 16px;
}
.group-title {
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 800;
  color: #000000;
  padding-bottom: 10px;
  margin-bottom: 10px;
  border-bottom: 1.5px solid #000000;
  letter-spacing: 0.4px;
}
.key-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.key-row {
  display: grid;
  grid-template-columns: 160px minmax(150px, 210px) 1fr auto;
  align-items: center;
  gap: 12px;
}
.key-label {
  font-size: 13px;
  font-weight: 700;
  color: #111827;
}
.key-mask {
  font-family: var(--font-display);
  font-size: 12px;
  font-weight: 600;
  color: #6b7280;
  background: #f2f4f8;
  border: 1.5px solid #111827;
  padding: 4px 10px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.key-mask.configured {
  background: #ffffff;
  color: #000000;
  font-weight: 700;
}
.key-input {
  width: 100%;
}
.table-mask {
  font-family: var(--font-display);
  font-weight: 700;
  color: #111827;
}
.config-note {
  margin: 14px 0 0;
  font-size: 12px;
  color: #4b5563;
  line-height: 1.6;
}
.config-note code {
  font-family: var(--font-display);
  background: #f2f4f8;
  border: 1px solid #111827;
  padding: 1px 6px;
}
.readonly-card {
  background: #f8fafd;
}
.empty-tip {
  font-size: 13px;
  color: #6b7280;
  padding: 16px 0;
}
.toolbar-tip {
  font-family: var(--font-display);
  font-size: 12px;
  font-weight: 700;
  color: #111827;
}

@media (max-width: 960px) {
  .key-row {
    grid-template-columns: 1fr;
    gap: 8px;
  }
}
</style>

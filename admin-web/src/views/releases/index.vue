<template>
  <div class="releases-page">
    <el-card shadow="never" class="publish-card">
      <template #header>
        <div class="card-head">
          <div>
            <div class="card-title">发布 APP 新版本（支持自动热更新）</div>
            <div class="card-sub">
              上传 .wgt 增量包后，APP 启动或在线收到推送时将自动下载并热更新重启；上传 .apk 整包将自动拉起系统安装器升级。
            </div>
          </div>
          <el-tag type="warning" effect="dark" round>
            当前线上最高版本码：{{ maxActiveVersionCode || '暂无' }}
          </el-tag>
        </div>
      </template>

      <el-form :model="form" label-width="110px" class="publish-form">
        <el-row :gutter="20">
          <el-col :xs="24" :md="12">
            <el-form-item label="上传安装包">
              <div class="upload-box">
                <el-upload
                  :show-file-list="false"
                  accept=".wgt,.apk"
                  :http-request="handleUpload"
                  :disabled="uploading"
                >
                  <el-button type="primary" :loading="uploading">
                    {{ uploading ? `上传中 ${uploadPercent}%` : '选择 .wgt 或 .apk 文件上传' }}
                  </el-button>
                </el-upload>
                <span class="upload-tip">
                  支持 .wgt（推荐热更新，约 300KB）或 .apk（整包，最大 120MB）
                </span>
              </div>
              <div v-if="form.sha256" class="hash-pill">
                已校验 SHA-256：{{ form.sha256.slice(0, 24) }}...（{{ formatSize(form.fileSize) }}）
              </div>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="包类型">
              <el-radio-group v-model="form.pkgType">
                <el-radio-button value="wgt">WGT 增量热更新</el-radio-button>
                <el-radio-button value="apk">APK 整包安装</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :xs="24" :sm="8">
            <el-form-item label="版本号" required>
              <el-input v-model="form.versionName" placeholder="例如 1.1.1" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="版本码" required>
              <el-input-number
                v-model="form.versionCode"
                :min="1"
                :step="1"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="最低兼容码">
              <el-input-number
                v-model="form.minSupportedVersionCode"
                :min="0"
                :step="1"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="下载地址" required>
          <el-input
            v-model="form.downloadUrl"
            placeholder="上传包后自动填入 /api/app/release/download/...，也可填外部 CDN 地址"
          />
        </el-form-item>

        <el-form-item label="更新说明">
          <el-input
            v-model="form.releaseNotes"
            type="textarea"
            :rows="2"
            placeholder="简述本次修复与新增功能（将展示在 APP 更新弹窗中）"
          />
        </el-form-item>

        <el-row :gutter="20" align="middle">
          <el-col :xs="24" :sm="15">
            <el-form-item label="更新策略">
              <div class="strategy-toggles">
                <div
                  class="strategy-toggle"
                  data-test="force-toggle"
                  :class="{ active: forceSwitch }"
                  @click="forceSwitch = !forceSwitch"
                >
                  <el-switch
                    v-model="forceSwitch"
                    aria-label="强制更新"
                    @click.stop
                  />
                  <div class="strategy-meta">
                    <span class="strategy-label">{{
                      forceSwitch ? '强制更新' : '可选更新'
                    }}</span>
                    <span class="strategy-state">{{
                      forceSwitch ? '已开启' : '已关闭'
                    }}</span>
                  </div>
                </div>
                <div
                  class="strategy-toggle"
                  data-test="notify-toggle"
                  :class="{ active: form.notifyOnline }"
                  @click="form.notifyOnline = !form.notifyOnline"
                >
                  <el-switch
                    v-model="form.notifyOnline"
                    aria-label="立即推送在线 APP 检查更新"
                    @click.stop
                  />
                  <div class="strategy-meta">
                    <span class="strategy-label">立即推送在线 APP 检查更新</span>
                    <span class="strategy-state">{{
                      form.notifyOnline ? '已开启' : '已关闭'
                    }}</span>
                  </div>
                </div>
              </div>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="9" class="submit-col">
            <el-button @click="resetForm">重置</el-button>
            <el-button
              type="primary"
              :loading="publishing"
              @click="handlePublish"
            >
              立即发布新版本
            </el-button>
          </el-col>
        </el-row>
      </el-form>
    </el-card>

    <el-card shadow="never" class="list-card">
      <template #header>
        <div class="card-head">
          <div class="card-title">历史发布版本（共 {{ total }} 条）</div>
          <el-button size="small" @click="load">刷新列表</el-button>
        </div>
      </template>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column label="版本" width="130">
          <template #default="{ row }">
            <div class="ver-name">v{{ row.versionName }}</div>
            <div class="ver-code">Code: {{ row.versionCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="包类型" width="125">
          <template #default="{ row }">
            <el-tag :type="row.pkgType === 'wgt' ? 'warning' : 'info'" size="small">
              {{ row.pkgType === 'wgt' ? 'WGT 热更新' : 'APK 整包' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新说明" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.releaseNotes || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="包大小" width="105">
          <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
        </el-table-column>
        <el-table-column label="策略" width="110">
          <template #default="{ row }">
            <el-tag :type="row.forceUpdate === 1 ? 'danger' : 'info'" size="small">
              {{ row.forceUpdate === 1 ? '强制更新' : '可选更新' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '已发布' : '已下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="185" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="downloadPkg(row)">
              下载
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="warning"
              size="small"
              @click="toggleStatus(row, 0)"
            >
              下架回滚
            </el-button>
            <el-button
              v-else
              link
              type="success"
              size="small"
              @click="toggleStatus(row, 1)"
            >
              重新上架
            </el-button>
            <el-button
              v-if="row.status !== 1"
              link
              type="danger"
              size="small"
              @click="removeRow(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="current"
          :page-size="size"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { releaseApi } from '@/api/release';

const loading = ref(false);
const uploading = ref(false);
const uploadPercent = ref(0);
const publishing = ref(false);
const rows = ref([]);
const total = ref(0);
const current = ref(1);
const size = 10;

const form = reactive({
  platform: 'android',
  versionName: '1.1.1',
  versionCode: 111,
  pkgType: 'wgt',
  downloadUrl: '',
  fileSize: 0,
  sha256: '',
  releaseNotes: '',
  minSupportedVersionCode: 0,
  notifyOnline: true
});

const forceSwitch = ref(false);

const maxActiveVersionCode = computed(() => {
  const active = rows.value.filter((r) => r.status === 1);
  if (active.length === 0) return 0;
  return Math.max(...active.map((r) => Number(r.versionCode || 0)));
});

function formatDateTime(val) {
  if (!val) return '-';
  return String(val).replace('T', ' ').slice(0, 19);
}

function formatSize(bytes) {
  const n = Number(bytes || 0);
  if (n <= 0) return '-';
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / (1024 * 1024)).toFixed(2)} MB`;
}

function suggestNextVersion() {
  const maxCode = rows.value.reduce(
    (acc, r) => Math.max(acc, Number(r.versionCode || 0)),
    110
  );
  form.versionCode = maxCode + 1;
  const major = Math.floor(form.versionCode / 100);
  const minor = Math.floor((form.versionCode % 100) / 10);
  const patch = form.versionCode % 10;
  form.versionName = `${major}.${minor}.${patch}`;
}

async function load() {
  loading.value = true;
  try {
    const res = await releaseApi.list({ current: current.value, size });
    rows.value = (res && res.records) || [];
    total.value = (res && res.total) || 0;
    if (!form.downloadUrl) {
      suggestNextVersion();
    }
  } finally {
    loading.value = false;
  }
}

async function handleUpload({ file }) {
  uploading.value = true;
  uploadPercent.value = 0;
  try {
    const res = await releaseApi.uploadPackage(file, (pct) => {
      uploadPercent.value = pct;
    });
    form.pkgType = res.pkgType || form.pkgType;
    form.downloadUrl = res.downloadUrl || '';
    form.fileSize = res.fileSize || 0;
    form.sha256 = res.sha256 || '';
    ElMessage.success(`安装包上传成功（${formatSize(res.fileSize)}）`);
  } finally {
    uploading.value = false;
  }
}

function resetForm() {
  form.downloadUrl = '';
  form.fileSize = 0;
  form.sha256 = '';
  form.releaseNotes = '';
  form.minSupportedVersionCode = 0;
  form.notifyOnline = true;
  forceSwitch.value = false;
  suggestNextVersion();
}

async function handlePublish() {
  if (!form.versionName.trim()) {
    ElMessage.warning('请填写版本号');
    return;
  }
  if (!form.downloadUrl.trim()) {
    ElMessage.warning('请先上传 .wgt/.apk 安装包或填写下载地址');
    return;
  }
  publishing.value = true;
  try {
    await releaseApi.publish({
      ...form,
      forceUpdate: forceSwitch.value ? 1 : 0
    });
    ElMessage.success(`已发布 v${form.versionName}，APP 客户端将自动检测更新`);
    resetForm();
    load();
  } finally {
    publishing.value = false;
  }
}

async function toggleStatus(row, nextStatus) {
  const action = nextStatus === 1 ? '重新上架' : '下架回滚';
  await ElMessageBox.confirm(
    `确定${action}版本 v${row.versionName}（Code: ${row.versionCode}）？`,
    '版本状态变更',
    { type: 'warning' }
  );
  await releaseApi.updateStatus(row.id, nextStatus);
  ElMessage.success(`已${action}`);
  load();
}

async function removeRow(row) {
  await ElMessageBox.confirm(
    `确定删除已下架版本 v${row.versionName}？`,
    '删除确认',
    { type: 'warning' }
  );
  await releaseApi.remove(row.id);
  ElMessage.success('已删除');
  load();
}

function downloadPkg(row) {
  if (!row.downloadUrl) return;
  window.open(row.downloadUrl, '_blank');
}

onMounted(load);
</script>

<style scoped>
.releases-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.card-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--wx-text-1);
}
.card-sub {
  margin-top: 4px;
  font-size: 13px;
  color: var(--wx-text-3);
}
.upload-box {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.upload-tip {
  font-size: 12px;
  color: var(--wx-text-3);
}
.hash-pill {
  margin-top: 8px;
  font-size: 12px;
  font-family: var(--font-display);
  color: #111827;
  background: #ffffff;
  border: 1.5px solid #111827;
  padding: 4px 10px;
  border-radius: 0;
  display: inline-block;
}
.strategy-toggles {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}
.strategy-toggle {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 8px 14px;
  background: #ffffff;
  color: #000000;
  border: 2px solid #000000;
  border-radius: 0;
  cursor: pointer;
  user-select: none;
  transition: background-color 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}
.strategy-toggle:hover {
  box-shadow: 3px 3px 0 #000000;
}
.strategy-toggle.active {
  background: #000000;
  color: #ffffff;
  border-color: #000000;
  box-shadow: 4px 4px 0 rgba(0, 0, 0, 0.22);
}
.strategy-toggle.active :deep(.el-switch .el-switch__core) {
  background: #000000;
  border-color: #ffffff;
}
.strategy-toggle.active :deep(.el-switch.is-checked .el-switch__core .el-switch__action) {
  background: #ffffff;
}
.strategy-meta {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.strategy-label {
  font-size: 13px;
  font-weight: 700;
  line-height: 1.2;
}
.strategy-state {
  font-family: var(--font-display);
  font-size: 11px;
  font-weight: 800;
  padding: 2px 6px;
  border: 1.5px solid currentColor;
  line-height: 1.2;
}
.submit-col {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
.ver-name {
  font-weight: 700;
  color: var(--wx-text-1);
}
.ver-code {
  font-size: 12px;
  color: var(--wx-text-3);
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>

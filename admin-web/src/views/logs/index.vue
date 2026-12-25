<template>
  <div class="page-card">
    <h3 class="page-title">访问日志</h3>
    <p class="page-desc">
      好友查看、跨应用读取、链接复制等敏感操作全程留痕，用于合规审计
    </p>

    <div class="toolbar">
      <el-button :loading="loading" @click="load">
        <el-icon><Refresh /></el-icon>
        <span>刷新</span>
      </el-button>
      <span class="toolbar-tip">共 {{ total }} 条留痕记录</span>
    </div>

    <el-table :data="list" v-loading="loading" border stripe>
      <el-table-column type="index" :index="rowIndex" label="序号" width="76" />
      <el-table-column prop="userId" label="被访问者" width="100" />
      <el-table-column prop="visitorId" label="访问者" width="100" />
      <el-table-column label="动作" width="140">
        <template #default="{ row }">
          <el-tag size="small" :type="actionType(row.action)">{{ actionText(row.action) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="targetType" label="目标类型" width="110" />
      <el-table-column prop="detail" label="详情" min-width="200" show-overflow-tooltip />
      <el-table-column prop="ip" label="IP" width="140" />
      <el-table-column prop="createTime" label="时间" min-width="170" />
    </el-table>

    <el-pagination
      class="pagination"
      background
      layout="total, prev, pager, next"
      :total="total"
      :current-page="current"
      :page-size="size"
      @current-change="onPageChange"
    />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import http from '@/utils/request'

const list = ref([])
const total = ref(0)
const current = ref(1)
const size = ref(10)
const loading = ref(false)

const ACTION_TEXT = {
  read_busy: '查看忙闲',
  read_detail: '查看行程',
  read_remark: '查看备注',
  copy_schedule: '复制行程',
  share_send: '发送行程链接',
  notification_read: '读取通知'
}

function rowIndex(index) {
  return (current.value - 1) * size.value + index + 1
}

function actionText(action) {
  return ACTION_TEXT[action] || action || '-'
}

function actionType(action) {
  if (action === 'read_remark' || action === 'copy_schedule') return 'warning'
  if (action === 'read_detail') return 'success'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const page = await http.get('/admin/logs', {
      params: { current: current.value, size: size.value }
    })
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

function onPageChange(page) {
  current.value = page
  load()
}

onMounted(load)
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
.pagination {
  margin-top: 18px;
  justify-content: flex-end;
}
</style>

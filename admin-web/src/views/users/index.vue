<template>
  <div class="page-card">
    <h3 class="page-title">用户管理</h3>
    <p class="page-desc">查看注册用户信息与账号状态（后台只读）</p>

    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索手机号 / 昵称"
        clearable
        style="width: 260px"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <el-button :loading="loading" @click="load">
        <el-icon><Refresh /></el-icon>
        <span>刷新</span>
      </el-button>
    </div>

    <el-table :data="list" v-loading="loading" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="phone" label="手机号" width="140" />
      <el-table-column prop="nickname" label="昵称" width="140" />
      <el-table-column label="角色" width="100" align="center" header-align="center">
        <template #default="{ row }">
          <div class="cell-center">
            <el-tag :type="row.role === 1 ? 'warning' : 'info'" size="small">
              {{ row.role === 1 ? '管理员' : '普通用户' }}
            </el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center" header-align="center">
        <template #default="{ row }">
          <div class="cell-center">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '正常' : '禁用' }}
            </el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="注册时间" min-width="170" />
      <el-table-column prop="lastLoginTime" label="最近登录" min-width="170" />
    </el-table>

    <el-pagination
      class="pagination"
      background
      layout="total, prev, pager, next, sizes"
      :total="total"
      :current-page="current"
      :page-size="size"
      :page-sizes="[10, 20, 50]"
      @current-change="onPageChange"
      @size-change="onSizeChange"
    />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue';
import { Refresh } from '@element-plus/icons-vue';
import http from '@/utils/request';

const list = ref([]);
const total = ref(0);
const current = ref(1);
const size = ref(10);
const keyword = ref('');
const loading = ref(false);

async function load() {
  loading.value = true;
  try {
    const page = await http.get('/admin/users', {
      params: {
        // 去掉首尾空格，避免复制粘贴带空格时查不到数据
        keyword: keyword.value.trim() || undefined,
        current: current.value,
        size: size.value
      }
    });
    list.value = page.records || [];
    total.value = page.total || 0;
  } finally {
    loading.value = false;
  }
}

function search() {
  current.value = 1;
  load();
}

function reset() {
  keyword.value = '';
  current.value = 1;
  load();
}

function onPageChange(page) {
  current.value = page;
  load();
}

function onSizeChange(val) {
  size.value = val;
  current.value = 1;
  load();
}

onMounted(load);
</script>

<style scoped>
.cell-center {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
}
.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}
.pagination {
  margin-top: 18px;
  justify-content: flex-end;
}
</style>

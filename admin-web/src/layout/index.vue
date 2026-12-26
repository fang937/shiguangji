<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '68px' : '232px'" class="aside">
      <div class="brand" :class="{ mini: collapsed }">
        <div class="brand-logo">拾</div>
        <div v-show="!collapsed" class="brand-text">
          <div class="brand-name">拾光集 · 智感日程</div>
          <div class="brand-sub">运营与审计后台</div>
        </div>
      </div>

      <el-menu
        :default-active="activeMenu"
        :collapse="collapsed"
        :collapse-transition="false"
        router
        class="menu"
      >
        <el-menu-item index="/dashboard">
          <el-icon><DataAnalysis /></el-icon>
          <template #title>数据看板</template>
        </el-menu-item>
        <el-menu-item index="/users">
          <el-icon><User /></el-icon>
          <template #title>用户管理</template>
        </el-menu-item>
        <el-menu-item index="/logs">
          <el-icon><DocumentChecked /></el-icon>
          <template #title>访问日志</template>
        </el-menu-item>
        <el-menu-item index="/configs">
          <el-icon><Setting /></el-icon>
          <template #title>运营配置</template>
        </el-menu-item>
        <el-menu-item index="/releases">
          <el-icon><UploadFilled /></el-icon>
          <template #title>版本发布</template>
        </el-menu-item>
      </el-menu>

      <div v-show="!collapsed" class="aside-footer">
        <span class="dot"></span>隐私合规 · 全程留痕
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-button
            link
            class="collapse-btn"
            :title="collapsed ? '展开菜单' : '收起菜单'"
            @click="collapsed = !collapsed"
          >
            <el-icon :size="18">
              <Expand v-if="collapsed" />
              <Fold v-else />
            </el-icon>
          </el-button>
          <div class="header-title">{{ pageTitle }}</div>
        </div>

        <div class="header-right">
          <div class="admin-chip">
            <div class="avatar">{{ initial }}</div>
            <span class="admin-name">{{ user.nickname || '管理员' }}</span>
            <el-tag size="small" :type="user.role === 1 ? 'warning' : 'info'">
              {{ user.role === 1 ? '管理员' : '普通用户' }}
            </el-tag>
          </div>
          <el-button link type="danger" @click="logout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  DataAnalysis,
  DocumentChecked,
  Expand,
  Fold,
  Setting,
  UploadFilled,
  User
} from '@element-plus/icons-vue';

const route = useRoute();
const router = useRouter();
const user = ref(JSON.parse(localStorage.getItem('admin_user') || '{}'));
const collapsed = ref(false);

const activeMenu = computed(() => route.path);
const pageTitle = computed(() => route.meta.title || '管理后台');
const initial = computed(() => (user.value.nickname || '管').slice(0, 1));

function onResize() {
  collapsed.value = window.innerWidth < 1100;
}

function logout() {
  localStorage.removeItem('satoken');
  localStorage.removeItem('admin_user');
  router.replace('/login');
}

onMounted(() => {
  onResize();
  window.addEventListener('resize', onResize);
});

onBeforeUnmount(() => window.removeEventListener('resize', onResize));
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: #ffffff;
  border-right: 1px solid var(--wx-line);
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 22px 20px;
  border-bottom: 1px solid var(--wx-line);
}
.brand.mini {
  justify-content: center;
  padding: 22px 0;
}
.brand-logo {
  flex: none;
  width: 42px;
  height: 42px;
  border-radius: 13px;
  background: linear-gradient(135deg, #18181b 0%, #2b2b31 100%);
  color: #fbbf24;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 700;
  box-shadow: 0 6px 16px rgba(24, 24, 27, 0.22);
}
.brand-text {
  overflow: hidden;
  white-space: nowrap;
}
.brand-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--wx-text-1);
}
.brand-sub {
  font-size: 12px;
  color: var(--wx-text-3);
  margin-top: 2px;
}
.menu {
  border-right: none;
  padding: 12px 10px;
  flex: 1;
  overflow-y: auto;
}
.menu :deep(.el-menu-item) {
  border-radius: 10px;
  margin-bottom: 6px;
  height: 46px;
  line-height: 46px;
  color: var(--wx-text-2);
}
.menu :deep(.el-menu-item:hover) {
  background: #f7f7f8;
  color: var(--wx-text-1);
}
.menu :deep(.el-menu-item.is-active) {
  background: #fffbeb;
  color: #b45309;
  font-weight: 600;
}
.aside-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 16px 20px;
  border-top: 1px solid var(--wx-line);
  font-size: 12px;
  color: var(--wx-text-3);
  white-space: nowrap;
}
.aside-footer .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #d97706;
}
.header {
  background: #ffffff;
  border-bottom: 1px solid var(--wx-line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
}
.collapse-btn {
  color: var(--wx-text-2);
}
.header-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--wx-text-1);
}
.header-right {
  display: flex;
  align-items: center;
  gap: 18px;
}
.admin-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 12px 4px 6px;
  background: #f8f8fa;
  border: 1px solid var(--wx-line);
  border-radius: 999px;
}
.avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: linear-gradient(135deg, #18181b 0%, #2b2b31 100%);
  color: #fbbf24;
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.admin-name {
  color: var(--wx-text-1);
  font-size: 13px;
  font-weight: 500;
}
.main {
  background: var(--wx-bg);
  padding: 22px 24px;
}
</style>

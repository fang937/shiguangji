<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="aside">
      <div class="brand" :class="{ mini: collapsed }">
        <div class="brand-logo">SS</div>
        <div v-show="!collapsed" class="brand-text">
          <div class="brand-name">智能行程协同</div>
          <div class="brand-sub">管理后台</div>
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
      </el-menu>

      <div v-show="!collapsed" class="aside-footer">
        <span class="dot"></span>敏感操作全程留痕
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
  border-bottom: 1px solid #f0f0f0;
}
.brand.mini {
  justify-content: center;
  padding: 22px 0;
}
.brand-logo {
  flex: none;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  background: linear-gradient(135deg, #07c160 0%, #38d48a 100%);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
}
.brand-text {
  overflow: hidden;
  white-space: nowrap;
}
.brand-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--wx-text-1);
}
.brand-sub {
  font-size: 12px;
  color: var(--wx-text-2);
}
.menu {
  border-right: none;
  padding: 10px;
  flex: 1;
  overflow-y: auto;
}
.menu :deep(.el-menu-item) {
  border-radius: 8px;
  margin-bottom: 4px;
  color: var(--wx-text-1);
}
.menu :deep(.el-menu-item:hover) {
  background: #f7f7f7;
}
.menu :deep(.el-menu-item.is-active) {
  background: var(--wx-green-tint);
  color: var(--wx-green);
  font-weight: 600;
}
.aside-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 20px;
  border-top: 1px solid #f0f0f0;
  font-size: 12px;
  color: var(--wx-text-3);
  white-space: nowrap;
}
.aside-footer .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--wx-green);
}
.header {
  background: #ffffff;
  border-bottom: 1px solid var(--wx-line);
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.collapse-btn {
  color: var(--wx-text-2);
}
.header-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--wx-text-1);
}
.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}
.admin-chip {
  display: flex;
  align-items: center;
  gap: 8px;
}
.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(135deg, #07c160 0%, #38d48a 100%);
  color: #ffffff;
  font-size: 14px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}
.admin-name {
  color: var(--wx-text-1);
  font-size: 13px;
}
.main {
  background: var(--wx-bg);
  padding: 20px;
}
</style>

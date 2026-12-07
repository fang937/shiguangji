<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="brand">
        <div class="brand-logo">SS</div>
        <div>
          <div class="brand-name">智能行程协同</div>
          <div class="brand-sub">管理后台</div>
        </div>
      </div>
      <el-menu :default-active="activeMenu" router class="menu">
        <el-menu-item index="/dashboard">数据看板</el-menu-item>
        <el-menu-item index="/users">用户管理</el-menu-item>
        <el-menu-item index="/logs">访问日志</el-menu-item>
        <el-menu-item index="/configs">运营配置</el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-title">{{ pageTitle }}</div>
        <div class="header-right">
          <span class="admin-name">{{ user.nickname || '管理员' }}</span>
          <el-button link type="danger" @click="logout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';

const route = useRoute();
const router = useRouter();
const user = ref(JSON.parse(localStorage.getItem('admin_user') || '{}'));

const activeMenu = computed(() => route.path);
const pageTitle = computed(() => route.meta.title || '管理后台');

function logout() {
  localStorage.removeItem('satoken');
  localStorage.removeItem('admin_user');
  router.replace('/login');
}
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: #ffffff;
  border-right: 1px solid #e6eaf2;
  display: flex;
  flex-direction: column;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 22px 20px;
  border-bottom: 1px solid #eef1f7;
}
.brand-logo {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  background: #2f6bff;
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
}
.brand-name {
  font-size: 15px;
  font-weight: 600;
}
.brand-sub {
  font-size: 12px;
  color: #6b7686;
}
.menu {
  border-right: none;
  padding: 10px;
}
.header {
  background: #ffffff;
  border-bottom: 1px solid #e6eaf2;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-title {
  font-size: 16px;
  font-weight: 600;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}
.admin-name {
  color: #6b7686;
  font-size: 13px;
}
.main {
  background: #f5f7fb;
  padding: 20px;
}
</style>

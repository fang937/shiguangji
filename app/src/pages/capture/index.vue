<template>
  <view class="page">
    <view class="card">
      <view class="row-between">
        <view>
          <view class="title">通知抓取总开关</view>
          <view class="muted mt-s">关闭后不再读取任何应用通知</view>
        </view>
        <switch :checked="running" color="#f2664c" @change="toggleRunning" />
      </view>
      <view class="btn-ghost mt" @click="simulate">模拟一条通知（演示）</view>
    </view>

    <view class="card">
      <view class="title">应用级授权</view>
      <view class="muted mt-s">
        默认不读取任何应用。可单独授权某一款
        APP，随时关闭即撤回；不涉及读取聊天记录、相册等其它数据。
      </view>
      <view v-for="app in apps" :key="app.pkg" class="app-row">
        <view class="app-main">
          <view class="app-name">{{ app.name }}</view>
          <view class="muted">{{ app.pkg }}</view>
        </view>
        <switch
          :checked="app.enabled"
          color="#f2664c"
          @change="(e) => toggleApp(app, e.detail.value)"
        />
      </view>
      <view class="btn-ghost mt" @click="revokeAllApps">一键撤回全部授权</view>
    </view>

    <view class="card">
      <view class="row-between">
        <view class="title">抓取留痕</view>
        <text class="link" @click="clearAll">清空记录</text>
      </view>
      <view class="muted mt-s"
        >每次读取仅记录应用、标题与摘要，可随时一键清空，云端同步删除。</view
      >
      <view v-if="logs.length === 0" class="empty">暂无抓取记录</view>
      <view v-for="(log, index) in logs" :key="index" class="log-row">
        <view class="row-between">
          <text class="log-app">{{ log.appName }}</text>
          <text class="muted">{{ formatTime(log.time) }}</text>
        </view>
        <view class="log-content"
          >{{ log.title ? `${log.title}：` : '' }}{{ log.content }}</view
        >
      </view>
    </view>

    <view class="card tip-card">
      <view class="title">真机使用说明</view>
      <view class="sub mt-s"
        >· 首次使用需在系统设置中开启本应用的无障碍服务；</view
      >
      <view class="sub">· 部分定制 ROM 会清理后台，请将本应用加入白名单；</view>
      <view class="sub"
        >· 当前演示环境为模拟通知，真机由 UTS 无障碍插件读取通知栏。</view
      >
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app';
import {
  clearLogs,
  enabledCount,
  getLogs,
  isRunning,
  listApps,
  revokeAll,
  setAppEnabled,
  simulateNotice,
  startCapture,
  stopCapture
} from '@/services/capture';

const running = ref(false);
const apps = ref([]);
const logs = ref([]);

function load() {
  running.value = isRunning();
  apps.value = listApps();
  logs.value = getLogs();
}

function toggleRunning(e) {
  if (e.detail.value) {
    startCapture();
    running.value = true;
    uni.showToast({ title: '已开启抓取', icon: 'none' });
  } else {
    stopCapture();
    running.value = false;
    uni.showToast({ title: '已停止抓取', icon: 'none' });
  }
}

function toggleApp(app, enabled) {
  setAppEnabled(app.pkg, enabled);
  apps.value = listApps();
  uni.showToast({
    title: enabled ? `已授权 ${app.name}` : `已撤回 ${app.name}`,
    icon: 'none'
  });
}

async function revokeAllApps() {
  const res = await uni.showModal({
    title: '撤回全部授权',
    content: '撤回后将停止读取所有应用通知，确定继续？'
  });
  if (!res.confirm) return;
  revokeAll();
  apps.value = listApps();
  uni.showToast({ title: '已撤回全部授权', icon: 'none' });
}

function simulate() {
  if (!running.value) {
    uni.showToast({ title: '请先开启抓取总开关', icon: 'none' });
    return;
  }
  if (enabledCount() === 0) {
    uni.showToast({ title: '请先授权至少一个应用', icon: 'none' });
    return;
  }
  simulateNotice();
}

async function clearAll() {
  const res = await uni.showModal({
    title: '清空抓取记录',
    content: '将同时删除本机与云端的通知读取留痕，确定继续？'
  });
  if (!res.confirm) return;
  await clearLogs();
  logs.value = [];
  uni.showToast({ title: '已清空', icon: 'success' });
}

function formatTime(time) {
  if (!time) return '';
  const d = new Date(time);
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

onLoad(() => {
  uni.$on('capture_log', load);
});
onShow(load);
onUnload(() => {
  uni.$off('capture_log', load);
});
</script>

<style scoped>
.mt {
  margin-top: 20rpx;
}
.mt-s {
  margin-top: 8rpx;
}
.link {
  color: #d9483b;
  font-size: 26rpx;
}
.app-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 22rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.app-row:last-of-type {
  border-bottom: none;
}
.app-name {
  font-size: 28rpx;
  font-weight: 500;
}
.log-row {
  padding: 20rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.log-row:last-child {
  border-bottom: none;
}
.log-app {
  font-size: 26rpx;
  font-weight: 600;
  color: #f2664c;
}
.log-content {
  font-size: 26rpx;
  color: #4a5464;
  margin-top: 8rpx;
}
.tip-card {
  margin-bottom: 60rpx;
}
</style>

<template>
  <view class="page">
    <view class="card">
      <view class="row-between">
        <view>
          <view class="title">通知抓取总开关</view>
          <view class="muted mt-s">关闭后不再读取任何应用通知</view>
        </view>
        <CubicSwitch :checked="running" @change="toggleRunning" />
      </view>
      <view v-if="status === 'missing'" class="muted mt-s">
        当前安装包未包含 Android 通知服务。请安装带有通知服务的完整 APK，热更新无法添加此服务。
      </view>
      <view v-else-if="status === 'permission'" class="muted mt-s">
        系统通知服务尚未连接。请授予「拾光集日程通知」通知使用权，返回后再开启总开关。
        <view class="btn-text mt" @click="openListenerSettings">打开通知使用权设置</view>
      </view>
      <view v-else-if="status === 'ready'" class="muted mt-s">
        {{ running ? '通知服务已连接，仅处理下方已授权的应用。' : '系统服务可用，当前未抓取。' }}
        <view class="btn-text mt" @click="openListenerSettings">管理系统授权</view>
      </view>
      <view v-if="status === 'demo'" class="btn-17 mt" @click="simulate">
        <view class="text-container">
          <text class="text">模拟一条通知（演示）</text>
        </view>
      </view>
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
        <CubicSwitch
          :checked="app.enabled"
          @change="(v) => toggleApp(app, v)"
        />
      </view>
      <view class="btn-17 mt" @click="revokeAllApps">
        <view class="text-container">
          <text class="text">一键撤回全部授权</text>
        </view>
      </view>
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
      <view class="title">使用说明</view>
      <view class="sub mt-s"
        >{{ status === 'demo' ? '网页端仅支持模拟通知，不会读取设备通知。' : '仅处理开启后收到的新通知。应用进程停止期间无法处理，重新打开后恢复。' }}</view
      >
      <view class="sub">通知正文将发往服务端进行 AI 日程解析。请只授权有日程需求的应用。</view>
      <view class="sub"
        >· 仅在您主动开启对应应用开关后才会读取通知标题与摘要，随时可撤回。</view
      >
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { listenerStatus, openListenerSettings } from '@/services/notification';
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
import CubicSwitch from '@/components/CubicSwitch.vue';

const running = ref(false);
const status = ref(listenerStatus());
const apps = ref([]);
const logs = ref([]);

function load() {
  status.value = listenerStatus();
  running.value = isRunning();
  apps.value = listApps();
  logs.value = getLogs();
}

async function toggleRunning(value) {
  load();
  if (value) {
    if (status.value === 'missing') {
      uni.showToast({ title: '需安装含通知服务的完整 APK', icon: 'none' });
      return;
    }
    if (status.value === 'permission') {
      const { confirm } = await uni.showModal({
        title: '需要系统通知使用权',
        content: '允许后仍需手动开启总开关，并逐一选择应用。已选择应用的通知正文将送至服务端解析为日程。',
        confirmText: '去设置'
      });
      if (confirm) openListenerSettings();
      return;
    }
    if (status.value !== 'demo') {
      const { confirm } = await uni.showModal({
        title: '开启通知抓取？',
        content: '仅处理你选中的应用。通知标题和摘要会保留记录，正文将发送至服务端进行 AI 解析，可能自动创建待办。你可随时关闭并清空记录。',
        confirmText: '同意开启'
      });
      if (!confirm) return;
    }
    running.value = startCapture();
    uni.showToast({ title: running.value ? '已开启抓取' : '监听未启动，请检查系统授权', icon: 'none' });
  } else {
    stopCapture();
    running.value = false;
    uni.showToast({ title: '已停止抓取', icon: 'none' });
  }
}

function toggleApp(app, enabled) {
  setAppEnabled(app.pkg, enabled);
  running.value = isRunning();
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
.link {
  color: #dc2626;
  font-family: var(--font-display);
  font-size: 25rpx;
  font-weight: 700;
}
.app-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20rpx 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.16);
}
.app-row:last-of-type {
  border-bottom: none;
}
.app-name {
  font-size: 29rpx;
  font-weight: 700;
  color: #000;
}
.log-row {
  padding: 18rpx 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.12);
}
.log-row:last-child {
  border-bottom: none;
}
.log-app {
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 700;
  color: #000;
}
.log-content {
  font-size: 26rpx;
  color: #4b5563;
  margin-top: 8rpx;
}
.tip-card {
  margin-bottom: 60rpx;
}
</style>

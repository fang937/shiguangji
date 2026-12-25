<template>
  <view class="page home">
    <view class="hero-panel">
      <view class="topbar">
        <view class="topbar-main">
          <view class="greeting">
            {{ greeting }}，{{ user.nickname || '同学' }}
          </view>
          <view class="date">{{ todayLabel }}</view>
        </view>
        <view class="top-actions">
          <view class="bell-btn" @click="go('/pages/message/index')">
            <text class="bell-text">消息</text>
            <text v-if="unreadTotal > 0" class="bell-badge">
              {{ unreadTotal > 99 ? '99+' : unreadTotal }}
            </text>
          </view>
          <view class="avatar" @click="go('/pages/mine/index')">
            {{ (user.nickname || 'U').slice(0, 1) }}
          </view>
        </view>
      </view>

      <view class="metrics">
        <view class="metric" @click="go('/pages/todo/list')">
          <view class="metric-value">{{ stats.todoCount }}</view>
          <view class="metric-label">待办事项</view>
        </view>
        <view class="metric-divider"></view>
        <view class="metric" @click="go('/pages/schedule/index')">
          <view class="metric-value">{{ stats.scheduleCount }}</view>
          <view class="metric-label">今日行程</view>
        </view>
        <view class="metric-divider"></view>
        <view class="metric" @click="go('/pages/schedule/index')">
          <view class="metric-value">{{ stats.busyMinute }}</view>
          <view class="metric-label">忙碌分钟</view>
        </view>
      </view>
    </view>

    <view
      v-if="unreadShareCount > 0"
      class="share-alert"
      @click="go('/pages/message/index?type=share')"
    >
      <view class="share-alert-dot"></view>
      <text class="share-alert-text">
        你有 {{ unreadShareCount }} 条好友发来的行程分享，点击立即查看导入
      </text>
      <text class="share-alert-go">查看 ›</text>
    </view>

    <view class="section-head">
      <text class="section-name">快捷操作</text>
    </view>
    <view class="quick-grid">
      <view class="quick-item" @click="go('/pages/todo/parse')">
        <view class="quick-icon q-blue">AI</view>
        <text class="quick-label">解析通知</text>
      </view>
      <view class="quick-item" @click="go('/pages/schedule/plan')">
        <view class="quick-icon q-indigo">排</view>
        <text class="quick-label">智能排程</text>
      </view>
      <view class="quick-item" @click="go('/pages/friend/contacts')">
        <view class="quick-icon q-emerald">通</view>
        <text class="quick-label">通讯录好友</text>
      </view>
      <view class="quick-item" @click="go('/pages/todo/edit')">
        <view class="quick-icon q-amber">+</view>
        <text class="quick-label">新建待办</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">今日行程</text>
      <text class="btn-text" @click="go('/pages/schedule/index')">全部</text>
    </view>
    <view class="card">
      <view v-if="schedules.length === 0" class="empty">
        今天还没有行程，试试 AI 智能排程
      </view>
      <view
        v-for="item in schedules"
        :key="item.id"
        class="cell schedule-item"
        @click="go('/pages/schedule/index')"
      >
        <view class="time-col">
          <text class="time">{{ formatClock(item.startTime) }}</text>
          <text class="time-end">{{ formatClock(item.endTime) }}</text>
        </view>
        <view class="timeline-bar"></view>
        <view class="cell-main">
          <view class="cell-title line-clamp">{{ item.title }}</view>
          <view class="cell-desc">{{ item.location || '未填写地点' }}</view>
        </view>
        <text v-if="item.hardConstraint === 1" class="tag info">锁定</text>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">待办速览</text>
      <text class="btn-text" @click="go('/pages/todo/list')">全部</text>
    </view>
    <view class="card">
      <view v-if="todos.length === 0" class="empty">暂无待办</view>
      <view
        v-for="todo in todos"
        :key="todo.id"
        class="cell"
        @click="goTodo(todo.id)"
      >
        <view class="dot" :class="priorityClass(todo.priority)"></view>
        <view class="cell-main">
          <view class="cell-title line-clamp">{{ todo.title }}</view>
          <view class="cell-desc">
            <template v-if="todo.startTime || todo.deadline">
              {{
                todo.startTime ? `开始 ${formatTime(todo.startTime)}` : ''
              }}{{
                todo.startTime && todo.deadline ? ' · ' : ''
              }}{{ todo.deadline ? `截止 ${formatTime(todo.deadline)}` : '' }}
            </template>
            <template v-else>灵活时间 · 可由 AI 智能排程</template>
          </view>
        </view>
        <text class="tag" :class="tagClass(todo.tag)">{{
          todo.tag || '未分类'
        }}</text>
        <text class="chevron">›</text>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app';
import { todoApi } from '@/api/todo';
import { scheduleApi } from '@/api/schedule';
import { userApi } from '@/api/user';
import { refreshUnreadCount } from '@/services/push';
import { getUser, requireLogin, setUser } from '@/utils/auth';
import { formatClock, formatTime, today } from '@/utils/format';

const user = ref(getUser() || {});
const schedules = ref([]);
const todos = ref([]);
const stats = ref({ todoCount: 0, scheduleCount: 0, busyMinute: 0 });
const unreadTotal = ref(0);
const unreadShareCount = ref(0);

const greeting = computed(() => {
  const hour = new Date().getHours();
  if (hour < 6) return '凌晨好';
  if (hour < 12) return '早上好';
  if (hour < 14) return '中午好';
  if (hour < 18) return '下午好';
  return '晚上好';
});

const todayLabel = computed(() => {
  const d = new Date();
  const week = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()];
  return `${d.getMonth() + 1}月${d.getDate()}日 · 星期${week}`;
});

function tagClass(tag) {
  if (tag === '学习') return 'study';
  if (tag === '工作') return 'work';
  if (tag === '出行') return 'travel';
  if (tag === '生活') return 'life';
  return '';
}

function priorityClass(priority) {
  if (priority === 3) return 'high';
  if (priority === 1) return 'low';
  return 'mid';
}

function go(url) {
  if (
    url.includes('/pages/todo/list') ||
    url.includes('/pages/schedule/index') ||
    url.includes('/pages/friend/list') ||
    url.includes('/pages/mine/index')
  ) {
    uni.switchTab({ url });
  } else {
    uni.navigateTo({ url });
  }
}

function goTodo(id) {
  uni.navigateTo({ url: `/pages/todo/edit?id=${id}` });
}

async function load() {
  if (!requireLogin()) return;
  const date = today();
  const [list, todoPage, profile, counts] = await Promise.all([
    scheduleApi.list({ startDate: date, endDate: date }),
    todoApi.page({ current: 1, size: 5, statuses: [0, 2], sort: 'recent' }),
    userApi.me().catch(() => null),
    refreshUnreadCount()
  ]);
  if (profile) {
    user.value = profile;
    setUser(profile);
  }
  schedules.value = list || [];
  todos.value = (todoPage && todoPage.records) || [];
  let busyMinute = 0;
  schedules.value.forEach((s) => {
    if (s.startTime && s.endTime) {
      busyMinute += Math.max(
        0,
        (new Date(s.endTime) - new Date(s.startTime)) / 60000
      );
    }
  });
  stats.value = {
    todoCount: (todoPage && todoPage.total) || 0,
    scheduleCount: schedules.value.length,
    busyMinute: Math.round(busyMinute)
  };
  if (counts) {
    unreadTotal.value = Number(counts.total || 0);
    unreadShareCount.value = Number(counts.shareLink || 0);
  }
}

function onUnreadUpdated(counts) {
  if (!counts) return;
  unreadTotal.value = Number(counts.total || 0);
  unreadShareCount.value = Number(counts.shareLink || 0);
}

onLoad(() => {
  uni.$on('unread_updated', onUnreadUpdated);
});
onShow(load);
onUnload(() => {
  uni.$off('unread_updated', onUnreadUpdated);
});
</script>

<style scoped>
.home {
  padding-top: 20rpx;
}
.hero-panel {
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  border-radius: 28rpx;
  padding: 30rpx 28rpx 26rpx;
  color: #ffffff;
  margin-bottom: 18rpx;
  box-shadow: 0 14rpx 34rpx rgba(37, 99, 235, 0.24);
}
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 28rpx;
}
.greeting {
  font-size: 38rpx;
  font-weight: 700;
  color: #ffffff;
}
.date {
  margin-top: 6rpx;
  font-size: 23rpx;
  color: rgba(255, 255, 255, 0.8);
}
.top-actions {
  display: flex;
  align-items: center;
  gap: 14rpx;
}
.bell-btn {
  position: relative;
  height: 68rpx;
  padding: 0 22rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.18);
  border: 1rpx solid rgba(255, 255, 255, 0.32);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8rpx;
  white-space: nowrap;
  flex-shrink: 0;
}
.bell-text {
  font-size: 24rpx;
  font-weight: 600;
  color: #ffffff;
}
.bell-badge {
  min-width: 32rpx;
  height: 32rpx;
  padding: 0 8rpx;
  border-radius: 999rpx;
  background: #ef4444;
  color: #ffffff;
  font-size: 19rpx;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.avatar {
  width: 72rpx;
  height: 72rpx;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.24);
  border: 2rpx solid rgba(255, 255, 255, 0.5);
  color: #ffffff;
  font-size: 28rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.metrics {
  display: flex;
  align-items: center;
  background: rgba(255, 255, 255, 0.14);
  border: 1rpx solid rgba(255, 255, 255, 0.22);
  border-radius: 20rpx;
  padding: 22rpx 0;
}
.metric {
  flex: 1;
  text-align: center;
}
.metric-value {
  font-size: 40rpx;
  font-weight: 700;
  color: #ffffff;
}
.metric-label {
  margin-top: 4rpx;
  font-size: 22rpx;
  color: rgba(255, 255, 255, 0.82);
}
.metric-divider {
  width: 1rpx;
  height: 44rpx;
  background: rgba(255, 255, 255, 0.22);
}
.share-alert {
  display: flex;
  align-items: center;
  gap: 14rpx;
  background: #eef4ff;
  border: 1rpx solid #bfdbfe;
  border-radius: 18rpx;
  padding: 20rpx 24rpx;
  margin-bottom: 12rpx;
}
.share-alert-dot {
  width: 14rpx;
  height: 14rpx;
  border-radius: 50%;
  background: #ef4444;
  flex-shrink: 0;
}
.share-alert-text {
  flex: 1;
  font-size: 25rpx;
  color: #1e40af;
  font-weight: 500;
}
.share-alert-go {
  font-size: 24rpx;
  font-weight: 600;
  color: #2563eb;
}
.quick-grid {
  display: flex;
  background: #ffffff;
  border: 1rpx solid #e7edf5;
  border-radius: 24rpx;
  padding: 26rpx 12rpx 22rpx;
  box-shadow: 0 6rpx 24rpx rgba(15, 23, 42, 0.04);
}
.quick-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.quick-icon {
  width: 84rpx;
  height: 84rpx;
  border-radius: 22rpx;
  font-size: 30rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12rpx;
}
.quick-icon.q-blue {
  background: #e0f2fe;
  color: #0284c7;
}
.quick-icon.q-indigo {
  background: #eef2ff;
  color: #4f46e5;
}
.quick-icon.q-emerald {
  background: #d1fae5;
  color: #059669;
}
.quick-icon.q-amber {
  background: #fef3c7;
  color: #d97706;
}
.quick-label {
  font-size: 24rpx;
  font-weight: 500;
  color: #334155;
  white-space: nowrap;
}
.time-col {
  width: 96rpx;
  display: flex;
  flex-direction: column;
}
.time {
  font-size: 28rpx;
  font-weight: 600;
  color: #0f172a;
}
.time-end {
  margin-top: 2rpx;
  font-size: 22rpx;
  color: #94a3b8;
}
.timeline-bar {
  width: 6rpx;
  height: 54rpx;
  border-radius: 999rpx;
  background: linear-gradient(180deg, #2563eb 0%, #6366f1 100%);
  margin: 0 20rpx 0 8rpx;
  flex-shrink: 0;
}
.line-clamp {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.dot {
  width: 14rpx;
  height: 14rpx;
  border-radius: 50%;
  background: #f59e0b;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.dot.high {
  background: #ef4444;
}
.dot.low {
  background: #10b981;
}
</style>

<template>
  <view class="page home">
    <view class="top-surface">
      <view class="topbar">
        <view class="topbar-main">
          <view class="greeting">
            {{ greeting }}，{{ user.nickname || '同学' }}
          </view>
          <view class="date">{{ todayLabel }}</view>
        </view>
        <view class="top-actions">
          <view class="bell-btn" @click="go('/pages/message/index')">
            <view class="li-icon li-sm li-bell"></view>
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
          <view class="metric-value tabular">{{ stats.todoCount }}</view>
          <view class="metric-label">待办事项</view>
        </view>
        <view class="metric-divider"></view>
        <view class="metric" @click="go('/pages/schedule/index')">
          <view class="metric-value tabular">{{ stats.scheduleCount }}</view>
          <view class="metric-label">今日行程</view>
        </view>
        <view class="metric-divider"></view>
        <view class="metric" @click="go('/pages/schedule/index')">
          <view class="metric-value tabular">{{ stats.busyMinute }}</view>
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
        收到 {{ unreadShareCount }} 条好友行程分享，点击查看导入
      </text>
      <text class="share-alert-go">查看 ›</text>
    </view>

    <view class="quick-grid">
      <view class="quick-item" @click="go('/pages/todo/parse')">
        <view class="quick-icon qi-green">
          <view class="li-icon li-spark"></view>
        </view>
        <text class="quick-label">AI 解析</text>
      </view>
      <view class="quick-item" @click="go('/pages/schedule/plan')">
        <view class="quick-icon qi-sky">
          <view class="li-icon li-plan"></view>
        </view>
        <text class="quick-label">智能排程</text>
      </view>
      <view class="quick-item" @click="go('/pages/friend/contacts')">
        <view class="quick-icon qi-green">
          <view class="li-icon li-contacts"></view>
        </view>
        <text class="quick-label">通讯录好友</text>
      </view>
      <view class="quick-item" @click="go('/pages/todo/edit')">
        <view class="quick-icon qi-gray">
          <view class="li-icon li-plus"></view>
        </view>
        <text class="quick-label">新建待办</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">今日行程</text>
      <text class="btn-text" @click="go('/pages/schedule/index')">全部</text>
    </view>
    <view class="card list-card">
      <view v-if="schedules.length === 0" class="empty">
        今天还没有行程，试试 AI 智能排程
      </view>
      <view
        v-for="item in schedules"
        :key="item.id"
        class="cell schedule-item"
        @click="go('/pages/schedule/index')"
      >
        <view class="time-col tabular">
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
    <view class="card list-card">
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
  padding-top: 16rpx;
}
.top-surface {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 28rpx 26rpx 24rpx;
  margin-bottom: 22rpx;
  box-shadow: 6px 6px 0 #000;
}
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24rpx;
}
.greeting {
  font-family: var(--font-display);
  font-size: 38rpx;
  font-weight: 800;
  color: #000;
  letter-spacing: 0.5rpx;
}
.date {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #4b5563;
}
.top-actions {
  display: flex;
  align-items: center;
  gap: 14rpx;
}
.bell-btn {
  position: relative;
  width: 72rpx;
  height: 72rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.bell-badge {
  position: absolute;
  top: -4rpx;
  right: -4rpx;
  min-width: 30rpx;
  height: 30rpx;
  padding: 0 7rpx;
  border-radius: 999rpx;
  background: #ef4444;
  color: #ffffff;
  font-size: 18rpx;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1.5px solid #000;
}
.avatar {
  width: 72rpx;
  height: 72rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
}
.metrics {
  display: flex;
  align-items: center;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000;
  padding: 20rpx 0;
}
.metric {
  flex: 1;
  text-align: center;
}
.metric-value {
  font-family: var(--font-display);
  font-size: 40rpx;
  font-weight: 800;
  color: #000;
  line-height: 1.15;
}
.metric-label {
  margin-top: 6rpx;
  font-size: 22rpx;
  color: #4b5563;
}
.metric-divider {
  width: 2px;
  height: 44rpx;
  background: rgba(0, 0, 0, 0.18);
}
.share-alert {
  display: flex;
  align-items: center;
  gap: 12rpx;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000;
  padding: 18rpx 22rpx;
  margin-bottom: 22rpx;
}
.share-alert-dot {
  width: 14rpx;
  height: 14rpx;
  border-radius: 0;
  background: #06c755;
  flex-shrink: 0;
}
.share-alert-text {
  flex: 1;
  font-size: 24rpx;
  color: #000;
  font-weight: 600;
}
.share-alert-go {
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 800;
  color: #000;
}
.quick-grid {
  display: flex;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 24rpx 8rpx 20rpx;
  margin-bottom: 6rpx;
  box-shadow: 4px 4px 0 #000;
}
.quick-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.quick-icon {
  width: 82rpx;
  height: 82rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12rpx;
}
.qi-green {
  background: #ffffff;
}
.qi-sky {
  background: #ffffff;
}
.qi-gray {
  background: #ffffff;
}
.quick-label {
  font-size: 23rpx;
  font-weight: 600;
  color: #000;
  white-space: nowrap;
}
.list-card {
  padding: 6rpx 26rpx;
}
.time-col {
  width: 96rpx;
  display: flex;
  flex-direction: column;
}
.time {
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 700;
  color: #000;
}
.time-end {
  margin-top: 2rpx;
  font-size: 22rpx;
  color: #4b5563;
}
.timeline-bar {
  width: 6rpx;
  height: 52rpx;
  border-radius: 0;
  background: #000;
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
  border-radius: 0;
  background: #06c755;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.dot.high {
  background: #ef4444;
}
.dot.low {
  background: #9aa1ab;
}
</style>

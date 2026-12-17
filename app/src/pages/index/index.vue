<template>
  <view class="page home">
    <view class="topbar">
      <view class="topbar-main">
        <view class="greeting"
          >{{ greeting }}，{{ user.nickname || '同学' }}</view
        >
        <view class="date">{{ todayLabel }}</view>
      </view>
      <view class="avatar" @click="go('/pages/mine/index')">
        {{ (user.nickname || 'U').slice(0, 1) }}
      </view>
    </view>

    <view class="metrics">
      <view class="metric">
        <view class="metric-value m-coral">{{ stats.todoCount }}</view>
        <view class="metric-label">待办</view>
      </view>
      <view class="metric-divider"></view>
      <view class="metric">
        <view class="metric-value m-teal">{{ stats.scheduleCount }}</view>
        <view class="metric-label">今日行程</view>
      </view>
      <view class="metric-divider"></view>
      <view class="metric">
        <view class="metric-value m-amber">{{ stats.busyMinute }}</view>
        <view class="metric-label">忙碌分钟</view>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">今日行程</text>
      <text class="link" @click="go('/pages/schedule/index')">全部</text>
    </view>
    <view class="card">
      <view v-if="schedules.length === 0" class="empty">
        今天还没有行程，试试 AI 排程
      </view>
      <view
        v-for="item in schedules"
        :key="item.id"
        class="cell"
        @click="go('/pages/schedule/index')"
      >
        <view class="time-col">
          <text class="time">{{ formatClock(item.startTime) }}</text>
          <text class="time-end">{{ formatClock(item.endTime) }}</text>
        </view>
        <view class="cell-main">
          <view class="cell-title line-clamp">{{ item.title }}</view>
          <view class="cell-desc">{{ item.location || '未填写地点' }}</view>
        </view>
        <text v-if="item.hardConstraint === 1" class="tag info">锁定</text>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">快捷操作</text>
    </view>
    <view class="quick-grid">
      <view class="quick-item" @click="go('/pages/todo/parse')">
        <view class="quick-icon q-coral">AI</view>
        <text class="quick-label">解析通知</text>
      </view>
      <view class="quick-item" @click="go('/pages/schedule/plan')">
        <view class="quick-icon q-amber">排</view>
        <text class="quick-label">智能排程</text>
      </view>
      <view class="quick-item" @click="go('/pages/share/paste')">
        <view class="quick-icon q-teal">链</view>
        <text class="quick-label">粘贴链接</text>
      </view>
      <view class="quick-item" @click="go('/pages/todo/edit')">
        <view class="quick-icon q-violet">+</view>
        <text class="quick-label">新建待办</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">待办速览</text>
      <text class="link" @click="go('/pages/todo/list')">全部</text>
    </view>
    <view class="card">
      <view v-if="todos.length === 0" class="empty">暂无待办</view>
      <view v-for="todo in todos" :key="todo.id" class="cell" @click="goTodo(todo.id)">
        <view class="dot" :class="priorityClass(todo.priority)"></view>
        <view class="cell-main">
          <view class="cell-title line-clamp">{{ todo.title }}</view>
          <view class="cell-desc">
            开始 {{ formatTime(todo.startTime) || '未设置' }} · 截止
            {{ formatTime(todo.deadline) || '未设置' }}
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
import { onShow } from '@dcloudio/uni-app';
import { todoApi } from '@/api/todo';
import { scheduleApi } from '@/api/schedule';
import { userApi } from '@/api/user';
import { getUser, requireLogin, setUser } from '@/utils/auth';
import { formatClock, formatTime, today } from '@/utils/format';

const user = ref(getUser() || {});
const schedules = ref([]);
const todos = ref([]);
const stats = ref({ todoCount: 0, scheduleCount: 0, busyMinute: 0 });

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
  return `${d.getMonth() + 1}月${d.getDate()}日 星期${week}`;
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
    url.includes('/pages/schedule/index')
  ) {
    uni.switchTab({ url });
  } else {
    uni.navigateTo({ url });
  }
}

/** 点击待办速览进入该任务详情 */
function goTodo(id) {
  uni.navigateTo({ url: `/pages/todo/edit?id=${id}` });
}

async function load() {
  if (!requireLogin()) return;
  const date = today();
  const [list, todoPage, profile] = await Promise.all([
    scheduleApi.list({ startDate: date, endDate: date }),
    // 待办数与待办列表口径一致：含已延期任务；按最近创建排序，新建的待办（含未来日期）可立即看到
    todoApi.page({ current: 1, size: 5, statuses: [0, 2], sort: 'recent' }),
    userApi.me().catch(() => null)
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
}

onShow(load);
</script>

<style scoped>
.home {
  padding-top: 16rpx;
}
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20rpx 4rpx 28rpx;
}
.greeting {
  font-size: 40rpx;
  font-weight: 600;
  color: #2b2622;
}
.date {
  margin-top: 8rpx;
  font-size: 24rpx;
  color: #a79c90;
}
.avatar {
  width: 76rpx;
  height: 76rpx;
  border-radius: 50%;
  background: #f2664c;
  color: #ffffff;
  font-size: 30rpx;
  display: flex;
  align-items: center;
  justify-content: center;
}
.metrics {
  display: flex;
  align-items: center;
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  border-radius: 16rpx;
  padding: 28rpx 0;
  margin-bottom: 8rpx;
}
.metric {
  flex: 1;
  text-align: center;
}
.metric-value {
  font-size: 42rpx;
  font-weight: 600;
  color: #2b2622;
}
.metric-value.m-coral {
  color: #f2664c;
}
.metric-value.m-teal {
  color: #2a9d8f;
}
.metric-value.m-amber {
  color: #e08a2b;
}
.metric-label {
  margin-top: 4rpx;
  font-size: 24rpx;
  color: #a79c90;
}
.metric-divider {
  width: 1rpx;
  height: 48rpx;
  background: #f1ebe3;
}
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 28rpx 8rpx 14rpx;
}
.section-name {
  font-size: 26rpx;
  color: #a79c90;
}
.link {
  font-size: 26rpx;
  color: #f2664c;
}
.time-col {
  width: 108rpx;
  display: flex;
  flex-direction: column;
}
.time {
  font-size: 28rpx;
  font-weight: 500;
  color: #2b2622;
}
.time-end {
  margin-top: 2rpx;
  font-size: 22rpx;
  color: #c4baae;
}
.line-clamp {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.quick-grid {
  display: flex;
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  border-radius: 16rpx;
  padding: 28rpx 0 20rpx;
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
  border-radius: 20rpx;
  background: #fdede8;
  color: #f2664c;
  font-size: 30rpx;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12rpx;
}
.quick-icon.q-coral {
  background: #fdede8;
  color: #f2664c;
}
.quick-icon.q-amber {
  background: #fcf2e2;
  color: #c8871f;
}
.quick-icon.q-teal {
  background: #e6f4f1;
  color: #2a9d8f;
}
.quick-icon.q-violet {
  background: #efedfd;
  color: #7a6ff0;
}
.quick-label {
  font-size: 24rpx;
  color: #7a7168;
}
.dot {
  width: 12rpx;
  height: 12rpx;
  border-radius: 50%;
  background: #e08a2b;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.dot.high {
  background: #d9483b;
}
.dot.low {
  background: #2e9e6b;
}
</style>

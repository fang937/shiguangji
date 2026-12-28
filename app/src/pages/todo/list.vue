<template>
  <view class="page todo-page">
    <view class="list-head">
      <view>
        <view class="page-title">待办清单</view>
        <view class="muted">按优先级与分类管理，支持 AI 排程</view>
      </view>
      <view class="btn-17 xs add-pill" @click="goEdit()">
        <view class="text-container"><text class="text">+ 新建</text></view>
      </view>
    </view>

    <view class="seg-wrap">
      <view
        v-for="tab in statusTabs"
        :key="tab.value"
        class="seg-option"
        :class="{ checked: query.status === tab.value }"
        @click="changeStatus(tab.value)"
      >
        <view class="seg-btn"><text class="seg-span">{{ tab.label }}</text></view>
      </view>
    </view>

    <view class="seg-wrap tag-wrap">
      <view
        class="seg-option"
        :class="{ checked: !query.tag }"
        @click="changeTag('')"
      >
        <view class="seg-btn"><text class="seg-span">全部标签</text></view>
      </view>
      <view
        v-for="tag in tags"
        :key="tag"
        class="seg-option"
        :class="{ checked: query.tag === tag }"
        @click="changeTag(tag)"
      >
        <view class="seg-btn"><text class="seg-span">{{ tag }}</text></view>
      </view>
    </view>

    <view v-if="offline" class="tip-bar">
      当前离线，展示本机缓存数据，联网后会自动刷新
    </view>

    <view v-if="list.length === 0 && !loading" class="card">
      <view class="empty">暂无待办，点击右上角新建或使用 AI 解析</view>
    </view>

    <view
      v-for="item in list"
      :key="item.id"
      class="card todo-card"
    >
      <view class="todo-row">
        <view
          v-if="item.status === 0 || item.status === 2"
          class="check-slot"
          @click.stop="complete(item)"
        >
          <CheckBox :checked="false" size="24px" />
        </view>
        <view v-else class="check-slot">
          <CheckBox :checked="true" size="24px" />
        </view>

        <view class="todo-main" @click="goEdit(item.id)">
          <view class="todo-title" :class="{ done: item.status === 1 }">
            {{ item.title }}
          </view>
          <view class="todo-meta">
            <text class="tag" :class="tagClass(item.tag)">{{
              item.tag || '未分类'
            }}</text>
            <text class="priority" :class="priorityClass(item.priority)">
              <text class="prio-dot" :class="priorityClass(item.priority)"></text>
              {{ priorityText(item.priority) }}优先
            </text>
            <text v-if="item.status === 2" class="tag warn">已延期</text>
            <text v-if="item.deadline" class="meta-text"
              >截止 {{ formatTime(item.deadline) }}</text
            >
            <text v-else-if="!item.startTime" class="meta-text">灵活时间</text>
            <text v-if="item.location" class="meta-text"
              >· {{ item.location }}</text
            >
          </view>
          <view v-if="item.rrule" class="meta-text mt-xs">
            周期：{{ rruleText(item.rrule) }}
          </view>
        </view>

        <text v-if="item.confidence === 2" class="tag warn">待确认</text>
      </view>

      <view
        v-if="item.status === 0 || item.status === 2"
        class="todo-actions"
      >
        <text class="action" @click="postpone(item)">延期 30 分钟</text>
        <text class="action muted-act" @click="abandon(item)">放弃</text>
        <text class="action danger" @click="remove(item)">删除</text>
      </view>
      <view v-else class="todo-actions">
        <text class="meta-text">{{ statusText(item.status) }}</text>
        <text class="action danger" @click="remove(item)">删除</text>
      </view>
    </view>

    <view v-if="hasMore && list.length > 0" class="load-more" @click="loadMore">
      {{ loading ? '加载中...' : '加载更多' }}
    </view>
  </view>
</template>

<script setup>
import CheckBox from '@/components/CheckBox.vue';
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { todoApi } from '@/api/todo';
import { requireLogin } from '@/utils/auth';
import { formatTime } from '@/utils/format';
import {
  PRIORITY_TEXT,
  TAGS,
  TODO_STATUS_TEXT,
  describeRrule
} from '@/utils/constants';
import { readCache, saveCache } from '@/utils/offline';

const statusTabs = [
  { label: '待办', value: 0 },
  { label: '已完成', value: 1 },
  { label: '已延期', value: 2 },
  { label: '已放弃', value: 3 },
  { label: '全部', value: -1 }
];

const tags = ref(TAGS);
const list = ref([]);
const loading = ref(false);
const current = ref(1);
const size = 10;
const hasMore = ref(false);
const offline = ref(false);
const query = ref({ status: 0, tag: '' });

function statusText(status) {
  return TODO_STATUS_TEXT[status] || '';
}
function tagClass(tag) {
  if (tag === '学习') return 'study';
  if (tag === '工作') return 'work';
  if (tag === '出行') return 'travel';
  if (tag === '生活') return 'life';
  return '';
}
function priorityText(priority) {
  return PRIORITY_TEXT[priority] || '中';
}
function priorityClass(priority) {
  if (priority === 3) return 'high';
  if (priority === 1) return 'low';
  return 'mid';
}
function rruleText(rrule) {
  return describeRrule(rrule) || rrule;
}

async function load(reset = true) {
  if (!requireLogin()) return;
  if (reset) {
    current.value = 1;
    list.value = [];
  }
  loading.value = true;
  const cacheKey = `todo_${query.value.status}_${query.value.tag || 'all'}_${current.value}`;
  try {
    const params = { current: current.value, size };
    if (query.value.status === 0) {
      params.statuses = [0, 2];
    } else if (query.value.status >= 0) {
      params.status = query.value.status;
    }
    if (query.value.tag) params.tag = query.value.tag;
    const page = await todoApi.page(params);
    const records = page.records || [];
    list.value = reset ? records : list.value.concat(records);
    hasMore.value = list.value.length < page.total;
    offline.value = false;
    saveCache(cacheKey, page);
    if (page.total === 0 && !query.value.tag) {
      const remoteTags = await todoApi.tags().catch(() => []);
      if (remoteTags && remoteTags.length) tags.value = remoteTags;
    }
  } catch (e) {
    const cached = readCache(cacheKey);
    if (cached) {
      list.value = reset
        ? cached.records || []
        : list.value.concat(cached.records || []);
      hasMore.value = false;
      offline.value = true;
    }
  } finally {
    loading.value = false;
  }
}

function loadMore() {
  if (loading.value || !hasMore.value) return;
  current.value += 1;
  load(false);
}

function changeStatus(value) {
  query.value.status = value;
  load();
}

function changeTag(tag) {
  query.value.tag = tag;
  load();
}

function goEdit(id) {
  uni.navigateTo({
    url: id ? `/pages/todo/edit?id=${id}` : '/pages/todo/edit'
  });
}

async function complete(item) {
  await todoApi.complete(item.id);
  uni.showToast({ title: '已完成', icon: 'success' });
  load();
}

async function postpone(item) {
  await todoApi.postpone(item.id, 30);
  uni.showToast({ title: '已延期 30 分钟', icon: 'none' });
  load();
}

async function abandon(item) {
  const res = await uni.showModal({
    title: '放弃待办',
    content: `确定放弃「${item.title}」？`
  });
  if (!res.confirm) return;
  await todoApi.abandon(item.id);
  uni.showToast({ title: '已放弃', icon: 'none' });
  load();
}

async function remove(item) {
  const res = await uni.showModal({
    title: '删除待办',
    content: `确定删除「${item.title}」？删除后不可恢复`
  });
  if (!res.confirm) return;
  await todoApi.remove(item.id);
  uni.showToast({ title: '已删除', icon: 'none' });
  load();
}

onShow(() => load());
</script>

<style scoped>
.todo-page {
  padding-top: 16rpx;
}
.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6rpx 4rpx 20rpx;
}
.page-title {
  font-family: var(--font-display);
  font-size: 40rpx;
  font-weight: 800;
  color: #000;
}
.add-pill {
  flex-shrink: 0;
}
.seg-wrap {
  --font-color-light: #fff;
  --main-color: #323232;
  --secondary-color: #505050;
  display: flex;
  flex-direction: row;
  gap: 6rpx;
  width: 100%;
  box-sizing: border-box;
  height: 78rpx;
  padding: 5rpx;
  margin: 6rpx 0 30rpx;
  background-color: #ffffff;
  border: 2px solid var(--main-color);
  border-radius: 34px;
  box-shadow: 4px 4px var(--main-color);
}
.seg-option {
  flex: 1;
  min-width: 0;
  position: relative;
  border-radius: 34px;
  transition: 0.25s cubic-bezier(0, 0, 0, 1);
}
.seg-option:hover {
  background-color: var(--secondary-color);
}
.seg-option:hover .seg-span {
  color: var(--font-color-light);
}
.seg-btn {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50px;
}
.seg-span {
  font-size: 23rpx;
  color: #323232;
  white-space: nowrap;
}
.seg-option.checked .seg-btn {
  background-color: var(--main-color);
  transition: 0.2s cubic-bezier(0, 0, 0, 1);
}
.seg-option.checked .seg-span {
  color: var(--font-color-light);
  transition: 0.25s cubic-bezier(0, 0, 0, 1);
}
.todo-card {
  padding: 24rpx 26rpx;
}
.todo-row {
  display: flex;
  align-items: flex-start;
}
.check-slot {
  flex-shrink: 0;
  margin: 2rpx 16rpx 0 0;
}
.checkbox-wrapper {
  --checkbox-size: 44rpx;
  --checkbox-color: #1e3a8a;
  --checkbox-shadow: rgba(30, 58, 138, 0.3);
  --checkbox-border: rgba(30, 58, 138, 0.7);
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  flex-shrink: 0;
  padding: 8rpx;
  margin: 2rpx 10rpx 0 0;
}
.checkbox-wrapper .checkmark {
  position: relative;
  width: var(--checkbox-size);
  height: var(--checkbox-size);
  border: 2px solid var(--checkbox-border);
  border-radius: 8px;
  transition: all 0.4s cubic-bezier(0.68, -0.55, 0.265, 1.55);
  display: flex;
  justify-content: center;
  align-items: center;
  background: rgba(30, 58, 138, 0.06);
  box-shadow: 0 0 12rpx var(--checkbox-shadow);
  overflow: hidden;
}
.checkbox-wrapper .checkmark::before {
  content: '';
  position: absolute;
  width: 100%;
  height: 100%;
  background: linear-gradient(45deg, var(--checkbox-color), #2563eb);
  opacity: 0;
  transition: all 0.4s cubic-bezier(0.68, -0.55, 0.265, 1.55);
  transform: scale(0) rotate(-45deg);
}
.checkbox-wrapper.checked .checkmark::before {
  opacity: 1;
  transform: scale(1) rotate(0);
}
.checkbox-wrapper .checkmark::after {
  content: '';
  position: absolute;
  width: 16rpx;
  height: 8rpx;
  margin-top: -4rpx;
  border-left: 4rpx solid #ffffff;
  border-bottom: 4rpx solid #ffffff;
  transform: rotate(-45deg) scale(0);
  opacity: 0;
  z-index: 1;
  transition: all 0.4s cubic-bezier(0.68, -0.55, 0.265, 1.55);
  filter: drop-shadow(0 0 2rpx rgba(0, 0, 0, 0.35));
}
.checkbox-wrapper.checked .checkmark::after {
  transform: rotate(-45deg) scale(1);
  opacity: 1;
}
.checkbox-wrapper:active .checkmark {
  border-color: var(--checkbox-color);
  transform: scale(0.9);
  box-shadow: 0 0 20rpx var(--checkbox-shadow), 0 0 36rpx var(--checkbox-shadow);
}
.checkbox-wrapper.checked .checkmark {
  animation: checkbox-pulse 1s cubic-bezier(0.68, -0.55, 0.265, 1.55);
}
@keyframes checkbox-pulse {
  0% {
    transform: scale(1);
    box-shadow: 0 0 16rpx var(--checkbox-shadow);
  }
  50% {
    transform: scale(0.9);
    box-shadow: 0 0 26rpx var(--checkbox-shadow), 0 0 40rpx var(--checkbox-shadow);
  }
  100% {
    transform: scale(1);
    box-shadow: 0 0 16rpx var(--checkbox-shadow);
  }
}
.todo-main {
  flex: 1;
  min-width: 0;
}
.todo-title {
  font-size: 30rpx;
  font-weight: 600;
  color: #191f28;
  line-height: 1.4;
}
.todo-title.done {
  color: #9aa1ab;
  text-decoration: line-through;
}
.todo-meta {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 10rpx;
  flex-wrap: wrap;
}
.mt-xs {
  margin-top: 6rpx;
}
.priority {
  display: inline-flex;
  align-items: center;
  gap: 6rpx;
  font-size: 22rpx;
  font-weight: 500;
  color: #6b7280;
}
.prio-dot {
  width: 10rpx;
  height: 10rpx;
  border-radius: 0;
  background: #06c755;
}
.prio-dot.high {
  background: #ef4444;
}
.prio-dot.low {
  background: #9aa1ab;
}
.priority.high {
  color: #dc2626;
}
.priority.low {
  color: #6b7280;
}
.priority.mid {
  color: #111827;
}
.meta-text {
  font-size: 23rpx;
  color: #4b5563;
}
.todo-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 28rpx;
  margin-top: 16rpx;
  padding-top: 14rpx;
  border-top: 1px solid rgba(0, 0, 0, 0.15);
}
.action {
  font-size: 24rpx;
  font-family: var(--font-display);
  font-weight: 700;
  color: #111827;
}
.action.muted-act {
  color: #6b7280;
}
.action.danger {
  color: #ef4444;
}
.load-more {
  text-align: center;
  color: #4b5563;
  font-family: var(--font-display);
  font-size: 26rpx;
  padding: 20rpx 0 40rpx;
}
</style>

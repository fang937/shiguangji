<template>
  <view class="page todo-page">
    <view class="list-head">
      <view>
        <view class="page-title">待办清单</view>
        <view class="muted">按优先级与分类管理，支持 AI 排程</view>
      </view>
      <view class="add-pill" @click="goEdit()">+ 新建</view>
    </view>

    <view class="segmented">
      <view
        v-for="tab in statusTabs"
        :key="tab.value"
        class="segmented-item"
        :class="{ active: query.status === tab.value }"
        @click="changeStatus(tab.value)"
      >
        {{ tab.label }}
      </view>
    </view>

    <scroll-view scroll-x class="chip-scroll">
      <view class="chip-row">
        <view
          class="chip"
          :class="{ active: !query.tag }"
          @click="changeTag('')"
          >全部标签</view
        >
        <view
          v-for="tag in tags"
          :key="tag"
          class="chip"
          :class="{ active: query.tag === tag }"
          @click="changeTag(tag)"
          >{{ tag }}</view
        >
      </view>
    </scroll-view>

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
          class="checkbox"
          :class="priorityClass(item.priority)"
          @click.stop="complete(item)"
        ></view>
        <view v-else class="checkbox checked">✓</view>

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
  font-size: 40rpx;
  font-weight: 700;
  color: #111827;
}
.add-pill {
  padding: 13rpx 28rpx;
  border-radius: 999rpx;
  background: #06c755;
  color: #ffffff;
  font-size: 26rpx;
  font-weight: 600;
}
.add-pill:active {
  background: #05b34c;
}
.chip-scroll {
  white-space: nowrap;
  margin: 16rpx 0 12rpx;
}
.chip-row {
  display: inline-flex;
  gap: 12rpx;
}
.chip {
  padding: 9rpx 24rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1rpx solid #e5e7eb;
  font-size: 24rpx;
  color: #5c6470;
}
.chip.active {
  background: #e8f9ef;
  border-color: #c3f0d5;
  color: #049c42;
  font-weight: 600;
}
.todo-card {
  padding: 24rpx 26rpx;
}
.todo-row {
  display: flex;
  align-items: flex-start;
}
.checkbox {
  width: 42rpx;
  height: 42rpx;
  border-radius: 50%;
  border: 3rpx solid #d1d5db;
  margin: 4rpx 18rpx 0 0;
  flex-shrink: 0;
}
.checkbox.high {
  border-color: #f87171;
}
.checkbox.mid {
  border-color: #6ee7b7;
}
.checkbox.checked {
  background: #06c755;
  border-color: #06c755;
  color: #ffffff;
  font-size: 24rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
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
  border-radius: 50%;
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
  color: #049c42;
}
.meta-text {
  font-size: 23rpx;
  color: #9aa1ab;
}
.todo-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 28rpx;
  margin-top: 16rpx;
  padding-top: 14rpx;
  border-top: 1rpx solid #eff1f4;
}
.action {
  font-size: 24rpx;
  font-weight: 600;
  color: #049c42;
}
.action.muted-act {
  color: #6b7280;
}
.action.danger {
  color: #ef4444;
}
.load-more {
  text-align: center;
  color: #6b7280;
  font-size: 26rpx;
  padding: 20rpx 0 40rpx;
}
</style>

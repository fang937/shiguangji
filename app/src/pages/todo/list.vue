<template>
  <view class="page todo-page">
    <view class="list-head">
      <text class="page-title">待办清单</text>
      <text class="add-link" @click="goEdit()">+ 新建</text>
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

    <view v-for="item in list" :key="item.id" class="card todo-card">
      <view class="todo-row">
        <view
          v-if="item.status === 0 || item.status === 2"
          class="checkbox"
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
            <text class="priority" :class="priorityClass(item.priority)">{{
              priorityText(item.priority)
            }}</text>
            <text v-if="item.status === 2" class="tag warn">已延期</text>
            <text v-if="item.deadline" class="meta-text"
              >截止 {{ formatTime(item.deadline) }}</text
            >
            <text v-if="item.location" class="meta-text"
              >· {{ item.location }}</text
            >
          </view>
          <view v-if="item.rrule" class="meta-text">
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
        <text class="action danger" @click="abandon(item)">放弃</text>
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
  { label: '全部状态', value: -1 }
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
      // 待办列表同时展示已延期的任务，延期后不会从待办里消失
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
  padding-top: 20rpx;
}
.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8rpx 4rpx 20rpx;
}
.page-title {
  font-size: 40rpx;
  font-weight: 600;
  color: #2b2622;
}
.add-link {
  font-size: 28rpx;
  color: #f2664c;
}
.chip-scroll {
  white-space: nowrap;
  margin: 16rpx 0 8rpx;
}
.chip-row {
  display: inline-flex;
  gap: 12rpx;
}
.chip {
  padding: 10rpx 26rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  font-size: 24rpx;
  color: #7a7168;
}
.chip.active {
  background: #fdede8;
  border-color: #fdede8;
  color: #f2664c;
}
.todo-card {
  padding: 24rpx 28rpx;
}
.todo-row {
  display: flex;
  align-items: flex-start;
}
.checkbox {
  width: 40rpx;
  height: 40rpx;
  border-radius: 50%;
  border: 2rpx solid #cbbfb2;
  margin: 4rpx 20rpx 0 0;
  flex-shrink: 0;
}
.checkbox.checked {
  background: #f2664c;
  border-color: #f2664c;
  color: #ffffff;
  font-size: 24rpx;
  line-height: 40rpx;
  text-align: center;
}
.todo-main {
  flex: 1;
  min-width: 0;
}
.todo-title {
  font-size: 30rpx;
  color: #2b2622;
  line-height: 1.4;
}
.todo-title.done {
  color: #a79c90;
  text-decoration: line-through;
}
.todo-meta {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 10rpx;
  flex-wrap: wrap;
}
.priority {
  font-size: 22rpx;
  color: #7a7168;
}
.priority.high {
  color: #d9483b;
}
.priority.low {
  color: #2a9d8f;
}
.priority.mid {
  color: #c8871f;
}
.meta-text {
  font-size: 24rpx;
  color: #a79c90;
}
.todo-actions {
  display: flex;
  justify-content: flex-end;
  gap: 32rpx;
  margin-top: 16rpx;
  padding-top: 16rpx;
  border-top: 1rpx solid #f1ebe3;
}
.action {
  font-size: 24rpx;
  color: #f2664c;
}
.action.danger {
  color: #d9483b;
}
.load-more {
  text-align: center;
  color: #a79c90;
  font-size: 26rpx;
  padding: 24rpx 0 40rpx;
}
</style>

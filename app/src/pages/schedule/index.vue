<template>
  <view class="page schedule-page">
    <view class="date-head">
      <view class="date-main">
        <view class="date-title">{{ dateLabel }}</view>
        <view class="date-sub">{{
          date === today() ? '今天' : weekdayText
        }}</view>
      </view>
      <view class="date-nav">
        <view class="nav-btn" @click="shift(-1)">‹</view>
        <view class="nav-btn" @click="pickDate">{{ quickLabel }}</view>
        <view class="nav-btn" @click="shift(1)">›</view>
      </view>
    </view>

    <view class="action-row">
      <view class="btn-ghost flex-1" @click="goCreate">新建行程</view>
      <view class="btn-primary flex-1" @click="goPlan">AI 智能排程</view>
    </view>

    <view v-if="list.length === 0" class="card">
      <view class="empty">当天暂无行程</view>
    </view>

    <view v-for="item in list" :key="item.id" class="card schedule-card">
      <view class="schedule-row" @click="goEdit(item.id)">
        <view class="time-col">
          <text class="time">{{ formatClock(item.startTime) }}</text>
          <text class="time-end">{{ formatClock(item.endTime) }}</text>
        </view>
        <view class="schedule-main">
          <view class="schedule-title">{{ item.title }}</view>
          <view class="schedule-meta">
            <text class="meta-text">{{ item.location || '未填写地点' }}</text>
            <text v-if="item.hardConstraint === 1" class="tag info">锁定</text>
            <text class="tag" :class="displayStatus(item).cls">{{
              displayStatus(item).text
            }}</text>
          </view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view v-if="item.remark" class="remark">{{ item.remark }}</view>
      <view v-if="item.remarkLocalOnly === 1" class="remark muted"
        >敏感备注仅保存在本机</view
      >
      <view class="schedule-actions">
        <text class="action danger" @click="remove(item)">删除</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">快捷入口</text>
    </view>
    <view class="card quick-card">
      <view class="cell" @click="goPaste">
        <view class="cell-main">
          <view class="cell-title">粘贴好友行程链接</view>
          <view class="cell-desc">单向复制为本人行程，不做状态同步</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="goGrant">
        <view class="cell-main">
          <view class="cell-title">好友忙闲</view>
          <view class="cell-desc">查看授权范围内的空闲时段</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import { requireLogin } from '@/utils/auth';
import { addDays, formatClock, today } from '@/utils/format';
import { SCHEDULE_STATUS_TEXT } from '@/utils/constants';

const date = ref(today());
const list = ref([]);

const weekdayText = computed(() => {
  const d = new Date(`${date.value}T00:00:00`);
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
});

const dateLabel = computed(() => {
  const [year, month, day] = date.value.split('-');
  return `${Number(month)}月${Number(day)}日`;
});

/** 中间按钮随所选日期变化：今天/明天/后天/昨天分别显示 今/明/后/昨，其余显示日期数字 */
const quickLabel = computed(() => {
  const diff = Math.round(
    (new Date(`${date.value}T00:00:00`) - new Date(`${today()}T00:00:00`)) / 86400000
  );
  if (diff === 0) return '今';
  if (diff === 1) return '明';
  if (diff === 2) return '后';
  if (diff === -1) return '昨';
  return date.value.slice(8, 10);
});

function statusText(status) {
  return SCHEDULE_STATUS_TEXT[status] || '';
}

/** 展示状态以实际时间为准：未到开始时间=待开始，进行中=进行中，已过结束时间=已结束 */
function displayStatus(item) {
  if (item.status === 3) return { text: '已取消', cls: '' };
  if (item.status === 2) return { text: '已完成', cls: 'ok' };
  const now = new Date();
  const start = item.startTime ? new Date(item.startTime) : null;
  const end = item.endTime ? new Date(item.endTime) : null;
  if (start && now < start) return { text: '待开始', cls: '' };
  if (start && end && now >= start && now < end) {
    return { text: '进行中', cls: 'info' };
  }
  if (end && now >= end) return { text: '已结束', cls: 'warn' };
  return { text: statusText(item.status), cls: '' };
}

function shift(delta) {
  date.value = addDays(date.value, delta);
  load();
}

function pickDate() {
  uni.showActionSheet({
    itemList: ['今天', '明天', '后天'],
    success: (res) => {
      date.value = addDays(today(), res.tapIndex);
      load();
    }
  });
}

async function load() {
  if (!requireLogin()) return;
  list.value = await scheduleApi.list({
    startDate: date.value,
    endDate: date.value
  });
}

function goCreate() {
  uni.navigateTo({ url: `/pages/schedule/edit?date=${date.value}` });
}
function goEdit(id) {
  uni.navigateTo({ url: `/pages/schedule/edit?id=${id}` });
}
function goPlan() {
  uni.navigateTo({ url: `/pages/schedule/plan?date=${date.value}` });
}
function goPaste() {
  uni.navigateTo({ url: '/pages/share/paste' });
}
function goGrant() {
  uni.navigateTo({ url: '/pages/grant/busy' });
}

async function remove(item) {
  const res = await uni.showModal({
    title: '删除行程',
    content: `确定删除「${item.title}」？删除后不可恢复`
  });
  if (!res.confirm) return;
  await scheduleApi.remove(item.id);
  uni.showToast({ title: '已删除', icon: 'none' });
  load();
}

onShow(() => {
  // 导入/编辑行程后跳到对应日期，避免新建或修改后的行程看起来“消失”
  const focusDate = uni.getStorageSync('schedule_focus_date');
  if (focusDate) {
    uni.removeStorageSync('schedule_focus_date');
    date.value = focusDate;
  }
  load();
});
</script>

<style scoped>
.schedule-page {
  padding-top: 20rpx;
}
.date-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding: 8rpx 4rpx 24rpx;
}
.date-title {
  font-size: 44rpx;
  font-weight: 600;
  color: #2b2622;
}
.date-sub {
  margin-top: 6rpx;
  font-size: 24rpx;
  color: #a79c90;
}
.date-nav {
  display: flex;
  gap: 12rpx;
}
.nav-btn {
  width: 64rpx;
  height: 64rpx;
  border-radius: 50%;
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  color: #7a7168;
  font-size: 30rpx;
  line-height: 62rpx;
  text-align: center;
}
.action-row {
  display: flex;
  gap: 16rpx;
  margin-bottom: 20rpx;
}
.flex-1 {
  flex: 1;
}
.schedule-card {
  padding: 24rpx 28rpx;
}
.schedule-row {
  display: flex;
  align-items: center;
}
.time-col {
  width: 112rpx;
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
.schedule-main {
  flex: 1;
  min-width: 0;
}
.schedule-title {
  font-size: 30rpx;
  color: #2b2622;
}
.schedule-meta {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 8rpx;
  flex-wrap: wrap;
}
.meta-text {
  font-size: 24rpx;
  color: #a79c90;
}
.remark {
  margin-top: 16rpx;
  font-size: 24rpx;
  color: #7a7168;
  background: #f7f3ee;
  border-radius: 10rpx;
  padding: 14rpx 18rpx;
}
.schedule-actions {
  display: flex;
  justify-content: flex-end;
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
.section-head {
  padding: 24rpx 8rpx 12rpx;
}
.section-name {
  font-size: 26rpx;
  color: #a79c90;
}
.quick-card {
  padding: 0 28rpx;
}
</style>

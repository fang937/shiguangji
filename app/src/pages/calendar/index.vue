<template>
  <view class="page">
    <view class="card">
      <view class="row-between">
        <view>
          <view class="title">同步设置</view>
          <view class="muted mt-s"
            >与手机自带日历双向同步（仅 Android App）</view
          >
        </view>
        <text class="tag" :class="supported ? 'ok' : 'warn'">
          {{ supported ? (granted ? '已授权' : '缺权限') : '不支持' }}
        </text>
      </view>
      <view v-if="!supported" class="offline-tip mt">
        H5/PC 环境无法访问系统日历，请使用 Android App 体验。
      </view>
      <view v-else-if="!granted" class="offline-tip mt">
        需要日历读写权限，请在系统设置中开启后重试。
      </view>
      <view
        v-if="supported && !granted"
        class="btn-ghost mt"
        @click="openSettings"
      >
        前往系统设置授权
      </view>
    </view>

    <view class="card">
      <view class="title">日期范围</view>
      <view class="row gap mt">
        <picker
          mode="date"
          :value="startDate"
          @change="(e) => (startDate = e.detail.value)"
        >
          <view class="picker">{{ startDate }}</view>
        </picker>
        <text class="sub">至</text>
        <picker
          mode="date"
          :value="endDate"
          @change="(e) => (endDate = e.detail.value)"
        >
          <view class="picker">{{ endDate }}</view>
        </picker>
      </view>
    </view>

    <view class="card">
      <view class="title">导出到系统日历</view>
      <view class="muted mt-s"
        >把该日期范围内的行程写入手机日历，便于系统提醒</view
      >
      <view class="btn-primary mt" @click="exportSchedules">
        {{ exporting ? '导出中...' : '导出行程到系统日历' }}
      </view>
    </view>

    <view class="card">
      <view class="row-between">
        <view>
          <view class="title">从系统日历导入</view>
          <view class="muted mt-s">读取系统日历事件，选择后复制为本人行程</view>
        </view>
        <text class="link" @click="loadSystemEvents">刷新</text>
      </view>
      <view v-if="events.length === 0" class="empty">暂无系统日历事件</view>
      <view v-for="(event, index) in events" :key="index" class="event-row">
        <view class="event-main">
          <view class="event-title">{{ event.title }}</view>
          <view class="sub">
            {{ event.startTime.slice(5, 16).replace('T', ' ') }}
            <text v-if="event.location"> · {{ event.location }}</text>
          </view>
        </view>
        <view class="import-btn" @click="importEvent(event)">导入</view>
      </view>
      <view
        v-if="events.length > 0"
        class="btn-ghost mt"
        @click="importAllEvents"
      >
        全部导入（{{ events.length }}）
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import {
  checkPermissions,
  exportToSystemCalendar,
  importFromSystemCalendar,
  isSupported,
  openAppSettings
} from '@/services/calendar';
import { today } from '@/utils/format';

const supported = ref(false);
const granted = ref(false);
const startDate = ref(today());
const endDate = ref(today());
const events = ref([]);
const exporting = ref(false);

function refreshPermission() {
  const state = checkPermissions();
  supported.value = state.supported;
  granted.value = state.granted;
  if (isSupported() && state.granted) loadSystemEvents();
}

function openSettings() {
  openAppSettings();
  uni.showToast({ title: '请在设置中开启日历权限', icon: 'none' });
}

async function exportSchedules() {
  if (!granted.value) {
    uni.showToast({ title: '请先授予日历权限', icon: 'none' });
    return;
  }
  exporting.value = true;
  try {
    const list = await scheduleApi.list({
      startDate: startDate.value,
      endDate: endDate.value
    });
    if (!list || list.length === 0) {
      uni.showToast({ title: '该范围没有行程', icon: 'none' });
      return;
    }
    const result = await exportToSystemCalendar(list);
    uni.showToast({
      title: `已写入 ${result.written} 条，跳过 ${result.skipped} 条`,
      icon: 'none'
    });
  } catch (e) {
    uni.showToast({ title: e.message || '导出失败', icon: 'none' });
  } finally {
    exporting.value = false;
  }
}

async function loadSystemEvents() {
  if (!granted.value) return;
  try {
    events.value = await importFromSystemCalendar(
      startDate.value,
      endDate.value
    );
  } catch (e) {
    uni.showToast({ title: e.message || '读取失败', icon: 'none' });
  }
}

async function createFromEvent(event) {
  await scheduleApi.create({
    title: event.title,
    location: event.location,
    startTime: event.startTime,
    endTime: event.endTime,
    remark: event.description,
    source: 4
  });
}

async function importEvent(event) {
  try {
    await createFromEvent(event);
    uni.showToast({ title: '已导入为行程', icon: 'success' });
    events.value = events.value.filter(
      (item) => item.systemId !== event.systemId
    );
  } catch (e) {
    uni.showToast({ title: e.message || '导入失败', icon: 'none' });
  }
}

async function importAllEvents() {
  const res = await uni.showModal({
    title: '全部导入',
    content: `将导入 ${events.value.length} 条系统日历事件，确定继续？`
  });
  if (!res.confirm) return;
  let count = 0;
  for (const event of events.value) {
    try {
      await createFromEvent(event);
      count += 1;
    } catch (e) {
      // 单条失败继续
    }
  }
  uni.showToast({ title: `已导入 ${count} 条`, icon: 'none' });
  events.value = [];
}

onShow(refreshPermission);
</script>

<style scoped>
.mt {
  margin-top: 20rpx;
}
.mt-s {
  margin-top: 8rpx;
}
.link {
  color: #f2664c;
  font-size: 26rpx;
}
.picker {
  min-width: 220rpx;
  height: 84rpx;
  line-height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
  text-align: center;
}
.tag.ok {
  background: #e8f6ee;
  color: #2e9e6b;
}
.tag.warn {
  background: #fdf0e2;
  color: #e08a2b;
}
.offline-tip {
  background: #fdf0e2;
  color: #e08a2b;
  font-size: 24rpx;
  padding: 16rpx 22rpx;
  border-radius: 14rpx;
}
.event-row {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.event-row:last-child {
  border-bottom: none;
}
.event-main {
  flex: 1;
}
.event-title {
  font-size: 28rpx;
  font-weight: 500;
}
.import-btn {
  padding: 10rpx 26rpx;
  border-radius: 999rpx;
  background: #fdede8;
  color: #f2664c;
  font-size: 24rpx;
}
</style>

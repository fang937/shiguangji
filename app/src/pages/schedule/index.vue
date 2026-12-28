<template>
  <view class="page schedule-page">
    <view class="date-head">
      <view class="date-main" @click="openDateFilter">
        <view class="date-title tabular">{{ headerTitle }}</view>
        <view class="date-sub">{{ headerSub }}</view>
      </view>
      <view class="date-nav">
        <view v-if="!isDefaultToday" class="nav-btn center" @click="resetToToday">
          今
        </view>
        <view class="nav-btn" @click="openDateFilter">
          <view class="li-icon li-sm li-calendar-black"></view>
        </view>
      </view>
    </view>

    <view class="action-row">
      <view class="btn-17 sm flex-1" @click="goCreate">
        <view class="text-container"><text class="text">+ 新建行程</text></view>
      </view>
      <view class="btn-17 sm flex-1" @click="goVoiceParse">
        <view class="text-container">
          <text class="text">语音录入</text>
        </view>
      </view>
      <view class="btn-17 sm flex-1" @click="goPlan">
        <view class="text-container"><text class="text">AI 排程</text></view>
      </view>
    </view>

    <view class="super-banner" @click="goTimetable">
      <view class="sb-icon-wrap">
        <view class="li-icon li-grid"></view>
      </view>
      <view class="sb-left">
        <view class="sb-title">超级课程表 · 周视图</view>
        <view class="sb-sub">PDF/截图识课，自动编排待办至空闲时段</view>
      </view>
      <text class="sb-btn">进入 ›</text>
    </view>

    <view v-if="list.length === 0" class="card">
      <view class="empty">
        {{
          filter.mode === 'single_day'
            ? '当天暂无行程，点击右上角日历可切换日期或时间段'
            : '所选时段内暂无行程，可调整日历范围或新建行程'
        }}
      </view>
    </view>

    <template v-for="group in groupedList" :key="group.date">
      <view v-if="isMultiDayRange" class="group-date-head tabular">
        {{ group.label }}
      </view>
      <view
        v-for="item in group.items"
        :key="`${group.date}_${item.id}`"
        class="card schedule-card"
      >
        <view class="schedule-row" @click="goEdit(item.id)">
          <view class="time-col tabular">
            <text class="time">{{ formatClock(item.startTime) }}</text>
            <text class="time-end">{{ formatEndClockLabel(item) }}</text>
          </view>
          <view class="timeline-bar" :class="displayStatus(item).bar"></view>
          <view class="schedule-main">
            <view class="schedule-title">{{ item.title }}</view>
            <view class="schedule-meta">
              <text class="meta-text">{{ item.location || '未填写地点' }}</text>
              <text v-if="isCrossDayItem(item)" class="tag info">跨天</text>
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
          <text class="action" @click="goShare(item.id)">分享给好友</text>
          <text class="action danger" @click="remove(item)">删除</text>
        </view>
      </view>
    </template>

    <view class="section-head">
      <text class="section-name">快捷入口</text>
    </view>
    <view class="card quick-card">
      <view class="cell" @click="goCampus">
        <view class="entry-icon ei-green"><view class="li-icon li-sm li-scan"></view></view>
        <view class="cell-main">
          <view class="cell-title">PDF / 截图识课 &amp; 学习通导入</view>
          <view class="cell-desc">识别教务 PDF 课表、作业 DDL 与周课表</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="goCalendar">
        <view class="entry-icon ei-blue"><view class="li-icon li-sm li-calendar"></view></view>
        <view class="cell-main">
          <view class="cell-title">导入日历行程（手机日历 / .ics）</view>
          <view class="cell-desc">读取系统日历或 .ics 文件批量落库</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="goPaste">
        <view class="entry-icon ei-gray"><view class="li-icon li-sm li-link"></view></view>
        <view class="cell-main">
          <view class="cell-title">粘贴好友行程链接</view>
          <view class="cell-desc">单向复制为本人行程，不做状态同步</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="goGrant">
        <view class="entry-icon ei-green"><view class="li-icon li-sm li-users"></view></view>
        <view class="cell-main">
          <view class="cell-title">查看好友忙闲</view>
          <view class="cell-desc">查看授权范围内的空闲与忙碌时段</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <DateTimeRangeModal
      v-model:visible="filterModalVisible"
      title="选择日期或时间段"
      :modes="['single_day', 'day_time_range', 'multi_day_range']"
      preset-type="schedule"
      :value="filter"
      @confirm="onFilterConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import DateTimeRangeModal from '@/components/DateTimeRangeModal.vue';
import { scheduleApi } from '@/api/schedule';
import { requireLogin } from '@/utils/auth';
import { formatClock, today } from '@/utils/format';
import { SCHEDULE_STATUS_TEXT } from '@/utils/constants';

const filter = ref({
  mode: 'single_day',
  startDate: today(),
  endDate: today(),
  startTime: '00:00',
  endTime: '23:59'
});
const filterModalVisible = ref(false);
const list = ref([]);

const isMultiDayRange = computed(
  () => filter.value.mode === 'multi_day_range' && filter.value.startDate !== filter.value.endDate
);

const isDefaultToday = computed(
  () => filter.value.mode === 'single_day' && filter.value.startDate === today()
);

function shortDate(dateStr) {
  if (!dateStr) return '';
  const [, month, day] = dateStr.split('-');
  return `${Number(month)}月${Number(day)}日`;
}

function weekdayOf(dateStr) {
  const d = new Date(`${dateStr}T00:00:00`);
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
}

const headerTitle = computed(() => {
  if (filter.value.mode === 'multi_day_range' && filter.value.endDate !== filter.value.startDate) {
    return `${shortDate(filter.value.startDate)} — ${shortDate(filter.value.endDate)}`;
  }
  return shortDate(filter.value.startDate);
});

const headerSub = computed(() => {
  const sd = filter.value.startDate;
  const wk = weekdayOf(sd);
  if (filter.value.mode === 'single_day') {
    return sd === today() ? `今天 · ${wk}（点图标选日期/时段）` : `${wk} · 点日历切换`;
  }
  if (filter.value.mode === 'day_time_range') {
    return `${wk} · ${filter.value.startTime}—${filter.value.endTime}`;
  }
  return `${filter.value.startTime} — ${filter.value.endTime} · 共 ${list.value.length} 条`;
});

const groupedList = computed(() => {
  if (!isMultiDayRange.value) {
    return [{ date: filter.value.startDate, label: '', items: list.value }];
  }
  const map = {};
  (list.value || []).forEach((item) => {
    const key = item.startTime ? String(item.startTime).slice(0, 10) : filter.value.startDate;
    if (!map[key]) map[key] = [];
    map[key].push(item);
  });
  return Object.keys(map)
    .sort()
    .map((dateKey) => ({
      date: dateKey,
      label: `${shortDate(dateKey)} · ${weekdayOf(dateKey)}`,
      items: map[dateKey]
    }));
});

function isCrossDayItem(item) {
  if (!item.startTime || !item.endTime) return false;
  return String(item.startTime).slice(0, 10) !== String(item.endTime).slice(0, 10);
}

function formatEndClockLabel(item) {
  if (!item.endTime) return '';
  if (isCrossDayItem(item)) {
    const md = `${Number(String(item.endTime).slice(5, 7))}/${Number(String(item.endTime).slice(8, 10))}`;
    return `${md} ${formatClock(item.endTime)}`;
  }
  return formatClock(item.endTime);
}

function statusText(status) {
  return SCHEDULE_STATUS_TEXT[status] || '';
}

function displayStatus(item) {
  if (item.status === 3) return { text: '已取消', cls: '', bar: 'muted' };
  if (item.status === 2) return { text: '已完成', cls: 'ok', bar: 'ok' };
  const now = new Date();
  const start = item.startTime ? new Date(item.startTime) : null;
  const end = item.endTime ? new Date(item.endTime) : null;
  if (start && now < start) return { text: '待开始', cls: '', bar: 'primary' };
  if (start && end && now >= start && now < end) {
    return { text: '进行中', cls: 'info', bar: 'primary' };
  }
  if (end && now >= end) return { text: '已结束', cls: 'warn', bar: 'warn' };
  return { text: statusText(item.status), cls: '', bar: 'primary' };
}

function openDateFilter() {
  filterModalVisible.value = true;
}

function onFilterConfirm(payload) {
  filter.value = {
    mode: payload.mode,
    startDate: payload.startDate || today(),
    endDate: payload.endDate || payload.startDate || today(),
    startTime: payload.startTime || '00:00',
    endTime: payload.endTime || '23:59'
  };
  load();
}

function resetToToday() {
  const t = today();
  filter.value = {
    mode: 'single_day',
    startDate: t,
    endDate: t,
    startTime: '00:00',
    endTime: '23:59'
  };
  load();
}

async function load() {
  if (!requireLogin()) return;
  const raw = await scheduleApi.list({
    startDate: filter.value.startDate,
    endDate: filter.value.endDate
  });
  let rows = Array.isArray(raw) ? raw : [];
  if (filter.value.mode === 'day_time_range' || filter.value.mode === 'multi_day_range') {
    const startBound = `${filter.value.startDate}T${filter.value.startTime}:00`;
    const endBound = `${filter.value.endDate}T${filter.value.endTime}:59`;
    rows = rows.filter((item) => {
      if (!item.startTime || !item.endTime) return true;
      return String(item.startTime) <= endBound && String(item.endTime) >= startBound;
    });
  }
  list.value = rows;
}

function goCreate() {
  uni.navigateTo({ url: `/pages/schedule/edit?date=${filter.value.startDate}` });
}
function goVoiceParse() {
  uni.navigateTo({ url: '/pages/todo/parse?autoVoice=1' });
}
function goEdit(id) {
  uni.navigateTo({ url: `/pages/schedule/edit?id=${id}` });
}
function goShare(id) {
  uni.navigateTo({ url: `/pages/share/create?scheduleId=${id}` });
}
function goPlan() {
  uni.navigateTo({ url: `/pages/schedule/plan?date=${filter.value.startDate}` });
}
function goTimetable() {
  uni.navigateTo({ url: '/pages/schedule/timetable' });
}
function goCampus() {
  uni.navigateTo({ url: '/pages/schedule/campus' });
}
function goCalendar() {
  uni.navigateTo({ url: '/pages/calendar/index' });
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
  const focusDate = uni.getStorageSync('schedule_focus_date');
  if (focusDate) {
    uni.removeStorageSync('schedule_focus_date');
    filter.value = {
      mode: 'single_day',
      startDate: focusDate,
      endDate: focusDate,
      startTime: '00:00',
      endTime: '23:59'
    };
  }
  load();
});
</script>

<style scoped>
.schedule-page {
  padding-top: 16rpx;
}
.date-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6rpx 4rpx 22rpx;
  gap: 14rpx;
}
.date-main {
  flex: 1;
  min-width: 0;
}
.date-title {
  font-family: var(--font-display);
  font-size: 40rpx;
  font-weight: 800;
  color: #000;
  letter-spacing: 1rpx;
  line-height: 1.25;
}
.date-sub {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #4b5563;
}
.date-nav {
  display: flex;
  align-items: center;
  gap: 10rpx;
  flex-shrink: 0;
}
.nav-btn {
  min-width: 66rpx;
  height: 66rpx;
  padding: 0 14rpx;
  box-sizing: border-box;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  box-shadow: 3px 3px 0 #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.nav-btn.center {
  background: #000;
  border-color: #000;
  color: #ffffff;
  font-size: 25rpx;
}
.action-row {
  display: flex;
  gap: 12rpx;
  margin-bottom: 18rpx;
}
.group-date-head {
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 800;
  color: #000;
  padding: 10rpx 8rpx 8rpx;
}
.super-banner {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 20rpx 22rpx;
  margin-bottom: 28rpx;
  display: flex;
  align-items: center;
  gap: 16rpx;
  box-shadow: 6px 6px 0 #000;
}
.sb-icon-wrap {
  width: 72rpx;
  height: 72rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.sb-left {
  flex: 1;
  min-width: 0;
}
.sb-title {
  font-size: 27rpx;
  font-weight: 800;
  color: #000;
}
.sb-sub {
  margin-top: 4rpx;
  font-size: 22rpx;
  color: #4b5563;
}
.sb-btn {
  flex-shrink: 0;
  padding: 8rpx 20rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 23rpx;
  font-weight: 700;
}
.schedule-card {
  padding: 22rpx 26rpx;
}
.schedule-row {
  display: flex;
  align-items: center;
}
.time-col {
  width: 112rpx;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}
.time {
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 700;
  color: #000;
}
.time-end {
  margin-top: 2rpx;
  font-size: 21rpx;
  color: #4b5563;
}
.timeline-bar {
  width: 6rpx;
  height: 60rpx;
  border-radius: 0;
  background: #000;
  margin: 0 20rpx 0 8rpx;
  flex-shrink: 0;
}
.timeline-bar.ok {
  background: #06c755;
}
.timeline-bar.warn {
  background: #f59e0b;
}
.timeline-bar.muted {
  background: #9aa1ab;
}
.schedule-main {
  flex: 1;
  min-width: 0;
}
.schedule-title {
  font-size: 30rpx;
  font-weight: 700;
  color: #000;
}
.schedule-meta {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 8rpx;
  flex-wrap: wrap;
}
.meta-text {
  font-size: 23rpx;
  color: #4b5563;
}
.remark {
  margin-top: 14rpx;
  font-size: 24rpx;
  color: #374151;
  background: #ffffff;
  border: 1.5px solid #000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000;
  padding: 12rpx 18rpx;
}
.schedule-actions {
  display: flex;
  justify-content: flex-end;
  gap: 28rpx;
  margin-top: 14rpx;
  padding-top: 14rpx;
  border-top: 1.5px solid #000;
}
.action {
  font-size: 24rpx;
  font-family: var(--font-display);
  font-weight: 700;
  color: #111827;
}
.action.danger {
  color: #dc2626;
}
.quick-card {
  padding: 6rpx 24rpx;
}
.entry-icon {
  width: 64rpx;
  height: 64rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.ei-green,
.ei-blue,
.ei-gray {
  background: #ffffff;
}
</style>

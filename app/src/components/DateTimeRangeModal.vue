<template>
  <view v-if="visible" class="dtr-mask" @click="close">
    <view class="dtr-panel" @click.stop>
      <view class="dtr-head">
        <text class="dtr-cancel" @click="close">取消</text>
        <text class="dtr-title">{{ title }}</text>
        <text class="dtr-confirm" @click="confirm">确定</text>
      </view>

      <scroll-view scroll-y class="dtr-body">
        <!-- 模式切换栏 -->
        <view v-if="availableModes.length > 1" class="dtr-modes">
          <view
            v-for="m in availableModes"
            :key="m.key"
            class="dtr-mode-item"
            :class="{ active: currentMode === m.key }"
            @click="switchMode(m.key)"
          >
            {{ m.label }}
          </view>
        </view>

        <!-- 选中的摘要条 -->
        <view class="dtr-summary">
          <view class="li-icon li-sm li-calendar-black"></view>
          <text class="dtr-summary-text tabular">{{ summaryText }}</text>
        </view>

        <!-- 多天免打扰子模式 -->
        <view
          v-if="allowMultiDaySubMode && currentMode === 'multi_day_range'"
          class="dtr-submode"
        >
          <view
            class="dtr-submode-item"
            :class="{ active: !multiDayRepeatDaily }"
            @click="multiDayRepeatDaily = false"
          >
            连续免打扰
          </view>
          <view
            class="dtr-submode-item"
            :class="{ active: multiDayRepeatDaily }"
            @click="multiDayRepeatDaily = true"
          >
            多天内每日该时段
          </view>
        </view>

        <!-- 日历视图（单日 / 某天时段 / 多天时段显示） -->
        <view v-if="showCalendar" class="dtr-calendar">
          <view class="dtr-quick-pills">
            <view
              v-for="q in activeQuickDatePills"
              :key="q.key"
              class="dtr-pill"
              @click="applyQuickDate(q.key)"
            >
              {{ q.label }}
            </view>
          </view>

          <view class="dtr-cal-head">
            <view class="dtr-cal-nav" @click="shiftMonth(-1)">‹</view>
            <text class="dtr-cal-month tabular">{{ viewYear }}年{{ viewMonth }}月</text>
            <view class="dtr-cal-nav-group">
              <text class="dtr-cal-today" @click="jumpToday">今天</text>
              <view class="dtr-cal-nav" @click="shiftMonth(1)">›</view>
            </view>
          </view>

          <view class="dtr-week-row">
            <text v-for="w in weekHeaders" :key="w" class="dtr-week-cell">{{ w }}</text>
          </view>

          <view class="dtr-grid">
            <view
              v-for="cell in calendarCells"
              :key="cell.date"
              class="dtr-cell-wrap"
              :class="{
                'in-range': isInSelectedRange(cell.date),
                'range-start': isRangeStart(cell.date),
                'range-end': isRangeEnd(cell.date),
                'single-range':
                  currentMode === 'multi_day_range' &&
                  startDate &&
                  endDate &&
                  startDate === endDate &&
                  cell.date === startDate
              }"
              @click="onPickDay(cell)"
            >
              <view
                class="dtr-day"
                :class="{
                  muted: !cell.inMonth,
                  today: cell.date === todayStr,
                  selected: isSelectedEdge(cell.date)
                }"
              >
                {{ cell.day }}
              </view>
            </view>
          </view>

          <view v-if="currentMode === 'multi_day_range'" class="dtr-cal-hint">
            {{
              rangePickingEnd
                ? '请再点选结束日期（若早于开始日期将自动交换）'
                : '点选开始日期与结束日期即可选定多天范围'
            }}
          </view>
        </view>

        <!-- 时间段选择区（每天 / 某天时段 / 多天时段显示） -->
        <view v-if="showTimeSection" class="dtr-time-section">
          <view class="dtr-time-label">
            {{
              currentMode === 'multi_day_range' && !multiDayRepeatDaily
                ? '起止时间点（开始日期 → 结束日期）'
                : '时间段'
            }}
          </view>
          <view class="dtr-time-row">
            <view class="dtr-time-pill" @click="openTimePicker('start')">
              <text class="dtr-time-cap">
                {{
                  currentMode === 'multi_day_range' && !multiDayRepeatDaily
                    ? `${shortDate(startDate)} 开始`
                    : '开始时间'
                }}
              </text>
              <text class="dtr-time-val tabular">{{ startTime }}</text>
            </view>
            <text class="dtr-time-sep">—</text>
            <view class="dtr-time-pill" @click="openTimePicker('end')">
              <text class="dtr-time-cap">
                {{
                  currentMode === 'multi_day_range' && !multiDayRepeatDaily
                    ? `${shortDate(endDate || startDate)} 结束`
                    : '结束时间'
                }}
              </text>
              <text class="dtr-time-val tabular">{{ endTime }}</text>
            </view>
          </view>

          <view class="dtr-time-presets">
            <view
              v-for="p in timePresets"
              :key="p.label"
              class="dtr-time-preset"
              :class="{ active: startTime === p.start && endTime === p.end }"
              @click="applyTimePreset(p)"
            >
              {{ p.label }}
            </view>
          </view>
        </view>
      </scroll-view>
    </view>

    <TimePickerModal
      v-model:visible="tpVisible"
      :value="tpField === 'start' ? startTime : endTime"
      :title="tpField === 'start' ? '选择开始时间' : '选择结束时间'"
      :presets="tpPresets"
      @confirm="onTimeConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import TimePickerModal from '@/components/TimePickerModal.vue';
import { addDays, formatDate, today } from '@/utils/format';

const MODE_LABELS = {
  daily: '每天固定',
  single_day: '指定日期',
  day_time_range: '某天时段',
  multi_day_range: '多天时段'
};

const props = defineProps({
  visible: { type: Boolean, default: false },
  title: { type: String, default: '选择日期与时间段' },
  modes: {
    type: Array,
    default: () => ['single_day', 'day_time_range', 'multi_day_range']
  },
  value: {
    type: Object,
    default: () => ({})
  },
  allowMultiDaySubMode: { type: Boolean, default: false },
  presetType: { type: String, default: 'schedule' }
});

const emit = defineEmits(['update:visible', 'confirm']);

const weekHeaders = ['一', '二', '三', '四', '五', '六', '日'];
const todayStr = today();

const currentMode = ref('single_day');
const startDate = ref(todayStr);
const endDate = ref(todayStr);
const startTime = ref('09:00');
const endTime = ref('18:00');
const multiDayRepeatDaily = ref(false);
const rangePickingEnd = ref(false);

const viewYear = ref(Number(todayStr.slice(0, 4)));
const viewMonth = ref(Number(todayStr.slice(5, 7)));

const tpVisible = ref(false);
const tpField = ref('start');

const availableModes = computed(() =>
  (props.modes || []).map((key) => ({ key, label: MODE_LABELS[key] || key }))
);

const showCalendar = computed(() => currentMode.value !== 'daily');
const showTimeSection = computed(() => currentMode.value !== 'single_day');

const activeQuickDatePills = computed(() => {
  if (currentMode.value === 'multi_day_range') {
    return [
      { key: 'next3', label: '近3天' },
      { key: 'thisWeek', label: '本周' },
      { key: 'next7', label: '近7天' },
      { key: 'thisMonth', label: '本月' }
    ];
  }
  return [
    { key: 'today', label: '今天' },
    { key: 'tomorrow', label: '明天' },
    { key: 'after2', label: '后天' }
  ];
});

const timePresets = computed(() => {
  if (props.presetType === 'quiet') {
    return [
      { label: '夜间 23:00-07:00', start: '23:00', end: '07:00' },
      { label: '午休 12:30-14:00', start: '12:30', end: '14:00' },
      { label: '晚间 22:00-08:00', start: '22:00', end: '08:00' },
      { label: '全天 00:00-23:59', start: '00:00', end: '23:59' }
    ];
  }
  return [
    { label: '全天 00:00-23:59', start: '00:00', end: '23:59' },
    { label: '上午 08:00-12:00', start: '08:00', end: '12:00' },
    { label: '下午 14:00-18:00', start: '14:00', end: '18:00' },
    { label: '晚上 19:00-22:00', start: '19:00', end: '22:00' }
  ];
});

const tpPresets = computed(() =>
  props.presetType === 'quiet'
    ? ['07:00', '08:00', '12:30', '14:00', '22:00', '23:00']
    : ['08:00', '09:00', '12:00', '14:00', '18:00', '22:00']
);

const calendarCells = computed(() => {
  const y = viewYear.value;
  const m = viewMonth.value;
  const firstDay = new Date(y, m - 1, 1);
  // 周一为一周第一天：0..6
  const startOffset = (firstDay.getDay() + 6) % 7;
  const startCellDate = new Date(y, m - 1, 1 - startOffset);
  const cells = [];
  for (let i = 0; i < 42; i += 1) {
    const d = new Date(
      startCellDate.getFullYear(),
      startCellDate.getMonth(),
      startCellDate.getDate() + i
    );
    cells.push({
      date: formatDate(d),
      day: d.getDate(),
      inMonth: d.getMonth() === m - 1
    });
  }
  return cells;
});

const summaryText = computed(() => {
  if (currentMode.value === 'daily') {
    const cross = endTime.value <= startTime.value ? '（次日）' : '';
    return `每天 ${startTime.value} — ${endTime.value}${cross}`;
  }
  if (currentMode.value === 'single_day') {
    return `${formatDateLabel(startDate.value)} 全天`;
  }
  if (currentMode.value === 'day_time_range') {
    const cross =
      props.presetType === 'quiet' && endTime.value <= startTime.value ? '（至次日）' : '';
    return `${formatDateLabel(startDate.value)} ${startTime.value} — ${endTime.value}${cross}`;
  }
  const sd = startDate.value || todayStr;
  const ed = endDate.value || sd;
  if (multiDayRepeatDaily.value) {
    const cross = endTime.value <= startTime.value ? '（次日）' : '';
    return `${shortDate(sd)} 至 ${shortDate(ed)} · 每日 ${startTime.value}—${endTime.value}${cross}`;
  }
  return `${shortDate(sd)} ${startTime.value} — ${shortDate(ed)} ${endTime.value}`;
});

function shortDate(dateStr) {
  if (!dateStr || dateStr.length < 10) return '';
  return `${Number(dateStr.slice(5, 7))}月${Number(dateStr.slice(8, 10))}日`;
}

function formatDateLabel(dateStr) {
  if (!dateStr) return '';
  const d = new Date(`${dateStr}T00:00:00`);
  const wk = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
  return `${shortDate(dateStr)}（${wk}）`;
}

function syncViewToDate(dateStr) {
  if (!dateStr || dateStr.length < 10) return;
  viewYear.value = Number(dateStr.slice(0, 4));
  viewMonth.value = Number(dateStr.slice(5, 7));
}

watch(
  () => props.visible,
  (open) => {
    if (!open) return;
    const v = props.value || {};
    const validModes = props.modes || ['single_day'];
    currentMode.value = validModes.includes(v.mode) ? v.mode : validModes[0];
    startDate.value = v.startDate || today();
    endDate.value = v.endDate || startDate.value;
    startTime.value =
      v.startTime || (props.presetType === 'quiet' ? '23:00' : '08:00');
    endTime.value =
      v.endTime || (props.presetType === 'quiet' ? '07:00' : '22:00');
    multiDayRepeatDaily.value = !!v.multiDayRepeatDaily;
    rangePickingEnd.value = false;
    syncViewToDate(startDate.value);
  },
  { immediate: true }
);

function switchMode(mode) {
  currentMode.value = mode;
  rangePickingEnd.value = false;
  if (mode === 'multi_day_range' && (!endDate.value || endDate.value < startDate.value)) {
    endDate.value = addDays(startDate.value || today(), 2);
  }
  if (mode === 'single_day' || mode === 'day_time_range') {
    endDate.value = startDate.value;
  }
}

function shiftMonth(delta) {
  let y = viewYear.value;
  let m = viewMonth.value + delta;
  if (m < 1) {
    m = 12;
    y -= 1;
  } else if (m > 12) {
    m = 1;
    y += 1;
  }
  viewYear.value = y;
  viewMonth.value = m;
}

function jumpToday() {
  const t = today();
  syncViewToDate(t);
  if (currentMode.value === 'multi_day_range') {
    startDate.value = t;
    endDate.value = t;
    rangePickingEnd.value = true;
  } else {
    startDate.value = t;
    endDate.value = t;
  }
}

function applyQuickDate(key) {
  const t = today();
  if (key === 'today') {
    startDate.value = t;
    endDate.value = t;
  } else if (key === 'tomorrow') {
    const d = addDays(t, 1);
    startDate.value = d;
    endDate.value = d;
  } else if (key === 'after2') {
    const d = addDays(t, 2);
    startDate.value = d;
    endDate.value = d;
  } else if (key === 'next3') {
    startDate.value = t;
    endDate.value = addDays(t, 2);
    rangePickingEnd.value = false;
  } else if (key === 'thisWeek') {
    const now = new Date(`${t}T00:00:00`);
    const offset = (now.getDay() + 6) % 7;
    const monday = addDays(t, -offset);
    startDate.value = monday;
    endDate.value = addDays(monday, 6);
    rangePickingEnd.value = false;
  } else if (key === 'next7') {
    startDate.value = t;
    endDate.value = addDays(t, 6);
    rangePickingEnd.value = false;
  } else if (key === 'thisMonth') {
    const now = new Date(`${t}T00:00:00`);
    const first = new Date(now.getFullYear(), now.getMonth(), 1);
    const last = new Date(now.getFullYear(), now.getMonth() + 1, 0);
    startDate.value = formatDate(first);
    endDate.value = formatDate(last);
    rangePickingEnd.value = false;
  }
  syncViewToDate(startDate.value);
}

function onPickDay(cell) {
  const picked = cell.date;
  if (!cell.inMonth) {
    syncViewToDate(picked);
  }
  if (currentMode.value !== 'multi_day_range') {
    startDate.value = picked;
    endDate.value = picked;
    return;
  }
  if (!rangePickingEnd.value) {
    startDate.value = picked;
    endDate.value = picked;
    rangePickingEnd.value = true;
  } else {
    if (picked < startDate.value) {
      endDate.value = startDate.value;
      startDate.value = picked;
    } else {
      endDate.value = picked;
    }
    rangePickingEnd.value = false;
  }
}

function isSelectedEdge(dateStr) {
  if (currentMode.value === 'multi_day_range') {
    return dateStr === startDate.value || dateStr === (endDate.value || startDate.value);
  }
  return dateStr === startDate.value;
}

function isRangeStart(dateStr) {
  return (
    currentMode.value === 'multi_day_range' &&
    startDate.value &&
    endDate.value &&
    startDate.value !== endDate.value &&
    dateStr === startDate.value
  );
}

function isRangeEnd(dateStr) {
  return (
    currentMode.value === 'multi_day_range' &&
    startDate.value &&
    endDate.value &&
    startDate.value !== endDate.value &&
    dateStr === endDate.value
  );
}

function isInSelectedRange(dateStr) {
  if (currentMode.value !== 'multi_day_range' || !startDate.value || !endDate.value) {
    return false;
  }
  if (startDate.value === endDate.value) return false;
  return dateStr >= startDate.value && dateStr <= endDate.value;
}

function openTimePicker(field) {
  tpField.value = field;
  tpVisible.value = true;
}

function onTimeConfirm(val) {
  if (tpField.value === 'start') {
    startTime.value = val;
  } else {
    endTime.value = val;
  }
}

function applyTimePreset(p) {
  startTime.value = p.start;
  endTime.value = p.end;
}

function close() {
  emit('update:visible', false);
}

function confirm() {
  const mode = currentMode.value;
  const sd = startDate.value || today();
  const ed = mode === 'multi_day_range' ? endDate.value || sd : sd;

  if (mode === 'daily') {
    if (startTime.value === endTime.value) {
      uni.showToast({ title: '开始和结束时间不能相同', icon: 'none' });
      return;
    }
  } else if (mode === 'day_time_range') {
    if (props.presetType !== 'quiet' && endTime.value <= startTime.value) {
      uni.showToast({ title: '结束时间须晚于开始时间', icon: 'none' });
      return;
    }
    if (props.presetType === 'quiet' && endTime.value === startTime.value) {
      uni.showToast({ title: '开始和结束时间不能相同', icon: 'none' });
      return;
    }
  } else if (mode === 'multi_day_range') {
    if (multiDayRepeatDaily.value) {
      if (startTime.value === endTime.value) {
        uni.showToast({ title: '开始和结束时间不能相同', icon: 'none' });
        return;
      }
    } else {
      const startFull = `${sd} ${startTime.value}`;
      const endFull = `${ed} ${endTime.value}`;
      if (endFull <= startFull) {
        uni.showToast({ title: '结束时间须晚于开始时间', icon: 'none' });
        return;
      }
    }
  }

  emit('confirm', {
    mode,
    startDate: mode === 'daily' ? '' : sd,
    endDate: mode === 'daily' ? '' : ed,
    startTime: mode === 'single_day' ? '00:00' : startTime.value,
    endTime: mode === 'single_day' ? '23:59' : endTime.value,
    multiDayRepeatDaily: mode === 'multi_day_range' ? multiDayRepeatDaily.value : false
  });
  emit('update:visible', false);
}
</script>

<style scoped>
.dtr-mask {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  z-index: 1200;
}
/* #ifdef H5 */
@media (min-width: 768px) {
  .dtr-mask {
    align-items: center;
    padding: 24px;
  }
}
/* #endif */
.dtr-panel {
  width: 100%;
  max-width: 440px;
  max-height: 88vh;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: 8px 8px 0 #000;
}
/* #ifdef H5 */
@media (min-width: 768px) {
  .dtr-panel {
    border-radius: 0;
    max-width: 420px;
    box-shadow: 8px 8px 0 #000;
  }
}
/* #endif */
.dtr-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24rpx 30rpx;
  border-bottom: 2px solid #000;
  flex-shrink: 0;
}
.dtr-title {
  font-family: var(--font-display);
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
}
.dtr-cancel {
  font-size: 28rpx;
  color: #4b5563;
  padding: 6rpx 8rpx;
}
.dtr-confirm {
  font-size: 28rpx;
  font-weight: 800;
  color: #000;
  padding: 6rpx 8rpx;
}
.dtr-body {
  padding: 20rpx 26rpx 36rpx;
  box-sizing: border-box;
  max-height: 76vh;
}
.dtr-modes {
  display: flex;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 0;
  margin-bottom: 18rpx;
}
.dtr-mode-item {
  flex: 1;
  text-align: center;
  font-size: 24rpx;
  color: #374151;
  padding: 14rpx 4rpx;
  border-radius: 0;
  font-weight: 600;
}
.dtr-mode-item + .dtr-mode-item {
  border-left: 1.5px solid #000;
}
.dtr-mode-item.active {
  background: #000;
  color: #ffffff;
  font-weight: 700;
}
.dtr-summary {
  display: flex;
  align-items: center;
  gap: 10rpx;
  background: #f5f6f8;
  border: 2px solid #000;
  border-radius: 0;
  padding: 14rpx 18rpx;
  margin-bottom: 16rpx;
}
.dtr-summary-text {
  font-size: 25rpx;
  font-weight: 700;
  color: #000;
}
.dtr-submode {
  display: flex;
  gap: 12rpx;
  margin-bottom: 16rpx;
}
.dtr-submode-item {
  flex: 1;
  text-align: center;
  padding: 12rpx 8rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  font-size: 23rpx;
  font-weight: 600;
  color: #374151;
}
.dtr-submode-item.active {
  background: #000;
  border-color: #000;
  color: #ffffff;
  font-weight: 700;
}
.dtr-calendar {
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 18rpx 14rpx 14rpx;
  margin-bottom: 18rpx;
  box-shadow: 4px 4px 0 #000;
}
.dtr-quick-pills {
  display: flex;
  gap: 10rpx;
  flex-wrap: wrap;
  margin-bottom: 16rpx;
  padding: 0 6rpx;
}
.dtr-pill {
  padding: 8rpx 20rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  font-size: 22rpx;
  color: #000;
  font-weight: 600;
}
.dtr-pill:active {
  background: #000;
  color: #ffffff;
}
.dtr-cal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 8rpx 14rpx;
}
.dtr-cal-month {
  font-family: var(--font-display);
  font-size: 29rpx;
  font-weight: 800;
  color: #000;
}
.dtr-cal-nav-group {
  display: flex;
  align-items: center;
  gap: 12rpx;
}
.dtr-cal-today {
  font-size: 22rpx;
  color: #000;
  background: #ffffff;
  border: 1.5px solid #000;
  border-radius: 0;
  padding: 6rpx 16rpx;
  font-weight: 700;
}
.dtr-cal-nav {
  width: 52rpx;
  height: 52rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30rpx;
  font-weight: 700;
  color: #000;
}
.dtr-week-row {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  margin-bottom: 6rpx;
}
.dtr-week-cell {
  text-align: center;
  font-size: 22rpx;
  color: #4b5563;
  font-weight: 700;
  padding: 6rpx 0;
}
.dtr-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  row-gap: 6rpx;
}
.dtr-cell-wrap {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 66rpx;
}
.dtr-cell-wrap.in-range {
  background: #e5e7eb;
}
.dtr-cell-wrap.range-start {
  border-radius: 0;
}
.dtr-cell-wrap.range-end {
  border-radius: 0;
}
.dtr-cell-wrap.single-range {
  border-radius: 0;
}
.dtr-day {
  width: 58rpx;
  height: 58rpx;
  border-radius: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 25rpx;
  font-weight: 600;
  color: #111827;
}
.dtr-day.muted {
  color: #c5cbd3;
}
.dtr-day.today {
  border: 2px solid #000;
  color: #000;
  font-weight: 800;
}
.dtr-day.selected {
  background: #000;
  color: #ffffff;
  border: 2px solid #000;
  font-weight: 800;
}
.dtr-cal-hint {
  margin-top: 10rpx;
  text-align: center;
  font-size: 21rpx;
  color: #6b7280;
}
.dtr-time-section {
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 18rpx 18rpx 20rpx;
  box-shadow: 4px 4px 0 #000;
}
.dtr-time-label {
  font-size: 23rpx;
  font-weight: 700;
  color: #000;
  margin-bottom: 12rpx;
}
.dtr-time-row {
  display: flex;
  align-items: center;
  gap: 12rpx;
}
.dtr-time-pill {
  flex: 1;
  background: #f5f6f8;
  border: 2px solid #000;
  border-radius: 0;
  padding: 14rpx 16rpx;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.dtr-time-cap {
  font-size: 21rpx;
  color: #4b5563;
}
.dtr-time-val {
  margin-top: 4rpx;
  font-family: var(--font-display);
  font-size: 32rpx;
  font-weight: 800;
  color: #000;
}
.dtr-time-sep {
  color: #000;
  font-weight: 700;
  font-size: 24rpx;
}
.dtr-time-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 14rpx;
}
.dtr-time-preset {
  padding: 8rpx 16rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #374151;
  font-size: 21rpx;
  font-weight: 600;
}
.dtr-time-preset.active {
  background: #000;
  color: #ffffff;
  font-weight: 700;
}
</style>
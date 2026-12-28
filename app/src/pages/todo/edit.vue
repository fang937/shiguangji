<template>
  <view class="page">
    <view class="card">
      <view class="field">
        <text class="label">待办标题 *</text>
        <input
          v-model="form.title"
          class="input"
          placeholder="例如：图书馆小组讨论、提交实验报告"
          maxlength="60"
        />
      </view>

      <view class="field">
        <text class="label">补充说明</text>
        <textarea
          v-model="form.description"
          class="textarea"
          placeholder="补充细节或要点（可选）"
          maxlength="300"
        />
      </view>

      <view class="field">
        <text class="label">地点</text>
        <input
          v-model="form.location"
          class="input"
          placeholder="例如：图书馆三楼（可选）"
        />
      </view>

      <view class="field">
        <text class="label">标签分类</text>
        <view class="chip-row">
          <view
            v-for="tag in TAGS"
            :key="tag"
            class="chip"
            :class="{ active: form.tag === tag }"
            @click="form.tag = tag"
            >{{ tag }}</view
          >
        </view>
      </view>

      <view class="field">
        <text class="label">优先级</text>
        <view class="chip-row">
          <view
            v-for="p in priorities"
            :key="p.value"
            class="chip"
            :class="{ active: form.priority === p.value }"
            @click="form.priority = p.value"
            >{{ p.label }}</view
          >
        </view>
      </view>

      <view class="field switch-row">
        <view class="flex-1 switch-info">
          <view class="label-inline">指定开始 / 截止时间（可选）</view>
          <view class="muted">不开启时可快速建待办，由 AI 智能排程自动安排时段</view>
        </view>
        <CubicSwitch :checked="useTime" @change="onToggleTime" />
      </view>

      <template v-if="useTime">
        <view class="field">
          <text class="label">开始时间</text>
          <view class="row gap">
            <picker
              mode="date"
              :value="startDate"
              class="flex-1"
              @change="(e) => (startDate = e.detail.value)"
            >
              <view class="picker">{{ startDate || '选择日期' }}</view>
            </picker>
            <view class="picker flex-1" @click="openTimePicker('start')">
              {{ startClock || '选择时间' }}
            </view>
          </view>
        </view>

        <view class="field">
          <text class="label">截止时间（可选）</text>
          <view class="row gap">
            <picker
              mode="date"
              :value="deadlineDate"
              class="flex-1"
              @change="(e) => (deadlineDate = e.detail.value)"
            >
              <view class="picker">{{ deadlineDate || '选择日期' }}</view>
            </picker>
            <view class="picker flex-1" @click="openTimePicker('deadline')">
              {{ deadlineClock || '选择时间' }}
            </view>
          </view>
        </view>
      </template>

      <view class="field">
        <text class="label">是否重复</text>
        <view class="chip-row">
          <view
            v-for="mode in repeatModes"
            :key="mode.value"
            class="chip"
            :class="{ active: repeatMode === mode.value }"
            @click="repeatMode = mode.value"
            >{{ mode.label }}</view
          >
        </view>
        <view v-if="repeatMode === 'weekly'" class="chip-row mt-s">
          <view
            v-for="day in RRULE_WEEKDAYS"
            :key="day.value"
            class="chip"
            :class="{ active: byDay.includes(day.value) }"
            @click="toggleDay(day.value)"
            >{{ day.label }}</view
          >
        </view>
        <view
          v-if="repeatMode === 'monthly'"
          class="calendar-trigger"
          @click="showCalendar = true"
        >
          <text class="calendar-trigger-text">{{
            byMonthDay.length
              ? `每月 ${byMonthDay.join('、')} 号`
              : '点击打开日历选择日期'
          }}</text>
          <text class="chevron">›</text>
        </view>
        <view
          v-if="repeatMode === 'weekly' && byDay.length === 0"
          class="muted mt-s"
          >请至少选择一天</view
        >
        <view
          v-if="repeatMode === 'monthly' && byMonthDay.length === 0"
          class="muted mt-s"
          >请至少选择一天</view
        >
      </view>

      <view class="btn-17" @click="save">
        <view class="text-container">
          <text class="text">{{ id ? '保存修改' : '创建待办' }}</text>
        </view>
      </view>
    </view>

    <view v-if="showCalendar" class="cal-mask" @click="showCalendar = false">
      <view class="cal-panel" @click.stop>
        <view class="cal-head">
          <text class="cal-nav" @click="shiftMonth(-1)">‹</text>
          <text class="cal-title">{{ calYear }}年{{ calMonth + 1 }}月</text>
          <text class="cal-nav" @click="shiftMonth(1)">›</text>
        </view>
        <view class="cal-week">
          <text v-for="w in weekLabels" :key="w" class="cal-week-item">{{
            w
          }}</text>
        </view>
        <view class="cal-grid">
          <view
            v-for="(cell, index) in calendarCells"
            :key="index"
            class="cal-cell"
            :class="{
              empty: !cell,
              active: cell && byMonthDay.includes(cell)
            }"
            @click="toggleMonthDay(cell)"
          >
            <text v-if="cell">{{ cell }}</text>
          </view>
        </view>
        <view class="cal-tip muted">
          已选：{{ byMonthDay.length ? byMonthDay.join('、') + ' 号' : '未选择' }}
        </view>
        <view class="row gap cal-actions">
          <view class="btn-17 flex-1" @click="showCalendar = false">
            <view class="text-container"><text class="text">取消</text></view>
          </view>
          <view class="btn-17 flex-1" @click="showCalendar = false">
            <view class="text-container"><text class="text">确定</text></view>
          </view>
        </view>
      </view>
    </view>

    <TimePickerModal
      v-model:visible="timePickerVisible"
      :value="timePickerField === 'start' ? startClock || '09:00' : deadlineClock || '18:00'"
      :title="timePickerField === 'start' ? '选择开始时间' : '选择截止时间'"
      :presets="['09:00', '14:00', '18:00', '21:00']"
      @confirm="onTimeConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import TimePickerModal from '@/components/TimePickerModal.vue';
import CubicSwitch from '@/components/CubicSwitch.vue';
import { todoApi } from '@/api/todo';
import { enqueue } from '@/services/localdb';
import { RRULE_WEEKDAYS, TAGS } from '@/utils/constants';
import { today } from '@/utils/format';

const id = ref(null);
const form = ref({
  title: '',
  description: '',
  location: '',
  tag: '学习',
  priority: 2,
  rrule: ''
});

/** 新建待办默认不强制选时间，开启开关后可指定开始/截止时间 */
const useTime = ref(false);
const startDate = ref(today());
const startClock = ref('09:00');
const deadlineDate = ref('');
const deadlineClock = ref('');

const timePickerVisible = ref(false);
const timePickerField = ref('start');

const priorities = [
  { label: '低', value: 1 },
  { label: '中', value: 2 },
  { label: '高', value: 3 }
];

const repeatModes = [
  { label: '不重复', value: 'none' },
  { label: '每天', value: 'daily' },
  { label: '按星期', value: 'weekly' },
  { label: '按日历', value: 'monthly' }
];
const repeatMode = ref('none');
const byDay = ref([]);
const byMonthDay = ref([]);

const showCalendar = ref(false);
const weekLabels = ['日', '一', '二', '三', '四', '五', '六'];
const now = new Date();
const calYear = ref(now.getFullYear());
const calMonth = ref(now.getMonth());

const calendarCells = computed(() => {
  const firstWeekday = new Date(calYear.value, calMonth.value, 1).getDay();
  const daysInMonth = new Date(calYear.value, calMonth.value + 1, 0).getDate();
  const cells = [];
  for (let i = 0; i < firstWeekday; i++) cells.push(0);
  for (let day = 1; day <= daysInMonth; day++) cells.push(day);
  while (cells.length % 7 !== 0) cells.push(0);
  return cells;
});

function onToggleTime(value) {
  useTime.value = !!value;
  if (useTime.value && !startDate.value) {
    startDate.value = today();
    startClock.value = '09:00';
  }
}

function openTimePicker(field) {
  timePickerField.value = field;
  timePickerVisible.value = true;
}

function onTimeConfirm(val) {
  if (timePickerField.value === 'start') {
    if (!startDate.value) startDate.value = today();
    startClock.value = val;
  } else {
    if (!deadlineDate.value) deadlineDate.value = startDate.value || today();
    deadlineClock.value = val;
  }
}

function shiftMonth(delta) {
  const target = new Date(calYear.value, calMonth.value + delta, 1);
  calYear.value = target.getFullYear();
  calMonth.value = target.getMonth();
}

function toggleDay(value) {
  const index = byDay.value.indexOf(value);
  if (index >= 0) {
    byDay.value.splice(index, 1);
  } else {
    byDay.value.push(value);
  }
}

function toggleMonthDay(day) {
  if (!day) return;
  const index = byMonthDay.value.indexOf(day);
  if (index >= 0) {
    byMonthDay.value.splice(index, 1);
  } else {
    byMonthDay.value.push(day);
    byMonthDay.value.sort((a, b) => a - b);
  }
}

function buildRrule() {
  if (repeatMode.value === 'daily') {
    return 'FREQ=DAILY;INTERVAL=1';
  }
  if (repeatMode.value === 'weekly') {
    return byDay.value.length
      ? `FREQ=WEEKLY;INTERVAL=1;BYDAY=${byDay.value.join(',')}`
      : '';
  }
  if (repeatMode.value === 'monthly') {
    return byMonthDay.value.length
      ? `FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=${byMonthDay.value.join(',')}`
      : '';
  }
  return '';
}

function parseRrule(rrule) {
  const rule = String(rrule || '').toUpperCase();
  byDay.value = [];
  byMonthDay.value = [];
  repeatMode.value = 'none';
  if (!rule) return;
  const freq = (rule.match(/FREQ=([A-Z]+)/) || [])[1];
  const byDayMatch = (rule.match(/BYDAY=([A-Z,]+)/) || [])[1];
  const byMonthDayMatch = (rule.match(/BYMONTHDAY=([0-9,]+)/) || [])[1];
  if (freq === 'DAILY') {
    repeatMode.value = 'daily';
  } else if (freq === 'WEEKLY') {
    repeatMode.value = 'weekly';
    byDay.value = byDayMatch ? byDayMatch.split(',') : [];
  } else if (freq === 'MONTHLY') {
    repeatMode.value = 'monthly';
    byMonthDay.value = byMonthDayMatch
      ? byMonthDayMatch.split(',').map((item) => Number(item))
      : [];
  }
}

function buildDateTime(date, clock) {
  if (!date) return null;
  return `${date}T${clock && clock.length === 5 ? `${clock}:00` : '00:00:00'}`;
}

async function loadDetail(todoId) {
  const data = await todoApi.get(todoId);
  form.value = {
    title: data.title,
    description: data.description,
    location: data.location,
    tag: data.tag || '学习',
    priority: data.priority || 2,
    rrule: data.rrule || ''
  };
  parseRrule(data.rrule);
  if (data.startTime || data.deadline) {
    useTime.value = true;
  }
  if (data.startTime) {
    startDate.value = String(data.startTime).slice(0, 10);
    startClock.value = String(data.startTime).slice(11, 16);
  }
  if (data.deadline) {
    deadlineDate.value = String(data.deadline).slice(0, 10);
    deadlineClock.value = String(data.deadline).slice(11, 16);
  }
}

async function save() {
  if (!form.value.title.trim()) {
    uni.showToast({ title: '请填写标题', icon: 'none' });
    return;
  }
  const startTime = useTime.value
    ? buildDateTime(startDate.value, startClock.value)
    : null;
  const deadline = useTime.value
    ? buildDateTime(deadlineDate.value, deadlineClock.value)
    : null;
  if (startTime && deadline && deadline < startTime) {
    uni.showToast({ title: '截止时间不能早于开始时间', icon: 'none' });
    return;
  }
  const rrule = buildRrule();
  if (
    (repeatMode.value === 'weekly' || repeatMode.value === 'monthly') &&
    !rrule
  ) {
    uni.showToast({ title: '请选择重复的星期或日期', icon: 'none' });
    return;
  }
  const payload = {
    ...form.value,
    rrule,
    startTime,
    deadline,
    ...(id.value && !useTime.value ? { clearTime: true } : {})
  };
  try {
    if (id.value) {
      await todoApi.update(id.value, payload);
      uni.showToast({ title: '已保存', icon: 'success' });
    } else {
      await todoApi.create({ ...payload, source: 2 });
      uni.showToast({ title: '已创建', icon: 'success' });
    }
  } catch (e) {
    if (id.value) {
      await enqueue('todo.update', { id: id.value, body: payload });
    } else {
      await enqueue('todo.create', { ...payload, source: 2 });
    }
    uni.showToast({
      title: '网络不可用，已保存本机，联网后同步',
      icon: 'none',
      duration: 2500
    });
  }
  setTimeout(() => uni.navigateBack(), 600);
}

onLoad((options) => {
  if (options && options.id) {
    id.value = Number(options.id);
    loadDetail(id.value);
  }
});
</script>

<style scoped>
.switch-info {
  padding-right: 18rpx;
}
.label-inline {
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 800;
  color: #000;
  margin-bottom: 4rpx;
}
.textarea {
  height: 150rpx;
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
}
.chip {
  padding: 13rpx 28rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #111827;
  font-size: 25rpx;
  font-weight: 500;
}
.chip.active {
  background: #000;
  border: 2px solid #000;
  color: #ffffff;
  font-weight: 700;
}
.calendar-trigger {
  margin-top: 16rpx;
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 86rpx;
  padding: 0 24rpx;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000;
}
.calendar-trigger-text {
  font-size: 28rpx;
  color: #000;
}
.cal-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 999;
}
.cal-panel {
  width: 640rpx;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 30rpx;
  box-sizing: border-box;
  box-shadow: 8px 8px 0 #000;
}
.cal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18rpx;
}
.cal-title {
  font-family: var(--font-display);
  font-size: 32rpx;
  font-weight: 800;
  color: #000;
}
.cal-nav {
  width: 80rpx;
  text-align: center;
  font-size: 40rpx;
  color: #000;
}
.cal-week {
  display: flex;
  flex-wrap: wrap;
}
.cal-week-item {
  width: 14.28%;
  text-align: center;
  font-size: 24rpx;
  color: #4b5563;
  padding: 8rpx 0;
}
.cal-grid {
  display: flex;
  flex-wrap: wrap;
}
.cal-cell {
  width: 14.28%;
  height: 74rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26rpx;
  color: #191f28;
  border-radius: 0;
  box-sizing: border-box;
}
.cal-cell.empty {
  color: transparent;
}
.cal-cell.active {
  background: #000;
  color: #ffffff;
  font-weight: 700;
}
.cal-tip {
  margin-top: 14rpx;
  font-size: 24rpx;
  text-align: center;
}
.cal-actions {
  margin-top: 22rpx;
}
</style>

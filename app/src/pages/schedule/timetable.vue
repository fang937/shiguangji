<template>
  <view class="tt-page">
    <!-- 顶部石墨黑金控制栏 -->
    <view class="tt-header">
      <view class="row-between">
        <picker mode="selector" :range="weekLabels" :value="selectedWeek - 1" @change="onPickWeek">
          <view class="week-title-wrap">
            <text class="week-title">第 {{ selectedWeek }} 周</text>
            <text class="week-caret">▾</text>
            <text v-if="selectedWeek === currentWeek" class="now-tag">本周</text>
          </view>
        </picker>
        <view class="row gap-xs">
          <view v-if="selectedWeek !== currentWeek" class="head-chip" @click="goCurrentWeek">
            回本周
          </view>
          <picker mode="date" :value="semesterStartDate" @change="onPickSemester">
            <view class="head-chip">开学 {{ semesterStartDate.slice(5) }}</view>
          </picker>
        </view>
      </view>

      <view class="action-bar">
        <view class="btn-17 xs flex-1" @click="goOcrImport">
          <view class="text-container"><text class="text">PDF/拍照识课</text></view>
        </view>
        <view class="btn-17 xs flex-1" @click="runAutoArrange">
          <view class="text-container">
            <text class="text">{{ arranging ? '编排中...' : 'AI 空档编排' }}</text>
          </view>
        </view>
        <view class="btn-17 xs flex-1" @click="openAddModal(1, 1)">
          <view class="text-container"><text class="text">+ 加课程</text></view>
        </view>
      </view>

      <view class="toggle-bar">
        <view class="toggle-item" @click="showOtherWeeks = !showOtherWeeks">
          <CheckBox :checked="showOtherWeeks" size="17px" />
          <text class="t-text">显示非本周</text>
        </view>
        <view class="toggle-item" @click="showSchedules = !showSchedules">
          <CheckBox :checked="showSchedules" size="17px" />
          <text class="t-text">显示待办/行程</text>
        </view>
        <view class="sync-link" @click="syncToSchedule">同步到日程</view>
      </view>
    </view>

    <!-- 冲突提示 -->
    <view v-if="conflicts.length > 0" class="conflict-bar">
      <text class="conflict-icon">!</text>
      <text class="conflict-txt">检测到 {{ conflicts.length }} 处课程时间冲突：{{ conflicts[0] }}</text>
    </view>

    <!-- 超级课程表 7×12 周视图网格 -->
    <view class="grid-wrap">
      <!-- 表头：月份 + 周一~周日 -->
      <view class="day-header">
        <view class="axis-head">
          <text class="month-num">{{ monthLabel }}</text>
          <text class="month-unit">月</text>
        </view>
        <view
          v-for="d in weekDates"
          :key="d.dayOfWeek"
          class="day-col-head"
          :class="{ today: d.isToday }"
        >
          <text class="d-name">{{ d.label.replace('周', '') }}</text>
          <text class="d-date">{{ d.shortDate }}</text>
        </view>
      </view>

      <!-- 主体：左侧节次时间 + 右侧 7 天课程列 -->
      <scroll-view scroll-y class="grid-scroll">
        <view class="grid-body">
          <!-- 左侧节次轴 -->
          <view class="period-axis">
            <view
              v-for="p in periodTimes"
              :key="p.period"
              class="period-cell"
              :style="{ height: slotPx + 'px' }"
            >
              <text class="p-num">{{ p.period }}</text>
              <text class="p-time">{{ p.start }}</text>
            </view>
          </view>

          <!-- 7 天网格列 -->
          <view class="days-area">
            <!-- 背景可点击空格子 -->
            <view v-for="day in 7" :key="'col_' + day" class="day-col">
              <view
                v-for="p in 12"
                :key="'cell_' + day + '_' + p"
                class="empty-slot"
                :style="{ height: slotPx + 'px' }"
                @click="openAddModal(day, p)"
              ></view>

              <!-- AI 编排/普通日程叠加块 -->
              <template v-if="showSchedules">
                <view
                  v-for="sch in schedulesForDay(day)"
                  :key="'s_' + sch.id"
                  class="sched-block"
                  :style="scheduleBlockStyle(sch)"
                >
                  <text class="sb-title">{{ sch.title }}</text>
                  <text class="sb-time">{{ clockShort(sch.startTime) }}</text>
                </view>
              </template>

              <!-- 课程卡片 -->
              <view
                v-for="c in coursesForDay(day)"
                :key="'c_' + c.id"
                class="course-block"
                :class="{ inactive: !c.inSelectedWeek, conflicted: c.conflict }"
                :style="courseBlockStyle(c)"
                @click.stop="openEditModal(c)"
              >
                <text class="cb-name">{{ c.courseName }}</text>
                <text v-if="c.location" class="cb-loc">@{{ c.location }}</text>
                <view class="cb-tags">
                  <text v-if="c.weekParity === 1" class="cb-badge">单</text>
                  <text v-if="c.weekParity === 2" class="cb-badge">双</text>
                  <text v-if="!c.inSelectedWeek" class="cb-badge muted">非本周</text>
                </view>
              </view>
            </view>
          </view>
        </view>
      </scroll-view>
    </view>

    <!-- 空状态引导 -->
    <view v-if="!loading && courses.length === 0" class="empty-float">
      <view class="empty-title">还没有导入课程表</view>
      <view class="empty-sub">上传教务 PDF 或拍照截图，PP-OCR 自动生成周课表</view>
      <view class="btn-17 mt-s" @click="goOcrImport">
        <view class="text-container">
          <text class="text">立即 PDF / 拍照识课</text>
        </view>
      </view>
    </view>

    <!-- 添加 / 编辑课程弹窗 -->
    <view v-if="showCourseModal" class="modal-mask" @click="showCourseModal = false">
      <view class="modal-card" @click.stop>
        <view class="modal-title">{{ editingId ? '编辑课程' : '添加课程' }}</view>
        <input v-model="form.courseName" class="m-input" placeholder="课程名称（必填）" />
        <view class="m-row">
          <input v-model="form.location" class="m-input flex-1" placeholder="教室地点" />
          <input v-model="form.teacher" class="m-input flex-1" placeholder="授课教师" />
        </view>

        <view class="m-row">
          <picker mode="selector" :range="dayOptions" :value="form.dayOfWeek - 1" class="flex-1" @change="onFormDay">
            <view class="m-picker">星期：{{ dayOptions[form.dayOfWeek - 1] }}</view>
          </picker>
          <picker mode="selector" :range="parityOptions" :value="form.weekParity" class="flex-1" @change="onFormParity">
            <view class="m-picker">频率：{{ parityOptions[form.weekParity] }}</view>
          </picker>
        </view>

        <view class="m-row">
          <picker mode="selector" :range="periodLabels" :value="form.startPeriod - 1" class="flex-1" @change="(e) => onPeriodChange('start', e)">
            <view class="m-picker">开始：第 {{ form.startPeriod }} 节</view>
          </picker>
          <picker mode="selector" :range="periodLabels" :value="form.endPeriod - 1" class="flex-1" @change="(e) => onPeriodChange('end', e)">
            <view class="m-picker">结束：第 {{ form.endPeriod }} 节</view>
          </picker>
        </view>

        <view class="m-row">
          <view class="m-num-wrap flex-1">
            <text class="m-num-label">起始周</text>
            <input v-model.number="form.startWeek" type="number" class="m-num" />
          </view>
          <view class="m-num-wrap flex-1">
            <text class="m-num-label">结束周</text>
            <input v-model.number="form.endWeek" type="number" class="m-num" />
          </view>
        </view>

        <view class="m-actions">
          <view
            v-if="editingId"
            class="btn-17 sm flex-1"
            @click="deleteCurrentCourse"
          >
            <view class="text-container"><text class="text">删除</text></view>
          </view>
          <view class="btn-17 sm flex-1" @click="showCourseModal = false">
            <view class="text-container"><text class="text">取消</text></view>
          </view>
          <view class="btn-17 sm flex-1" @click="saveCourse">
            <view class="text-container"><text class="text">保存</text></view>
          </view>
        </view>
      </view>
    </view>

    <!-- AI 空档自动编排预览弹窗 -->
    <view v-if="showArrangeModal" class="modal-mask" @click="showArrangeModal = false">
      <view class="modal-card arrange-card" @click.stop>
        <view class="modal-title">AI 空档自动编排预览</view>
        <view class="muted">
          已避开所有锁定课程，为你规划未来 7 天 {{ arrangeItems.length }} 个学习/待办时段
          <text v-if="unplacedCount > 0">（另有 {{ unplacedCount }} 项因时段已满暂未安排）</text>
        </view>

        <scroll-view v-if="arrangeItems.length > 0" scroll-y class="arrange-list">
          <view
            v-for="(it, idx) in arrangeItems"
            :key="idx"
            class="arrange-row"
            @click="it._checked = !it._checked"
          >
            <CheckBox :checked="it._checked" size="21px" class="arrange-check" />
            <view class="flex-1">
              <view class="a-title">{{ it.title }}</view>
              <view class="a-meta">
                {{ formatRange(it.startTime, it.endTime) }}
              </view>
              <view v-if="it.reason" class="a-reason">{{ it.reason }}</view>
            </view>
          </view>
        </scroll-view>
        <view v-else class="a-empty">
          本周没有待安排的未完成待办，你可以先在「待办」中新建任务再一键编排。
        </view>

        <view class="m-actions">
          <view class="btn-17 sm flex-1" @click="showArrangeModal = false">
            <view class="text-container"><text class="text">关闭</text></view>
          </view>
          <view
            v-if="arrangeItems.length > 0"
            class="btn-17 sm flex-1"
            @click="commitArrange"
          >
            <view class="text-container">
              <text class="text">确认写入本周日程</text>
            </view>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import CheckBox from '@/components/CheckBox.vue';
import { computed, reactive, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { timetableApi } from '@/api/timetable';
import { scheduleApi } from '@/api/schedule';
import { requireLogin } from '@/utils/auth';
import { today } from '@/utils/format';

const slotPx = 56;
const weekLabels = Array.from({ length: 20 }, (_, i) => `第 ${i + 1} 周`);
const dayOptions = ['周一', '周二', '周三', '周四', '周五', '周六', '周日'];
const parityOptions = ['每周', '仅单周', '仅双周'];
const periodLabels = Array.from({ length: 12 }, (_, i) => `第 ${i + 1} 节`);

const loading = ref(false);
const arranging = ref(false);
const currentWeek = ref(1);
const selectedWeek = ref(1);
const semesterStartDate = ref(today());
const weekDates = ref([]);
const periodTimes = ref([]);
const courses = ref([]);
const weekSchedules = ref([]);
const conflicts = ref([]);
const showOtherWeeks = ref(true);
const showSchedules = ref(true);

const showCourseModal = ref(false);
const editingId = ref(null);
const form = reactive({
  courseName: '',
  teacher: '',
  location: '',
  dayOfWeek: 1,
  startPeriod: 1,
  endPeriod: 2,
  startWeek: 1,
  endWeek: 16,
  weekParity: 0,
  color: ''
});

const showArrangeModal = ref(false);
const arrangeItems = ref([]);
const unplacedCount = ref(0);

const monthLabel = computed(() => {
  const first = weekDates.value[0];
  if (!first || !first.date) return '';
  return Number(first.date.slice(5, 7));
});

async function load(week = null) {
  if (!requireLogin()) return;
  loading.value = true;
  try {
    const res = await timetableApi.get(week);
    if (!res) return;
    currentWeek.value = res.currentWeek || 1;
    selectedWeek.value = res.selectedWeek || currentWeek.value;
    semesterStartDate.value = res.semesterStartDate || today();
    weekDates.value = res.weekDates || [];
    periodTimes.value = res.periodTimes || [];
    courses.value = res.courses || [];
    weekSchedules.value = res.weekSchedules || [];
    conflicts.value = res.conflicts || [];
  } finally {
    loading.value = false;
  }
}

function coursesForDay(day) {
  return courses.value.filter(
    (c) => c.dayOfWeek === day && (showOtherWeeks.value || c.inSelectedWeek)
  );
}

function schedulesForDay(day) {
  const dObj = weekDates.value.find((d) => d.dayOfWeek === day);
  if (!dObj) return [];
  const courseNames = new Set(courses.value.map((c) => c.courseName));
  return weekSchedules.value.filter((s) => {
    const sDate = String(s.startTime || '').slice(0, 10);
    if (sDate !== dObj.date) return false;
    // 排除已作为课程表同步的同名硬约束行程，避免重叠覆盖
    if (s.hardConstraint === 1 && courseNames.has(s.title)) return false;
    return s.status !== 3;
  });
}

function courseBlockStyle(c) {
  const top = (Math.max(1, c.startPeriod) - 1) * slotPx + 2;
  const span = Math.max(1, c.endPeriod - c.startPeriod + 1);
  const height = span * slotPx - 4;
  return {
    top: `${top}px`,
    height: `${height}px`,
    backgroundColor: c.inSelectedWeek ? c.color || '#2D3748' : '#e4e4e7'
  };
}

function clockToPeriodFloat(dtStr) {
  const time = String(dtStr || '').slice(11, 16);
  const [hh, mm] = time.split(':').map((n) => Number(n) || 0);
  const mins = hh * 60 + mm;
  if (mins <= 8 * 60) return 0;
  // 粗略映射到 12 节时间轴（08:00 -> 0, 22:00 -> 12）
  return Math.max(0, Math.min(11.9, ((mins - 480) / (840)) * 12));
}

function scheduleBlockStyle(s) {
  const startF = clockToPeriodFloat(s.startTime);
  const endF = Math.max(startF + 0.65, clockToPeriodFloat(s.endTime));
  return {
    top: `${startF * slotPx + 2}px`,
    height: `${Math.max(32, (endF - startF) * slotPx - 4)}px`
  };
}

function clockShort(dtStr) {
  return String(dtStr || '').slice(11, 16);
}

function formatRange(s, e) {
  return `${String(s || '').slice(5, 16).replace('T', ' ')} - ${String(e || '').slice(11, 16)}`;
}

function onPickWeek(e) {
  const w = Number(e.detail.value) + 1;
  selectedWeek.value = w;
  load(w);
}

function goCurrentWeek() {
  load(currentWeek.value);
}

async function onPickSemester(e) {
  const dateStr = e.detail.value;
  if (!dateStr) return;
  await timetableApi.updateSemester(dateStr);
  uni.showToast({ title: '已更新开学日期', icon: 'success' });
  load();
}

function openAddModal(day, period) {
  editingId.value = null;
  form.courseName = '';
  form.teacher = '';
  form.location = '';
  form.dayOfWeek = day;
  form.startPeriod = period;
  form.endPeriod = Math.min(12, period + 1);
  form.startWeek = 1;
  form.endWeek = 16;
  form.weekParity = 0;
  form.color = '';
  showCourseModal.value = true;
}

function openEditModal(c) {
  editingId.value = c.id;
  form.courseName = c.courseName;
  form.teacher = c.teacher || '';
  form.location = c.location || '';
  form.dayOfWeek = c.dayOfWeek;
  form.startPeriod = c.startPeriod;
  form.endPeriod = c.endPeriod;
  form.startWeek = c.startWeek || 1;
  form.endWeek = c.endWeek || 16;
  form.weekParity = c.weekParity || 0;
  form.color = c.color || '';
  showCourseModal.value = true;
}

function onFormDay(e) {
  form.dayOfWeek = Number(e.detail.value) + 1;
}
function onFormParity(e) {
  form.weekParity = Number(e.detail.value);
}
function onPeriodChange(which, e) {
  const p = Number(e.detail.value) + 1;
  if (which === 'start') {
    form.startPeriod = p;
    if (form.endPeriod < p) form.endPeriod = p;
  } else {
    form.endPeriod = Math.max(form.startPeriod, p);
  }
}

async function saveCourse() {
  if (!form.courseName.trim()) {
    uni.showToast({ title: '请输入课程名称', icon: 'none' });
    return;
  }
  const payload = {
    courseName: form.courseName.trim(),
    teacher: form.teacher.trim(),
    location: form.location.trim(),
    dayOfWeek: form.dayOfWeek,
    startPeriod: form.startPeriod,
    endPeriod: Math.max(form.startPeriod, form.endPeriod),
    startWeek: Number(form.startWeek) || 1,
    endWeek: Math.max(Number(form.startWeek) || 1, Number(form.endWeek) || 16),
    weekParity: form.weekParity,
    color: form.color || undefined
  };
  if (editingId.value) {
    await timetableApi.updateCourse(editingId.value, payload);
  } else {
    await timetableApi.createCourse(payload);
  }
  showCourseModal.value = false;
  uni.showToast({ title: '课程已保存', icon: 'success' });
  load(selectedWeek.value);
}

async function deleteCurrentCourse() {
  if (!editingId.value) return;
  await timetableApi.deleteCourse(editingId.value);
  showCourseModal.value = false;
  uni.showToast({ title: '已删除课程', icon: 'success' });
  load(selectedWeek.value);
}

async function syncToSchedule() {
  const res = await timetableApi.syncSchedules(4);
  const imp = (res && res.imported) || 0;
  const dup = (res && res.duplicated) || 0;
  uni.showToast({
    title: imp > 0 ? `已同步 ${imp} 节未来课程至日程` : `未来 4 周课程已同步（跳过 ${dup} 节）`,
    icon: 'none',
    duration: 2400
  });
  load(selectedWeek.value);
}

async function runAutoArrange() {
  arranging.value = true;
  try {
    const start = (weekDates.value[0] && weekDates.value[0].date) || today();
    const res = await timetableApi.autoArrange({
      startDate: start < today() ? today() : start,
      days: 7,
      autoCommit: false
    });
    arrangeItems.value = ((res && res.items) || []).map((it) => ({
      ...it,
      _checked: true
    }));
    unplacedCount.value = (res && res.unplacedCount) || 0;
    showArrangeModal.value = true;
  } finally {
    arranging.value = false;
  }
}

async function commitArrange() {
  const chosen = arrangeItems.value.filter((x) => x._checked);
  if (chosen.length === 0) {
    uni.showToast({ title: '请至少选择一项', icon: 'none' });
    return;
  }
  await scheduleApi.confirm(chosen);
  showArrangeModal.value = false;
  uni.showToast({ title: `已写入 ${chosen.length} 条自动编排日程`, icon: 'success' });
  load(selectedWeek.value);
}

function goOcrImport() {
  uni.navigateTo({ url: '/pages/schedule/campus?tab=ocr' });
}

onShow(() => {
  load(selectedWeek.value || null);
});
</script>

<style scoped>
.tt-page {
  min-height: 100vh;
  background: transparent;
  display: flex;
  flex-direction: column;
}
.tt-header {
  background: #ffffff;
  border-bottom: 3px solid #000;
  padding: 20rpx 24rpx 18rpx;
  color: #111827;
}
.week-title-wrap {
  display: flex;
  align-items: center;
  gap: 8rpx;
}
.week-title {
  font-family: var(--font-display);
  font-size: 34rpx;
  font-weight: 800;
  color: #000;
}
.week-caret {
  font-size: 24rpx;
  color: #000;
}
.now-tag {
  font-size: 20rpx;
  padding: 2rpx 12rpx;
  border-radius: 999rpx;
  background: #ffffff;
  color: #000;
  border: 1.5px solid #000;
  font-weight: 700;
}
.head-chip {
  font-size: 22rpx;
  padding: 6rpx 16rpx;
  border-radius: 0;
  background: #ffffff;
  color: #111827;
  border: 2px solid #000;
  font-family: var(--font-display);
}
.action-bar {
  display: flex;
  gap: 12rpx;
  margin-top: 16rpx;
}
.toggle-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 14rpx;
}
.toggle-item {
  display: flex;
  align-items: center;
  gap: 8rpx;
}
.t-dot {
  width: 28rpx;
  height: 28rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18rpx;
  color: #ffffff;
  box-sizing: border-box;
}
.t-dot.on {
  background: #000;
  border-color: #000;
  color: #ffffff;
}
.t-text {
  font-size: 22rpx;
  color: #4b5563;
}
.sync-link {
  font-size: 22rpx;
  font-family: var(--font-display);
  color: #111827;
  font-weight: 700;
}
.conflict-bar {
  display: flex;
  align-items: center;
  gap: 10rpx;
  background: #ffffff;
  color: #b91c1c;
  padding: 12rpx 20rpx;
  font-size: 22rpx;
  border-bottom: 2px solid #000;
}
.conflict-icon {
  width: 30rpx;
  height: 30rpx;
  border-radius: 0;
  background: #dc2626;
  border: 1.5px solid #000;
  color: #fff;
  text-align: center;
  line-height: 28rpx;
  font-weight: 700;
  flex-shrink: 0;
}
.grid-wrap {
  flex: 1;
  display: flex;
  flex-direction: column;
  background: #ffffff;
}
.day-header {
  display: flex;
  border-bottom: 2px solid #000;
  background: #ffffff;
}
.axis-head {
  width: 72rpx;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 10rpx 0;
}
.month-num {
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 800;
  color: #000;
}
.month-unit {
  font-size: 18rpx;
  color: #4b5563;
}
.day-col-head {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 10rpx 0;
  border-left: 1px solid #000;
}
.day-col-head.today {
  background: #000;
}
.day-col-head.today .d-name,
.day-col-head.today .d-date {
  color: #ffffff;
}
.d-name {
  font-size: 24rpx;
  font-weight: 700;
  color: #000;
}
.d-date {
  font-size: 18rpx;
  color: #4b5563;
  margin-top: 2rpx;
}
.grid-scroll {
  flex: 1;
  height: calc(100vh - 280rpx);
}
.grid-body {
  display: flex;
  position: relative;
  padding-bottom: 240rpx;
}
.period-axis {
  width: 72rpx;
  flex-shrink: 0;
  background: #ffffff;
  border-right: 1px solid #000;
}
.period-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  border-bottom: 1px solid #000;
  box-sizing: border-box;
}
.p-num {
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 800;
  color: #000;
}
.p-time {
  font-size: 16rpx;
  color: #4b5563;
}
.days-area {
  flex: 1;
  display: flex;
}
.day-col {
  flex: 1;
  position: relative;
  border-right: 1px solid #000;
}
.empty-slot {
  border-bottom: 1px solid #000;
  box-sizing: border-box;
}
.course-block {
  position: absolute;
  left: 3rpx;
  right: 3rpx;
  border-radius: 0;
  border: 2px solid #000;
  box-shadow: 2px 2px 0 #000;
  padding: 6rpx 5rpx;
  box-sizing: border-box;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  color: #ffffff;
  z-index: 3;
}
.course-block.inactive {
  color: #374151;
  box-shadow: none;
  border: 1.5px dashed #000;
}
.course-block.conflicted {
  border: 3px solid #b91c1c;
}
.cb-name {
  font-size: 20rpx;
  font-weight: 700;
  line-height: 1.25;
  word-break: break-all;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.cb-loc {
  font-size: 17rpx;
  opacity: 0.9;
  margin-top: 4rpx;
  word-break: break-all;
}
.cb-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4rpx;
  margin-top: auto;
}
.cb-badge {
  font-size: 16rpx;
  padding: 0 6rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1px solid #000;
  color: #000;
}
.cb-badge.muted {
  background: #ffffff;
  color: #374151;
}
.sched-block {
  position: absolute;
  left: 4rpx;
  right: 4rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  box-shadow: 2px 2px 0 #000;
  padding: 4rpx 5rpx;
  box-sizing: border-box;
  overflow: hidden;
  z-index: 2;
}
.sb-title {
  font-size: 18rpx;
  color: #000;
  font-weight: 700;
  display: block;
}
.sb-time {
  font-size: 15rpx;
  color: #111827;
}
.empty-float {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  width: calc(100% - 72rpx);
  max-width: 410px;
  bottom: 56rpx;
  background: #ffffff;
  border: 3px solid #000;
  color: #111827;
  padding: 28rpx;
  border-radius: 0;
  text-align: center;
  z-index: 10;
  box-shadow: 8px 8px 0 #000;
}
.empty-title {
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 800;
  color: #000;
}
.empty-sub {
  font-size: 23rpx;
  color: #4b5563;
  margin: 8rpx 0 18rpx;
}
.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32rpx;
  z-index: 50;
}
.modal-card {
  width: 100%;
  max-width: 660rpx;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 28rpx;
  box-shadow: 8px 8px 0 #000;
}
.modal-title {
  font-family: var(--font-display);
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
  margin-bottom: 18rpx;
}
.m-input {
  height: 76rpx;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 0 20rpx;
  font-size: 26rpx;
  margin-bottom: 14rpx;
  box-sizing: border-box;
}
.m-row {
  display: flex;
  gap: 12rpx;
  margin-bottom: 14rpx;
}
.m-picker {
  height: 72rpx;
  line-height: 64rpx;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 0 18rpx;
  font-size: 24rpx;
  color: #111827;
  box-sizing: border-box;
}
.m-num-wrap {
  display: flex;
  align-items: center;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  padding: 0 16rpx;
  height: 72rpx;
  box-sizing: border-box;
}
.m-num-label {
  font-family: var(--font-display);
  font-size: 22rpx;
  color: #4b5563;
  margin-right: 12rpx;
}
.m-num {
  flex: 1;
  font-size: 26rpx;
  color: #111827;
}
.m-actions {
  display: flex;
  gap: 12rpx;
  margin-top: 20rpx;
}
.arrange-list {
  max-height: 460rpx;
  margin-top: 14rpx;
}
.arrange-row {
  display: flex;
  align-items: flex-start;
  gap: 14rpx;
  padding: 16rpx 0;
  border-bottom: 1.5px solid #000;
}
.arrange-check {
  margin-top: 4rpx;
  flex-shrink: 0;
}
.a-check {
  width: 38rpx;
  height: 38rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22rpx;
  color: #ffffff;
  font-weight: 700;
  flex-shrink: 0;
  margin-top: 4rpx;
  box-sizing: border-box;
}
.a-check.on {
  background: #000;
  border-color: #000;
}
.a-title {
  font-size: 26rpx;
  font-weight: 700;
  color: #000;
}
.a-meta {
  font-size: 22rpx;
  color: #111827;
  margin-top: 4rpx;
}
.a-reason {
  font-size: 21rpx;
  color: #4b5563;
  margin-top: 4rpx;
}
.a-empty {
  padding: 36rpx 12rpx;
  text-align: center;
  font-size: 24rpx;
  color: #4b5563;
}
</style>

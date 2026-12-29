<template>
  <view class="page cal-page">
    <view class="hero-card">
      <view class="row-between">
        <view>
          <view class="hero-title">导入与同步日历行程</view>
          <view class="hero-sub">
            支持手机自带日历一键读取，及标准 .ics 日历文件批量导入（自动去重）
          </view>
        </view>
        <text class="hero-badge">
          {{ supported ? (granted ? '日历已授权' : '待授权') : 'ICS 通用' }}
        </text>
      </view>
    </view>

    <view class="segmented">
      <view
        class="segmented-item"
        :class="{ active: mode === 'system' }"
        @click="mode = 'system'"
      >
        手机系统日历
      </view>
      <view
        class="segmented-item"
        :class="{ active: mode === 'ics' }"
        @click="mode = 'ics'"
      >
        导入 .ics 日历
      </view>
    </view>

    <!-- 模式一：Android 手机系统日历双向同步 -->
    <view v-if="mode === 'system'">
      <view class="card mt">
        <view class="row-between">
          <view class="title">系统日历权限</view>
          <text class="tag" :class="supported && granted ? 'ok' : 'warn'">
            {{ supported ? (granted ? '已授权' : '未授权') : '仅 Android App' }}
          </text>
        </view>
        <view v-if="!supported" class="tip-box mt-s">
          当前为 H5/浏览器环境，无法直读手机原生系统日历；请切换到右侧「导入 .ics 日历」或安装 Android APK 使用一键读取。
        </view>
        <view v-else-if="!granted" class="tip-box mt-s">
          授予日历读写权限后，即可一键导入手机日历中的单次与重复日程（会议、课表、纪念日）。
        </view>
        <view v-if="supported && !granted" class="row gap mt">
          <view class="btn-17 flex-1" @click="requestPermissionAndLoad">
            <view class="text-container">
              <text class="text">一键授权并读取日历</text>
            </view>
          </view>
          <view class="btn-17" @click="openSettings">
            <view class="text-container"><text class="text">系统设置</text></view>
          </view>
        </view>
      </view>

      <view class="card">
        <view class="row-between">
          <view class="title">同步日期范围</view>
          <view class="quick-ranges">
            <text
              v-for="r in rangePresets"
              :key="r.days"
              class="range-chip"
              :class="{ active: activeRangeDays === r.days }"
              @click="applyRangePreset(r.days)"
            >
              {{ r.label }}
            </text>
          </view>
        </view>
        <view class="row gap mt">
          <picker
            mode="date"
            :value="startDate"
            class="flex-1"
            @change="onStartDateChange"
          >
            <view class="picker">{{ startDate }}</view>
          </picker>
          <text class="sub">至</text>
          <picker
            mode="date"
            :value="endDate"
            class="flex-1"
            @change="onEndDateChange"
          >
            <view class="picker">{{ endDate }}</view>
          </picker>
        </view>
      </view>

      <view class="card">
        <view class="row-between">
          <view>
            <view class="title">从手机日历导入行程</view>
            <view class="muted mt-s">
              支持单次与周期重复事件展开，导入时自动跳过已存在行程
            </view>
          </view>
          <view class="btn-17 xs btn-refresh" @click="loadSystemEvents">
            <view class="text-container">
              <text class="text">{{ loadingSystem ? '读取中' : '刷新' }}</text>
              <text v-if="!loadingSystem" class="text">读取</text>
            </view>
          </view>
        </view>

        <view v-if="systemEvents.length > 0" class="select-bar">
          <text class="muted">
            共读取 {{ systemEvents.length }} 条，已选 {{ selectedSystemCount }} 条
          </text>
          <text class="btn-text" @click="toggleSelectAll('system')">
            {{ allSystemSelected ? '取消全选' : '全选' }}
          </text>
        </view>

        <view v-if="systemEvents.length === 0" class="empty">
          {{
            supported
              ? granted
                ? '该日期范围内暂无手机日历事件，可切换「近30天」后点刷新'
                : '请先点击上方「一键授权并读取日历」'
              : '请切换上方「导入 .ics 日历」或使用 Android App'
          }}
        </view>

        <view
          v-for="ev in systemEvents"
          :key="ev.uid"
          class="event-row"
          @click="toggleEvent('system', ev.uid)"
        >
          <CheckBox
            :checked="isSelected('system', ev.uid)"
            size="22px"
            class="event-check"
          />
          <view class="event-main">
            <view class="row gap-xs">
              <text class="event-title">{{ ev.title }}</text>
              <text v-if="ev.allDay" class="tag info">全天</text>
            </view>
            <view class="sub mt-xs">
              {{ formatEventRange(ev) }}
              <text v-if="ev.location"> · {{ ev.location }}</text>
            </view>
            <view v-if="ev.calendarName" class="cal-source">
              来源：{{ ev.calendarName }}
            </view>
          </view>
          <view class="btn-17 xs" @click.stop="importSingleEvent(ev, 'system')">
            <view class="text-container"><text class="text">导入</text></view>
          </view>
        </view>

        <view
          v-if="systemEvents.length > 0"
          class="btn-17 mt"
          @click="importSelected('system')"
        >
          <view class="text-container">
            <text class="text">{{
              importing
                ? '导入中...'
                : `一键导入已选行程（${selectedSystemCount} 条）`
            }}</text>
          </view>
        </view>
      </view>

      <view class="card">
        <view class="title">导出拾光集行程到手机日历</view>
        <view class="muted mt-s">
          将选定日期范围内的拾光集行程写入手机自带日历，配合系统闹钟双重提醒
        </view>
        <view class="btn-17 mt" @click="exportSchedules">
          <view class="text-container">
            <text class="text">{{
              exporting ? '导出中...' : '导出行程到手机日历'
            }}</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 模式二：标准 .ics 日历导入与导出（全端通用） -->
    <view v-else>
      <view class="card mt">
        <view class="title">导入标准日历文件（.ics）</view>
        <view class="muted mt-s">
          兼容 Apple 日历、华为/小米/OPPO/vivo 日历导出、钉钉、飞书、Outlook、Google 日历及高校教务课程表 .ics
        </view>

        <view class="ics-actions mt">
          <!-- #ifdef H5 -->
          <view class="btn-17 flex-1" @click="chooseIcsFile">
            <view class="text-container">
              <text class="text">选择 .ics 日历文件</text>
            </view>
          </view>
          <!-- #endif -->
          <view class="btn-17 flex-1" @click="fillSampleIcs">
            <view class="text-container">
              <text class="text">加载示例日历</text>
            </view>
          </view>
        </view>

        <textarea
          v-model="icsText"
          class="textarea mt"
          placeholder="可选择 .ics 文件，或直接粘贴 BEGIN:VCALENDAR ... END:VCALENDAR 日历文本"
          maxlength="-1"
        />

        <view class="row gap mt">
          <view class="btn-17 flex-1" @click="parseIcsInput">
            <view class="text-container">
              <text class="text">解析日历行程</text>
            </view>
          </view>
          <view v-if="icsText" class="btn-17" @click="clearIcs">
            <view class="text-container"><text class="text">清空</text></view>
          </view>
        </view>
      </view>

      <view v-if="icsEvents.length > 0" class="card">
        <view class="row-between">
          <view class="title">解析结果预览（{{ icsEvents.length }} 条）</view>
          <text class="btn-text" @click="toggleSelectAll('ics')">
            {{ allIcsSelected ? '取消全选' : '全选' }}
          </text>
        </view>
        <view class="muted mt-s">
          已勾选 {{ selectedIcsCount }} 条，导入时服务端自动跳过完全重复的行程
        </view>

        <view
          v-for="ev in icsEvents"
          :key="ev.uid"
          class="event-row"
          @click="toggleEvent('ics', ev.uid)"
        >
          <CheckBox
            :checked="isSelected('ics', ev.uid)"
            size="22px"
            class="event-check"
          />
          <view class="event-main">
            <view class="row gap-xs">
              <text class="event-title">{{ ev.title }}</text>
              <text v-if="ev.allDay" class="tag info">全天</text>
            </view>
            <view class="sub mt-xs">
              {{ formatEventRange(ev) }}
              <text v-if="ev.location"> · {{ ev.location }}</text>
            </view>
            <view v-if="ev.description" class="cal-source">
              {{ ev.description }}
            </view>
          </view>
          <view class="btn-17 xs" @click.stop="importSingleEvent(ev, 'ics')">
            <view class="text-container"><text class="text">导入</text></view>
          </view>
        </view>

        <view class="btn-17 mt" @click="importSelected('ics')">
          <view class="text-container">
            <text class="text">{{
              importing
                ? '导入中...'
                : `批量导入已选行程（${selectedIcsCount} 条）`
            }}</text>
          </view>
        </view>
      </view>

      <view class="card">
        <view class="title">导出为 .ics 日历文件</view>
        <view class="muted mt-s">
          导出当前选定范围（{{ startDate }} 至 {{ endDate }}）内的拾光集行程，方便导入其他日历应用
        </view>
        <view class="btn-17 mt" @click="exportIcsFile">
          <view class="text-container">
            <text class="text">{{
              exporting ? '导出中...' : '导出 .ics 日历文件'
            }}</text>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import CheckBox from '@/components/CheckBox.vue';
import { computed, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import {
  buildSampleIcs,
  checkPermissions,
  exportSchedulesToIcs,
  exportToSystemCalendar,
  importFromSystemCalendar,
  isSupported,
  openAppSettings,
  parseIcsText,
  pickIcsFile,
  requestCalendarPermissions
} from '@/services/calendar';
import { requireLogin } from '@/utils/auth';
import { addDays, today } from '@/utils/format';

const supported = ref(isSupported());
const granted = ref(false);
// Android App 默认展示手机系统日历，H5 默认展示 .ics 日历导入
const mode = ref(isSupported() ? 'system' : 'ics');

const rangePresets = [
  { label: '今天', days: 0 },
  { label: '近7天', days: 7 },
  { label: '近30天', days: 30 }
];
const activeRangeDays = ref(7);
const startDate = ref(today());
const endDate = ref(addDays(today(), 7));

const systemEvents = ref([]);
const selectedSystem = ref([]);
const loadingSystem = ref(false);

const icsText = ref('');
const icsEvents = ref([]);
const selectedIcs = ref([]);

const exporting = ref(false);
const importing = ref(false);

const selectedSystemCount = computed(() => selectedSystem.value.length);
const allSystemSelected = computed(
  () =>
    systemEvents.value.length > 0 &&
    selectedSystem.value.length === systemEvents.value.length
);

const selectedIcsCount = computed(() => selectedIcs.value.length);
const allIcsSelected = computed(
  () =>
    icsEvents.value.length > 0 &&
    selectedIcs.value.length === icsEvents.value.length
);

function applyRangePreset(days) {
  activeRangeDays.value = days;
  startDate.value = today();
  endDate.value = addDays(today(), days);
  if (supported.value && granted.value) loadSystemEvents();
}

function onStartDateChange(e) {
  activeRangeDays.value = -1;
  startDate.value = e.detail.value;
  if (endDate.value < startDate.value) endDate.value = startDate.value;
  if (supported.value && granted.value) loadSystemEvents();
}

function onEndDateChange(e) {
  activeRangeDays.value = -1;
  endDate.value = e.detail.value;
  if (supported.value && granted.value) loadSystemEvents();
}

function formatEventRange(ev) {
  const s = String(ev.startTime || '').slice(5, 16).replace('T', ' ');
  const e = String(ev.endTime || '').slice(11, 16);
  return e ? `${s} - ${e}` : s;
}

function isSelected(kind, uid) {
  const arr = kind === 'system' ? selectedSystem.value : selectedIcs.value;
  return arr.includes(uid);
}

function toggleEvent(kind, uid) {
  const target = kind === 'system' ? selectedSystem : selectedIcs;
  if (target.value.includes(uid)) {
    target.value = target.value.filter((x) => x !== uid);
  } else {
    target.value = target.value.concat([uid]);
  }
}

function toggleSelectAll(kind) {
  if (kind === 'system') {
    selectedSystem.value = allSystemSelected.value
      ? []
      : systemEvents.value.map((x) => x.uid);
  } else {
    selectedIcs.value = allIcsSelected.value
      ? []
      : icsEvents.value.map((x) => x.uid);
  }
}

function refreshPermission() {
  if (!requireLogin()) return;
  const state = checkPermissions();
  supported.value = state.supported;
  granted.value = state.granted;
  if (state.supported && state.granted) {
    loadSystemEvents();
  }
}

async function requestPermissionAndLoad() {
  const state = await requestCalendarPermissions();
  supported.value = state.supported;
  granted.value = state.granted;
  if (state.read) {
    uni.showToast({ title: '日历权限已授权', icon: 'success' });
    loadSystemEvents();
  } else {
    uni.showToast({
      title: '权限未授予，请点「系统设置」开启日历权限',
      icon: 'none'
    });
  }
}

function openSettings() {
  openAppSettings();
  uni.showToast({ title: '请在设置中开启日历权限', icon: 'none' });
}

async function loadSystemEvents() {
  if (!supported.value) return;
  if (!granted.value) {
    const state = await requestCalendarPermissions();
    granted.value = state.granted;
    if (!state.read) return;
  }
  loadingSystem.value = true;
  try {
    const list = await importFromSystemCalendar(startDate.value, endDate.value);
    systemEvents.value = list;
    selectedSystem.value = list.map((x) => x.uid);
  } catch (e) {
    systemEvents.value = [];
    selectedSystem.value = [];
    uni.showToast({ title: e.message || '读取系统日历失败', icon: 'none' });
  } finally {
    loadingSystem.value = false;
  }
}

async function chooseIcsFile() {
  try {
    const content = await pickIcsFile();
    if (!content) return;
    icsText.value = content;
    parseIcsInput();
  } catch (e) {
    uni.showToast({ title: e.message || '读取文件失败', icon: 'none' });
  }
}

function fillSampleIcs() {
  icsText.value = buildSampleIcs(addDays(today(), 1));
  parseIcsInput();
}

function clearIcs() {
  icsText.value = '';
  icsEvents.value = [];
  selectedIcs.value = [];
}

function parseIcsInput() {
  const list = parseIcsText(icsText.value);
  if (list.length === 0) {
    uni.showToast({
      title: '未解析到有效日历事件（VEVENT），请检查 .ics 格式',
      icon: 'none'
    });
    return;
  }
  icsEvents.value = list;
  selectedIcs.value = list.map((x) => x.uid);
  uni.showToast({ title: `解析成功，共 ${list.length} 条行程`, icon: 'none' });
}

function toImportPayload(ev) {
  return {
    title: ev.title,
    location: ev.location || '',
    startTime: ev.startTime,
    endTime: ev.endTime,
    remark: ev.description || '',
    source: 4
  };
}

async function importSingleEvent(ev, kind) {
  if (importing.value) return;
  importing.value = true;
  try {
    const res = await scheduleApi.batchImport([toImportPayload(ev)]);
    if (res && res.duplicated > 0) {
      uni.showToast({ title: '该行程已存在，已自动跳过', icon: 'none' });
    } else {
      uni.showToast({ title: '已导入为我的行程', icon: 'none' });
    }
    if (kind === 'system') {
      systemEvents.value = systemEvents.value.filter((x) => x.uid !== ev.uid);
      selectedSystem.value = selectedSystem.value.filter((x) => x !== ev.uid);
    } else {
      icsEvents.value = icsEvents.value.filter((x) => x.uid !== ev.uid);
      selectedIcs.value = selectedIcs.value.filter((x) => x !== ev.uid);
    }
  } catch (e) {
    uni.showToast({ title: e.message || '导入失败', icon: 'none' });
  } finally {
    importing.value = false;
  }
}

async function importSelected(kind) {
  const sourceList = kind === 'system' ? systemEvents.value : icsEvents.value;
  const selectedIds = kind === 'system' ? selectedSystem.value : selectedIcs.value;
  const picked = sourceList.filter((x) => selectedIds.includes(x.uid));
  if (picked.length === 0) {
    uni.showToast({ title: '请先勾选要导入的日历行程', icon: 'none' });
    return;
  }
  if (importing.value) return;
  importing.value = true;
  try {
    const res = await scheduleApi.batchImport(picked.map(toImportPayload));
    const imported = (res && res.imported) || 0;
    const dup = (res && res.duplicated) || 0;
    const msg =
      dup > 0
        ? `成功导入 ${imported} 条，自动跳过重复 ${dup} 条`
        : `成功导入 ${imported} 条日历行程`;
    uni.showToast({ title: msg, icon: 'none', duration: 2600 });

    const firstDate = String(picked[0].startTime || '').slice(0, 10);
    if (firstDate) {
      uni.setStorageSync('schedule_focus_date', firstDate);
    }
    if (kind === 'system') {
      systemEvents.value = systemEvents.value.filter(
        (x) => !selectedIds.includes(x.uid)
      );
      selectedSystem.value = [];
    } else {
      icsEvents.value = icsEvents.value.filter(
        (x) => !selectedIds.includes(x.uid)
      );
      selectedIcs.value = [];
    }
  } catch (e) {
    uni.showToast({ title: e.message || '批量导入失败', icon: 'none' });
  } finally {
    importing.value = false;
  }
}

async function exportSchedules() {
  if (!supported.value) {
    uni.showToast({ title: '请切换至「导入 .ics 日历」导出 .ics 文件', icon: 'none' });
    return;
  }
  exporting.value = true;
  try {
    const list = await scheduleApi.list({
      startDate: startDate.value,
      endDate: endDate.value
    });
    if (!list || list.length === 0) {
      uni.showToast({ title: '该日期范围没有行程可导出', icon: 'none' });
      return;
    }
    const result = await exportToSystemCalendar(list);
    if (result.failed) {
      uni.showModal({
        title: result.written ? '部分行程写入失败' : '写入手机日历失败',
        content: `成功 ${result.written} 条，失败 ${result.failed} 条，跳过 ${result.skipped} 条。请检查日历账户和写入权限，避免重复导出已成功的行程。`,
        showCancel: false
      });
      return;
    }
    uni.showToast({
      title: `已写入手机日历 ${result.written} 条，跳过 ${result.skipped} 条`,
      icon: 'none'
    });
  } catch (e) {
    uni.showToast({ title: e.message || '导出失败', icon: 'none' });
  } finally {
    exporting.value = false;
  }
}

async function exportIcsFile() {
  exporting.value = true;
  try {
    const list = await scheduleApi.list({
      startDate: startDate.value,
      endDate: endDate.value
    });
    if (!list || list.length === 0) {
      uni.showToast({ title: '该日期范围没有行程可导出', icon: 'none' });
      return;
    }
    const { count } = exportSchedulesToIcs(list);
    uni.showToast({
      title: isSupported()
        ? `已生成 ${count} 条行程的 .ics 并复制到剪贴板`
        : `已导出 ${count} 条行程为 shiguangji-schedules.ics`,
      icon: 'none'
    });
  } catch (e) {
    uni.showToast({ title: e.message || '导出失败', icon: 'none' });
  } finally {
    exporting.value = false;
  }
}

onShow(refreshPermission);
</script>

<style scoped>
.hero-card {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 26rpx 28rpx;
  margin-bottom: 28rpx;
  box-shadow: 6px 6px 0 #000;
}
.hero-title {
  font-family: var(--font-display);
  font-size: 32rpx;
  font-weight: 800;
  color: #000;
}
.hero-sub {
  margin-top: 10rpx;
  font-size: 23rpx;
  color: #4b5563;
  line-height: 1.45;
}
.hero-badge {
  flex-shrink: 0;
  margin-left: 16rpx;
  padding: 6rpx 14rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 20rpx;
  font-weight: 700;
}
.btn-refresh {
  flex-shrink: 0;
  margin-left: 20rpx;
  padding: 8rpx 26rpx;
}
.btn-refresh .text {
  line-height: 1.3;
}
.tip-box {
  background: #ffffff;
  border: 2px solid #000;
  box-shadow: 3px 3px 0 #4a90e2;
  color: #111827;
  font-size: 24rpx;
  padding: 16rpx 22rpx;
  border-radius: 0;
  line-height: 1.5;
}
.quick-ranges {
  display: flex;
  gap: 10rpx;
}
.range-chip {
  padding: 6rpx 16rpx;
  border-radius: 0;
  background: #ffffff;
  color: #111827;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 600;
  border: 1.5px solid #000;
}
.range-chip.active {
  background: #000;
  color: #ffffff;
  border-color: #000;
  font-weight: 700;
}
.select-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16rpx;
  padding-bottom: 10rpx;
  border-bottom: 1px solid rgba(0, 0, 0, 0.16);
}
.ics-actions {
  display: flex;
  gap: 14rpx;
}
.event-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
  padding: 20rpx 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.16);
}
.event-row:last-child {
  border-bottom: none;
}
.event-check {
  flex-shrink: 0;
  margin-top: 2rpx;
}
.check-box {
  width: 40rpx;
  height: 40rpx;
  border-radius: 50%;
  border: 2rpx solid #d1d5db;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24rpx;
  font-weight: 700;
  color: #ffffff;
  flex-shrink: 0;
}
.check-box.checked {
  background: #111827;
  border-color: #111827;
}
.event-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 10rpx;
}
.mt-xs {
  margin-top: 6rpx;
}
.event-title {
  font-size: 28rpx;
  font-weight: 700;
  color: #000;
}
.cal-source {
  margin-top: 4rpx;
  font-size: 22rpx;
  color: #4b5563;
}
.event-row .btn-17 {
  flex-shrink: 0;
}
</style>

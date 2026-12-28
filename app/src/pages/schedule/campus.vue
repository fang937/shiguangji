<template>
  <view class="page campus-page">
    <view class="hero-card">
      <view class="row-between">
        <view>
          <view class="hero-title">超级课程表 · PDF/拍照识课</view>
          <view class="hero-sub">
            支持上传教务 PDF 课表或拍照截图（PP-OCR 表格结构识别），也支持超星学习通作业 DDL 与周课表文本解析，一键生成彩色周课表并自动编排待办
          </view>
        </view>
        <text class="hero-badge">PP-OCR</text>
      </view>
    </view>

    <!-- PP-OCR PDF / 图片课表识别卡片 -->
    <view class="card ocr-card">
      <view class="row-between">
        <view class="title">上传 PDF 课表 / 拍照识课</view>
        <text class="link-mini" @click="goTimetable">查看周课表 ›</text>
      </view>
      <view class="muted mt-s">
        自动识别合并单元格、节次时间、单双周、教室与教师；识别后可一键写入超级课程表并将待办自动编排进空闲时段
      </view>

      <view class="ocr-btn-row mt">
        <view class="btn-17 sm flex-1" @click="handlePickPdf">
          <view class="text-container">
            <text class="text">{{ ocrLoading ? 'PP-OCR 识别中...' : '上传 PDF / 文档课表' }}</text>
          </view>
        </view>
        <view class="btn-17 sm flex-1" @click="handlePickImage">
          <view class="text-container">
            <text class="text">拍照 / 相册识课</text>
          </view>
        </view>
      </view>

      <view v-if="ocrLoading" class="ocr-loading mt-s">
        正在调用 PP-StructureV3 解析课表表格结构，通常需要 5~45 秒，请稍候...
      </view>
      <view v-if="ocrFileName && !ocrLoading" class="ocr-file mt-s">
        已识别文件：{{ ocrFileName }}（{{ ocrCourses.length }} 门课程<text v-if="ocrExtraCount > 0">，{{ ocrExtraCount }} 条作业/考试</text>）
      </view>

      <view v-if="ocrConflicts.length > 0" class="ocr-conflict mt-s">
        冲突提醒：{{ ocrConflicts[0] }}
      </view>

      <view
        v-if="!ocrLoading && ocrCourses.length === 0 && ocrRawPreview"
        class="ocr-fallback mt-s"
      >
        <view class="ocr-fallback-title">已提取文档内容，但未自动匹配到标准课表结构</view>
        <view class="ocr-fallback-text">{{ ocrRawPreview }}</view>
        <view class="btn-17 xs mt-xs" @click="fillRawTextFromOcr">
          <view class="text-container">
            <text class="text">填入下方文本继续智能解析</text>
          </view>
        </view>
      </view>

      <view v-if="ocrCourses.length > 0" class="ocr-result mt">
        <view class="row-between">
          <view class="sub strong">识别出的周课表（{{ ocrCourses.length }} 门）</view>
          <text class="btn-text" @click="ocrCourses = []">清空</text>
        </view>

        <view
          v-for="(c, idx) in ocrCourses"
          :key="'oc_' + idx"
          class="ocr-course-row"
        >
          <view class="oc-dot" :style="{ backgroundColor: c.color || '#2D3748' }"></view>
          <view class="flex-1">
            <view class="row gap-xs">
              <text class="oc-name">{{ c.courseName }}</text>
              <text v-if="c.conflict" class="tag warn">冲突</text>
            </view>
            <view class="sub mt-xs">
              {{ dayLabel(c.dayOfWeek) }} 第{{ c.startPeriod }}-{{ c.endPeriod }}节
              · {{ c.startWeek }}-{{ c.endWeek }}周{{ parityText(c.weekParity) }}
              <text v-if="c.location"> · {{ c.location }}</text>
              <text v-if="c.teacher"> · {{ c.teacher }}</text>
            </view>
          </view>
        </view>

        <view class="btn-17 mt" @click="commitOcrCourses(false)">
          <view class="text-container">
            <text class="text">{{ ocrSaving ? '导入中...' : '导入至超级课程表（同步未来4周行程）' }}</text>
          </view>
        </view>
        <view class="btn-17 mt-s" @click="commitOcrCourses(true)">
          <view class="text-container">
            <text class="text">{{ ocrSaving ? '编排中...' : '导入课表 + 一键 AI 自动编排待办' }}</text>
          </view>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="title">学习通文本 / 文件快捷导入</view>
      <view class="muted mt-s">
        直接从超星学习通「我的课程 / 待办作业 / 考试」或教务系统复制文本粘贴到下方，即可自动结构化识别
      </view>

      <view class="preset-row mt">
        <view class="preset-chip" @click="loadChaoxingSample">
          学习通作业 / 考试示例
        </view>
        <view class="preset-chip" @click="loadCourseSample">
          大学周课表示例
        </view>
        <!-- #ifdef H5 -->
        <view class="preset-chip gold" @click="pickCampusFile">
          上传 .ics / .json 文件
        </view>
        <!-- #endif -->
      </view>

      <textarea
        v-model="rawText"
        class="textarea mt"
        maxlength="-1"
        placeholder="粘贴学习通作业/考试或课表文本，例如：&#10;《数据结构》第5次实验报告 截止时间：2026-12-28 23:59 未交&#10;周一 第1-2节 08:00-09:40 操作系统 教一-302 [1-16周]"
      />

      <view class="setting-row mt">
        <text class="setting-label">课表展开周数</text>
        <view class="week-chips">
          <text
            v-for="w in weekOptions"
            :key="w.value"
            class="week-chip"
            :class="{ active: weeksAhead === w.value }"
            @click="weeksAhead = w.value"
          >
            {{ w.label }}
          </text>
        </view>
      </view>

      <view class="row gap mt">
        <view class="btn-17 flex-1" @click="parseText">
          <view class="text-container">
            <text class="text">{{ parsing ? '智能识别中...' : '智能解析校园日程' }}</text>
          </view>
        </view>
        <view v-if="rawText" class="btn-17" @click="clearAll">
          <view class="text-container"><text class="text">清空</text></view>
        </view>
      </view>
    </view>

    <view v-if="items.length > 0" class="card">
      <view class="row-between">
        <view class="title">识别结果预览（{{ items.length }} 条）</view>
        <text class="btn-text" @click="toggleAll">
          {{ allSelected ? '取消全选' : '全选' }}
        </text>
      </view>
      <view class="muted mt-s">
        已选 {{ selectedIds.length }} 条，支持逐条切换导入目标（行程 / 待办 / 两者同时导入），自动去重
      </view>

      <view
        v-for="item in items"
        :key="item._uid"
        class="item-row"
        @click="toggleOne(item._uid)"
      >
        <CheckBox
          :checked="selectedIds.includes(item._uid)"
          size="22px"
          class="campus-check"
        />
        <view class="item-main">
          <view class="row gap-xs">
            <text class="tag" :class="kindClass(item.kind)">
              {{ kindLabel(item.kind) }}
            </text>
            <text class="item-title">{{ item.title }}</text>
          </view>
          <view class="sub mt-xs">
            {{ formatRange(item) }}
            <text v-if="item.location"> · {{ item.location }}</text>
          </view>
          <view class="target-row" @click.stop="cycleImportTarget(item)">
            <text class="target-pill">
              导入至：{{ targetLabel(item.importAs) }}（点此切换）
            </text>
          </view>
        </view>
      </view>

      <view class="btn-17 mt" @click="commitImport">
        <view class="text-container">
          <text class="text">{{
            committing
              ? '批量导入中...'
              : `一键导入已选日程（${selectedIds.length} 条）`
          }}</text>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="row-between">
        <view class="flex-1">
          <view class="title">自动监听学习通通知</view>
          <view class="muted mt-s">
            在「抓取授权」中开启「超星学习通 / 雨课堂 / 智慧树」，收到作业或签到通知后自动生成待办
          </view>
        </view>
        <view class="btn-17 xs mini-go" @click="goCapture">
          <view class="text-container"><text class="text">去开启</text></view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import CheckBox from '@/components/CheckBox.vue';
import { computed, ref } from 'vue';
import { campusApi } from '@/api/campus';
import { timetableApi } from '@/api/timetable';
import {
  pickTimetableDocument,
  pickTimetableImage,
  uploadForOcr
} from '@/services/filePicker';
import { addDays, today } from '@/utils/format';

const weekOptions = [
  { label: '未来1周', value: 1 },
  { label: '未来2周', value: 2 },
  { label: '未来4周', value: 4 }
];

const dayNames = ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日'];
const ocrLoading = ref(false);
const ocrSaving = ref(false);
const ocrFileName = ref('');
const ocrCourses = ref([]);
const ocrConflicts = ref([]);
const ocrExtraCount = ref(0);
const ocrRawFull = ref('');
const ocrRawPreview = ref('');

const rawText = ref('');
const weeksAhead = ref(2);
const parsing = ref(false);
const committing = ref(false);
const items = ref([]);
const selectedIds = ref([]);

const allSelected = computed(
  () => items.value.length > 0 && selectedIds.value.length === items.value.length
);

function kindLabel(kind) {
  if (kind === 'homework') return '学习通作业';
  if (kind === 'exam') return '考试';
  return '课程';
}

function kindClass(kind) {
  if (kind === 'exam') return 'warn';
  if (kind === 'homework') return 'info';
  return 'ok';
}

function targetLabel(mode) {
  if (mode === 'todo') return '仅待办';
  if (mode === 'both') return '行程 + 待办';
  return '仅行程';
}

function cycleImportTarget(item) {
  const order = ['schedule', 'both', 'todo'];
  const idx = order.indexOf(item.importAs || 'schedule');
  item.importAs = order[(idx + 1) % order.length];
}

function formatRange(item) {
  const s = String(item.startTime || '').slice(5, 16).replace('T', ' ');
  const e = String(item.endTime || '').slice(11, 16);
  return e ? `${s} - ${e}` : s;
}

function toggleOne(uid) {
  if (selectedIds.value.includes(uid)) {
    selectedIds.value = selectedIds.value.filter((x) => x !== uid);
  } else {
    selectedIds.value = selectedIds.value.concat([uid]);
  }
}

function toggleAll() {
  selectedIds.value = allSelected.value
    ? []
    : items.value.map((x) => x._uid);
}

function loadChaoxingSample() {
  const d1 = addDays(today(), 1);
  const d2 = addDays(today(), 2);
  const d3 = addDays(today(), 3);
  rawText.value = [
    `《数据结构与算法》第5次实验报告 截止时间：${d1} 23:59 未交`,
    `高等数学 期末考试 ${d2} 09:00-11:00 地点：博学楼A204`,
    `《操作系统》章节测验：进程调度 截止时间：${d3} 18:00 未交`
  ].join('\n');
  parseText();
}

function loadCourseSample() {
  rawText.value = [
    '周一 第1-2节 08:00-09:40 高等数学(上) 教一-302 张教授 [1-16周]',
    '周三 第3-4节 10:00-11:40 数据结构与算法 实验楼405 李老师 [1-16周]',
    '周五 第5-6节 14:00-15:40 大学英语 逸夫楼201 王老师 [1-16周]'
  ].join('\n');
  parseText();
}

function pickCampusFile() {
  // #ifdef H5
  const input = document.createElement('input');
  input.type = 'file';
  input.accept = '.ics,.json,.txt,.csv,text/calendar,application/json,text/plain';
  input.onchange = (e) => {
    const file = e.target && e.target.files && e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      rawText.value = String(reader.result || '');
      parseText();
    };
    reader.readAsText(file, 'utf-8');
  };
  input.click();
  // #endif
}

function clearAll() {
  rawText.value = '';
  items.value = [];
  selectedIds.value = [];
}

async function parseText() {
  if (!rawText.value.trim()) {
    uni.showToast({ title: '请先粘贴学习通作业或课表文本', icon: 'none' });
    return;
  }
  parsing.value = true;
  try {
    const res = await campusApi.parse({
      rawText: rawText.value,
      weeksAhead: weeksAhead.value
    });
    const list = ((res && res.items) || []).map((it, idx) => ({
      ...it,
      _uid: `c_${idx}_${it.startTime}_${it.title}`
    }));
    items.value = list;
    selectedIds.value = list.map((x) => x._uid);
    uni.showToast({ title: `成功识别 ${list.length} 条校园日程`, icon: 'success' });
  } finally {
    parsing.value = false;
  }
}

async function commitImport() {
  const chosen = items.value.filter((x) => selectedIds.value.includes(x._uid));
  if (chosen.length === 0) {
    uni.showToast({ title: '请先勾选要导入的日程', icon: 'none' });
    return;
  }
  committing.value = true;
  try {
    const payload = chosen.map((x) => ({
      title: x.title,
      kind: x.kind,
      importAs: x.importAs || 'schedule',
      location: x.location || '',
      startTime: x.startTime,
      endTime: x.endTime,
      remark: x.remark || '',
      hardConstraint: x.hardConstraint || 0,
      remindOffsetMinutes: x.remindOffsetMinutes || 15
    }));
    const res = await campusApi.commit(payload);
    const sImp = (res && res.scheduleImported) || 0;
    const sDup = (res && res.scheduleDuplicated) || 0;
    const tImp = (res && res.todoImported) || 0;
    const parts = [];
    if (sImp > 0) parts.push(`导入 ${sImp} 条行程`);
    if (tImp > 0) parts.push(`导入 ${tImp} 条待办`);
    if (sDup > 0) parts.push(`跳过重复 ${sDup} 条`);
    uni.showToast({
      title: parts.length ? parts.join('，') : '所选日程已存在',
      icon: 'none',
      duration: 2800
    });
    const firstDate = String(chosen[0].startTime || '').slice(0, 10);
    if (firstDate) {
      uni.setStorageSync('schedule_focus_date', firstDate);
    }
    items.value = items.value.filter((x) => !selectedIds.value.includes(x._uid));
    selectedIds.value = [];
  } finally {
    committing.value = false;
  }
}

function dayLabel(d) {
  return dayNames[d] || `周${d}`;
}

function parityText(p) {
  if (p === 1) return '(单)';
  if (p === 2) return '(双)';
  return '';
}

async function runOcr(picked) {
  if (!picked) return;
  ocrLoading.value = true;
  ocrFileName.value = picked.name || '课表文档';
  ocrRawFull.value = '';
  ocrRawPreview.value = '';
  try {
    const res = await uploadForOcr(picked, { weeksAhead: weeksAhead.value });
    ocrCourses.value = (res && res.courses) || [];
    ocrConflicts.value = (res && res.conflicts) || [];
    const extraItems = (res && res.items) || [];
    ocrExtraCount.value = extraItems.length;
    if (extraItems.length > 0) {
      const mapped = extraItems.map((it, idx) => ({
        ...it,
        _uid: `ocr_${idx}_${it.startTime}_${it.title}`
      }));
      items.value = mapped;
      selectedIds.value = mapped.map((x) => x._uid);
    }
    if (ocrCourses.value.length === 0 && extraItems.length === 0) {
      const md = String((res && res.rawMarkdown) || '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
      ocrRawFull.value = md;
      ocrRawPreview.value = md.length > 260 ? `${md.slice(0, 260)}...` : md;
      uni.showToast({ title: '未自动识别到标准课表，请查看下方提取内容或更换更清晰文件', icon: 'none', duration: 3000 });
    } else {
      uni.showToast({
        title: `识别到 ${ocrCourses.value.length} 门课程`,
        icon: 'success'
      });
    }
  } finally {
    ocrLoading.value = false;
  }
}

function fillRawTextFromOcr() {
  if (!ocrRawFull.value) return;
  rawText.value = ocrRawFull.value;
  parseText();
}

async function handlePickPdf() {
  if (ocrLoading.value) return;
  try {
    const picked = await pickTimetableDocument();
    await runOcr(picked);
  } catch (e) {
    uni.showToast({ title: (e && e.message) || '文件选择失败', icon: 'none' });
  }
}

async function handlePickImage() {
  if (ocrLoading.value) return;
  try {
    const picked = await pickTimetableImage();
    await runOcr(picked);
  } catch (e) {
    uni.showToast({ title: (e && e.message) || '图片选择失败', icon: 'none' });
  }
}

async function commitOcrCourses(autoArrangeTodos) {
  if (ocrCourses.value.length === 0 || ocrSaving.value) return;
  ocrSaving.value = true;
  try {
    const payload = {
      courses: ocrCourses.value.map((c) => ({
        courseName: c.courseName,
        teacher: c.teacher || '',
        location: c.location || '',
        dayOfWeek: c.dayOfWeek,
        startPeriod: c.startPeriod,
        endPeriod: c.endPeriod,
        startWeek: c.startWeek || 1,
        endWeek: c.endWeek || 16,
        weekParity: c.weekParity || 0,
        color: c.color || '',
        source: 'ppocr'
      })),
      syncToSchedule: true,
      weeksAhead: 4,
      autoArrangeTodos: !!autoArrangeTodos
    };
    const res = await timetableApi.batchSaveCourses(payload);
    // 如同时识别到学习通作业/考试，也一并导入
    if (items.value.length > 0 && selectedIds.value.length > 0) {
      const extraChosen = items.value
        .filter((x) => selectedIds.value.includes(x._uid))
        .map((x) => ({
          title: x.title,
          kind: x.kind,
          importAs: x.importAs || 'both',
          location: x.location || '',
          startTime: x.startTime,
          endTime: x.endTime,
          remark: x.remark || '',
          hardConstraint: x.hardConstraint || 0,
          remindOffsetMinutes: x.remindOffsetMinutes || 15
        }));
      await campusApi.commit(extraChosen);
    }
    const cs = (res && res.courseSaved) || 0;
    const si = (res && res.scheduleImported) || 0;
    const aa = (res && res.autoArrangedCount) || 0;
    const tip = autoArrangeTodos
      ? `导入 ${cs} 门课、同步 ${si} 节行程，自动编排 ${aa} 条待办`
      : `导入 ${cs} 门课，已同步未来 ${si} 节日程`;
    uni.showToast({ title: tip, icon: 'none', duration: 2600 });
    setTimeout(() => {
      uni.navigateTo({ url: '/pages/schedule/timetable' });
    }, 600);
  } finally {
    ocrSaving.value = false;
  }
}

function goTimetable() {
  uni.navigateTo({ url: '/pages/schedule/timetable' });
}

function goCapture() {
  uni.navigateTo({ url: '/pages/capture/index' });
}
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
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
  letter-spacing: 0.5rpx;
}
.hero-sub {
  margin-top: 8rpx;
  font-size: 23rpx;
  color: #4b5563;
  line-height: 1.5;
}
.hero-badge {
  flex-shrink: 0;
  margin-left: 16rpx;
  padding: 6rpx 16rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 700;
}
.preset-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}
.preset-chip {
  padding: 10rpx 20rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 700;
}
.preset-chip.gold {
  background: #ffffff;
  border-color: #000;
  color: #000;
}
.setting-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
}
.setting-label {
  font-size: 25rpx;
  color: #374151;
  font-weight: 600;
}
.week-chips {
  display: flex;
  gap: 10rpx;
}
.week-chip {
  padding: 6rpx 18rpx;
  border-radius: 0;
  background: #ffffff;
  color: #111827;
  font-family: var(--font-display);
  font-size: 22rpx;
  border: 2px solid #000;
}
.week-chip.active {
  background: #000;
  color: #ffffff;
  border-color: #000;
  font-weight: 700;
}
.item-row {
  display: flex;
  align-items: flex-start;
  gap: 16rpx;
  padding: 20rpx 0;
  border-bottom: 1.5px solid #000;
}
.item-row:last-child {
  border-bottom: none;
}
.campus-check {
  margin-top: 6rpx;
  flex-shrink: 0;
}
.check-box {
  margin-top: 4rpx;
  width: 40rpx;
  height: 40rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24rpx;
  font-weight: 700;
  color: #ffffff;
  flex-shrink: 0;
  box-sizing: border-box;
}
.check-box.checked {
  background: #000;
  border-color: #000;
}
.item-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 10rpx;
  flex-wrap: wrap;
}
.mt-xs {
  margin-top: 6rpx;
}
.item-title {
  font-size: 28rpx;
  font-weight: 700;
  color: #000;
}
.target-row {
  margin-top: 10rpx;
}
.target-pill {
  display: inline-block;
  font-size: 21rpx;
  color: #000;
  background: #ffffff;
  border: 1.5px solid #000;
  padding: 4rpx 14rpx;
  border-radius: 999rpx;
}
.mini-go {
  flex-shrink: 0;
  margin-left: 16rpx;
}
.link-mini {
  font-size: 23rpx;
  font-family: var(--font-display);
  color: #111827;
  font-weight: 700;
}
.ocr-btn-row {
  display: flex;
  gap: 14rpx;
}
.ocr-loading {
  font-size: 23rpx;
  color: #111827;
  background: #ffffff;
  border: 1.5px solid #000;
  padding: 12rpx 16rpx;
  border-radius: 0;
}
.ocr-file {
  font-size: 23rpx;
  color: #111827;
  background: #ffffff;
  border: 1.5px solid #000;
  padding: 10rpx 16rpx;
  border-radius: 0;
}
.ocr-conflict {
  font-size: 22rpx;
  color: #b91c1c;
  background: #ffffff;
  border: 1.5px solid #000;
  padding: 10rpx 16rpx;
  border-radius: 0;
}
.ocr-fallback {
  background: #f8fafd;
  border: 2px solid #000;
  border-radius: 0;
  padding: 16rpx;
}
.ocr-fallback-title {
  font-family: var(--font-display);
  font-size: 23rpx;
  font-weight: 800;
  color: #000;
}
.ocr-fallback-text {
  margin-top: 8rpx;
  font-size: 22rpx;
  color: #374151;
  line-height: 1.45;
  word-break: break-all;
}
.ocr-course-row {
  display: flex;
  align-items: center;
  gap: 14rpx;
  padding: 16rpx 0;
  border-bottom: 1.5px solid #000;
}
.oc-dot {
  width: 12rpx;
  height: 50rpx;
  border-radius: 0;
  flex-shrink: 0;
}
.oc-name {
  font-size: 27rpx;
  font-weight: 700;
  color: #000;
}
.strong {
  font-weight: 700;
  color: #000;
}
</style>

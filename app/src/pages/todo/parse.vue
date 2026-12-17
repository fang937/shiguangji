<template>
  <view class="page">
    <view class="card">
      <view class="title">粘贴通知原文</view>
      <view class="sub tip"
        >支持课程通知、快递取件、会议、面试、缴费等场景文本</view
      >
      <textarea
        v-model="text"
        class="textarea"
        placeholder="例如：明天下午三点图书馆三楼讨论大创项目，记得带电脑"
        maxlength="500"
      />
      <view class="row gap">
        <view class="btn-ghost flex-1" @click="startVoice">{{
          recording ? '识别中...' : '语音输入'
        }}</view>
        <view class="btn-ghost flex-1" @click="simulate">模拟一条通知</view>
        <view class="btn-primary flex-1" @click="parse">{{
          parsing ? '解析中...' : 'AI 解析'
        }}</view>
      </view>
    </view>

    <view v-if="result" class="card">
      <view class="row-between">
        <text class="title">解析结果</text>
        <text class="tag" :class="result.confidence === 1 ? 'ok' : 'warn'">
          {{
            result.confidence === 1 ? '高置信 · 可直接入库' : '低置信 · 请确认'
          }}
        </text>
      </view>
      <view class="muted mt-s">入库前可手动修改，AI 结果仅为建议</view>

      <view class="field">
        <text class="label">标题</text>
        <input
          v-model="form.title"
          class="input"
          placeholder="待办标题"
          maxlength="60"
        />
      </view>

      <view class="field">
        <text class="label">开始时间</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="startDate"
            @change="(e) => (startDate = e.detail.value)"
          >
            <view class="picker">{{ startDate || '选择日期' }}</view>
          </picker>
          <picker
            mode="time"
            :value="startClock"
            @change="(e) => (startClock = e.detail.value)"
          >
            <view class="picker">{{ startClock || '选择时间' }}</view>
          </picker>
        </view>
      </view>

      <view class="field">
        <text class="label">截止时间</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="deadlineDate"
            @change="(e) => (deadlineDate = e.detail.value)"
          >
            <view class="picker">{{ deadlineDate || '选择日期' }}</view>
          </picker>
          <picker
            mode="time"
            :value="deadlineClock"
            @change="(e) => (deadlineClock = e.detail.value)"
          >
            <view class="picker">{{ deadlineClock || '选择时间' }}</view>
          </picker>
        </view>
      </view>

      <view class="field">
        <text class="label">地点</text>
        <input
          v-model="form.location"
          class="input"
          placeholder="地点（可选）"
          maxlength="60"
        />
      </view>

      <view class="field">
        <text class="label">标签</text>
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
        <text class="label">事件类型</text>
        <picker
          :range="eventTypes"
          :value="eventTypeIndex"
          @change="onEventTypeChange"
        >
          <view class="picker">{{ form.eventType || '其他' }}</view>
        </picker>
      </view>
      <view class="field">
        <text class="label">原始分数</text>
        <input
          v-model="form.score"
          class="input"
          type="digit"
          placeholder="置信度分数，可修改"
        />
      </view>

      <view class="btn-primary save-btn" @click="confirmCreate('todo')">
        {{ result.confidence === 1 ? '直接入库待办' : '确认加入待办' }}
      </view>
      <view class="btn-ghost save-btn" @click="confirmCreate('schedule')">
        导入为行程
      </view>
      <view class="btn-ghost save-btn" @click="confirmCreate('both')">
        待办与行程一起导入
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue';
import { onLoad, onUnload } from '@dcloudio/uni-app';
import { aiApi } from '@/api/ai';
import { todoApi } from '@/api/todo';
import { scheduleApi } from '@/api/schedule';
import { useNotification } from '@/services/notification';
import { EVENT_TYPES, TAGS } from '@/utils/constants';

const text = ref('');
const result = ref(null);
const parsing = ref(false);
const recording = ref(false);
const eventTypes = EVENT_TYPES;
const form = ref({
  title: '',
  location: '',
  tag: '生活',
  eventType: '其他',
  score: ''
});
const startDate = ref('');
const startClock = ref('');
const deadlineDate = ref('');
const deadlineClock = ref('');

const eventTypeIndex = computed(() => {
  const idx = eventTypes.indexOf(form.value.eventType);
  return idx < 0 ? eventTypes.length - 1 : idx;
});

function onEventTypeChange(e) {
  form.value.eventType = eventTypes[Number(e.detail.value)];
}

function simulate() {
  useNotification().simulate();
}

/** 语音录入：App 端调用系统语音识别（讯飞引擎），H5 提示需在 App 内使用 */
function startVoice() {
  if (recording.value) return;
  // #ifdef APP-PLUS
  if (!window.plus || !plus.speech) {
    uni.showToast({ title: '当前设备不支持语音识别', icon: 'none' });
    return;
  }
  recording.value = true;
  plus.speech.startRecognize(
    { engine: 'iFly', punctuation: true, timeout: 15000 },
    (res) => {
      recording.value = false;
      const recognized = (res && res.result) || '';
      if (!recognized) {
        uni.showToast({ title: '没有听清，请重试', icon: 'none' });
        return;
      }
      text.value = recognized;
      parse();
    },
    () => {
      recording.value = false;
      uni.showToast({ title: '语音识别失败，请重试', icon: 'none' });
    }
  );
  // #endif
  // #ifndef APP-PLUS
  uni.showToast({ title: '语音输入需在 Android App 内使用', icon: 'none' });
  // #endif
}

function handleNotice(notice) {
  text.value = `${notice.title}：${notice.content}`;
}

function buildDateTime(date, clock) {
  if (!date) return null;
  return `${date}T${clock && clock.length === 5 ? `${clock}:00` : '00:00:00'}`;
}

function shiftMinutes(value, minutes) {
  const d = new Date(value);
  d.setMinutes(d.getMinutes() + minutes);
  const pad = (n) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(
    d.getHours()
  )}:${pad(d.getMinutes())}:00`;
}

/** 解析结果回填到可编辑表单 */
function fillForm(parsed) {
  form.value = {
    title: parsed.title || '',
    location: parsed.location || '',
    tag: parsed.tag || '生活',
    eventType: parsed.eventType || '其他',
    score:
      parsed.score === null || parsed.score === undefined
        ? ''
        : String(parsed.score)
  };
  startDate.value = parsed.startTime ? String(parsed.startTime).slice(0, 10) : '';
  startClock.value = parsed.startTime ? String(parsed.startTime).slice(11, 16) : '';
  deadlineDate.value = parsed.deadline
    ? String(parsed.deadline).slice(0, 10)
    : '';
  deadlineClock.value = parsed.deadline
    ? String(parsed.deadline).slice(11, 16)
    : '';
}

async function parse() {
  if (!text.value.trim()) {
    uni.showToast({ title: '请先输入通知文本', icon: 'none' });
    return;
  }
  parsing.value = true;
  try {
    result.value = await aiApi.parse(text.value);
    fillForm(result.value || {});
  } finally {
    parsing.value = false;
  }
}

function buildTodoPayload() {
  return {
    title: form.value.title,
    description: (result.value && result.value.description) || text.value,
    location: form.value.location,
    tag: form.value.tag,
    startTime: buildDateTime(startDate.value, startClock.value),
    deadline: buildDateTime(deadlineDate.value, deadlineClock.value),
    confidence: result.value ? result.value.confidence : 2,
    source: 1
  };
}

function buildSchedulePayload() {
  const start = buildDateTime(startDate.value, startClock.value);
  const deadline = buildDateTime(deadlineDate.value, deadlineClock.value);
  if (!start && !deadline) {
    return null;
  }
  const startTime = start || shiftMinutes(deadline, -60);
  const endTime =
    deadline && deadline > startTime ? deadline : shiftMinutes(startTime, 60);
  return {
    title: form.value.title,
    location: form.value.location,
    startTime,
    endTime,
    hardConstraint: 0,
    source: 2
  };
}

/** target：todo 仅待办；schedule 仅行程；both 两者都导入 */
async function confirmCreate(target) {
  if (!form.value.title.trim()) {
    uni.showToast({ title: '请填写标题', icon: 'none' });
    return;
  }
  const start = buildDateTime(startDate.value, startClock.value);
  const deadline = buildDateTime(deadlineDate.value, deadlineClock.value);
  if (start && deadline && deadline < start) {
    uni.showToast({ title: '截止时间不能早于开始时间', icon: 'none' });
    return;
  }
  const needSchedule = target === 'schedule' || target === 'both';
  // 先校验再落库，避免只导入了待办而行程因缺少时间被跳过
  if (needSchedule && !start && !deadline) {
    uni.showToast({ title: '请先填写时间，再导入行程', icon: 'none' });
    return;
  }
  if (target === 'todo' || target === 'both') {
    await todoApi.create(buildTodoPayload());
  }
  if (needSchedule) {
    const payload = buildSchedulePayload();
    await scheduleApi.create(payload);
    // 记录刚导入的行程日期，行程页打开时自动定位到该天
    uni.setStorageSync(
      'schedule_focus_date',
      (start || deadline).slice(0, 10)
    );
  }
  uni.showToast({
    title: target === 'both' ? '已导入待办与行程' : '已导入',
    icon: 'success'
  });
  result.value = null;
  text.value = '';
  setTimeout(() => {
    uni.switchTab({
      url:
        target === 'schedule'
          ? '/pages/schedule/index'
          : '/pages/todo/list'
    });
  }, 700);
}

onLoad(() => {
  const notification = useNotification();
  notification.start(handleNotice);
  uni.$on('notification', handleNotice);
});

onUnload(() => {
  useNotification().off(handleNotice);
  uni.$off('notification', handleNotice);
});
</script>

<style scoped>
.tip {
  margin: 10rpx 0 20rpx;
}
.textarea {
  width: 100%;
  height: 220rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
  font-size: 28rpx;
  box-sizing: border-box;
  margin-bottom: 24rpx;
}
.row.gap {
  gap: 16rpx;
}
.flex-1 {
  flex: 1;
}
.field {
  margin-top: 24rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #7a7168;
  margin-bottom: 12rpx;
}
.input {
  height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
}
.picker {
  min-width: 220rpx;
  height: 84rpx;
  line-height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
  color: #2b2622;
  text-align: center;
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
}
.chip {
  padding: 12rpx 28rpx;
  border-radius: 999rpx;
  background: #f7f3ee;
  color: #7a7168;
  font-size: 24rpx;
}
.chip.active {
  background: #f2664c;
  color: #ffffff;
}
.mt-s {
  margin-top: 10rpx;
}
.tag.ok {
  background: #e8f6ee;
  color: #2e9e6b;
}
.tag.warn {
  background: #fdf0e2;
  color: #e08a2b;
}
.kv {
  display: flex;
  padding: 16rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.k {
  width: 160rpx;
  color: #7a7168;
  font-size: 26rpx;
}
.v {
  flex: 1;
  font-size: 28rpx;
}
.save-btn {
  margin-top: 22rpx;
}
</style>

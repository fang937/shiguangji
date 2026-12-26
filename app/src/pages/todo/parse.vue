<template>
  <view class="page">
    <view class="card">
      <view class="row-between">
        <text class="title">粘贴通知原文</text>
        <text class="tag info">AI 智能提取</text>
      </view>
      <view class="muted mt-s"
        >支持课程通知、快递取件、会议、面试、缴费等自然语言文本</view
      >
      <textarea
        v-model="text"
        class="textarea mt parse-area"
        placeholder="例如：明天下午三点图书馆三楼讨论大创项目，记得带电脑"
        maxlength="500"
      />
      <view class="row gap mt">
        <view class="btn-ghost flex-1" @click="startVoice">{{
          recording ? '识别中...' : '语音输入'
        }}</view>
        <view class="btn-ghost flex-1" @click="simulate">模拟通知</view>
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
      <view class="muted mt-s">入库前可人工微调，AI 结果仅为建议</view>

      <view class="field mt">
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
            class="flex-1"
            @change="(e) => (startDate = e.detail.value)"
          >
            <view class="picker">{{ startDate || '选择日期' }}</view>
          </picker>
          <view class="picker flex-1" @click="openPicker('start')">
            {{ startClock || '选择时间' }}
          </view>
        </view>
      </view>

      <view class="field">
        <text class="label">截止时间</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="deadlineDate"
            class="flex-1"
            @change="(e) => (deadlineDate = e.detail.value)"
          >
            <view class="picker">{{ deadlineDate || '选择日期' }}</view>
          </picker>
          <view class="picker flex-1" @click="openPicker('deadline')">
            {{ deadlineClock || '选择时间' }}
          </view>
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
      <view class="row gap save-btn">
        <view class="btn-outline flex-1" @click="confirmCreate('schedule')">
          导入为行程
        </view>
        <view class="btn-ghost flex-1" @click="confirmCreate('both')">
          待办与行程一起导入
        </view>
      </view>
    </view>

    <TimePickerModal
      v-model:visible="pickerVisible"
      :value="pickerField === 'start' ? startClock || '09:00' : deadlineClock || '18:00'"
      :title="pickerField === 'start' ? '选择开始时间' : '选择截止时间'"
      :presets="['09:00', '14:00', '16:00', '19:00']"
      @confirm="onPickerConfirm"
    />
  </view>
</template>

<script setup>
import { ref, computed } from 'vue';
import { onLoad, onUnload } from '@dcloudio/uni-app';
import TimePickerModal from '@/components/TimePickerModal.vue';
import { aiApi } from '@/api/ai';
import { todoApi } from '@/api/todo';
import { scheduleApi } from '@/api/schedule';
import { useNotification } from '@/services/notification';
import { EVENT_TYPES, TAGS } from '@/utils/constants';
import { today } from '@/utils/format';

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
const pickerVisible = ref(false);
const pickerField = ref('start');

const eventTypeIndex = computed(() => {
  const idx = eventTypes.indexOf(form.value.eventType);
  return idx < 0 ? eventTypes.length - 1 : idx;
});

function openPicker(field) {
  pickerField.value = field;
  pickerVisible.value = true;
}

function onPickerConfirm(val) {
  if (pickerField.value === 'start') {
    if (!startDate.value) startDate.value = today();
    startClock.value = val;
  } else {
    if (!deadlineDate.value) deadlineDate.value = startDate.value || today();
    deadlineClock.value = val;
  }
}

function onEventTypeChange(e) {
  form.value.eventType = eventTypes[Number(e.detail.value)];
}

function simulate() {
  useNotification().simulate();
}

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
.parse-area {
  height: 210rpx;
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
}
.chip {
  padding: 12rpx 28rpx;
  border-radius: 999rpx;
  background: #f4f4f6;
  color: #52525b;
  font-size: 24rpx;
  font-weight: 500;
}
.chip.active {
  background: linear-gradient(135deg, #18181b 0%, #2b2b31 100%);
  color: #fbbf24;
}
.save-btn {
  margin-top: 20rpx;
}
</style>

<template>
  <view class="page">
    <view class="card">
      <view class="row-between">
        <text class="title">语音录入 / 粘贴原文</text>
        <text class="tag info">支持多条日程</text>
      </view>
      <view class="muted mt-s">
        直接点击「语音识别」说话，可一次连说多条日程（例如：明天上午9点到11点行政楼开会，下午3点图书馆讨论，后天晚上7点打球）
      </view>
      <textarea
        v-model="text"
        :focus="areaFocus"
        class="textarea mt parse-area"
        placeholder="点击下方「语音识别」直接开口说话，或粘贴课程通知、会议安排等多条文本..."
        maxlength="1000"
        @blur="areaFocus = false"
      />
      <view class="row gap mt">
        <view
          class="btn-17 sm flex-1"
          :class="{ 'voice-active-btn': voiceState !== 'idle' }"
          @click="toggleVoice"
        >
          <view class="text-container">
            <text class="text">{{
              voiceState === 'listening'
                ? '停止识别'
                : voiceState === 'processing'
                  ? '识别中...'
                  : '语音识别'
            }}</text>
          </view>
        </view>
        <view class="btn-17 sm" @click="simulate">
          <view class="text-container"><text class="text">模拟通知</text></view>
        </view>
        <view class="btn-17 sm flex-1" @click="parse">
          <view class="text-container">
            <text class="text">{{ parsing ? '解析中...' : 'AI 拆分解析' }}</text>
          </view>
        </view>
      </view>

      <!-- 粗野主义风格语音识别面板（支持 原生语音 → 录音转写 → 系统语音弹窗 3级级联） -->
      <view v-if="voicePanelVisible" class="voice-panel mt">
        <view class="voice-top">
          <view class="mic-orb" :class="{ pulsing: voiceState === 'listening' }">
            <view class="li-icon li-lg li-mic-white"></view>
          </view>
          <view class="voice-info">
            <view class="voice-status">{{ voiceModeLabel || '准备就绪' }}</view>
            <view class="wave-row">
              <view
                v-for="(h, idx) in waveBars"
                :key="idx"
                class="wave-bar"
                :class="{ active: voiceState === 'listening' }"
                :style="{ height: `${h}rpx` }"
              ></view>
            </view>
          </view>
        </view>

        <view class="voice-preview">
          <text v-if="liveTranscript" class="voice-live-text">{{ liveTranscript }}</text>
          <text v-else class="muted">
            {{
              voiceState === 'listening'
                ? '请说出日程内容，说完点「停止并识别」或「继续说下一条」...'
                : voiceState === 'processing'
                  ? '正在将语音转为文字，请稍候...'
                  : '点击下方按钮开始语音识别'
            }}
          </text>
        </view>

        <view v-if="voiceError" class="voice-error-box">
          <text class="voice-error-text">{{ voiceError }}</text>
          <text class="voice-setting-link" @click="goVoiceSettings">
            系统语音设置 ›
          </text>
        </view>

        <view v-if="speechDiagSummary" class="voice-diag">
          <text>{{ speechDiagSummary }}</text>
        </view>

        <view class="voice-actions">
          <view
            v-if="voiceState === 'listening'"
            class="vbtn vbtn-primary"
            @click="finishVoiceAndParse"
          >
            停止并识别
          </view>
          <view
            v-else-if="voiceState === 'processing'"
            class="vbtn vbtn-soft"
          >
            转写中...
          </view>
          <view
            v-else
            class="vbtn vbtn-primary"
            @click="startVoiceCapture(false)"
          >
            再说一条
          </view>
          <view class="vbtn vbtn-soft" @click="appendNextVoice">
            继续说下一条
          </view>
          <view class="vbtn vbtn-ghost" data-test="btn-record-asr" @click="openRecordAsrModal">
            录音转写
          </view>
          <view class="vbtn vbtn-ghost" @click="useSystemVoice">
            系统语音
          </view>
          <view class="vbtn vbtn-ghost" @click="focusKeyboardVoice">
            键盘语音
          </view>
          <view class="vbtn vbtn-cancel" @click="cancelVoicePanel">
            关闭
          </view>
        </view>
      </view>
    </view>

    <!-- 多条日程解析结果列表 -->
    <view v-if="items.length > 0" class="results-section">
      <view class="summary-bar">
        <view class="summary-left">
          <text class="summary-title">识别到 {{ items.length }} 条日程</text>
          <text class="muted">已选 {{ selectedCount }} 条</text>
        </view>
        <view class="summary-ops">
          <text class="op-link" @click="toggleSelectAll">{{
            allSelected ? '取消全选' : '全选'
          }}</text>
          <text class="op-link" @click="addEmptyItem">+ 新增</text>
        </view>
      </view>

      <view
        v-for="(item, idx) in items"
        :key="idx"
        class="card item-card"
        :class="{ unselected: !item.selected }"
      >
        <view class="item-head" @click="item.expanded = !item.expanded">
          <view class="item-check-wrap" @click.stop="item.selected = !item.selected">
            <CheckBox :checked="item.selected" size="22px" />
          </view>
          <view class="item-main">
            <view class="item-title-row">
              <text class="item-title">{{ item.title || '未命名日程' }}</text>
              <text
                class="tag"
                :class="item.confidence === 1 ? 'ok' : 'warn'"
              >
                {{ item.confidence === 1 ? '高置信' : '请确认' }}
              </text>
            </view>
            <view class="item-meta tabular">
              <text>{{ formatItemTimeSummary(item) }}</text>
              <text v-if="item.location"> · {{ item.location }}</text>
              <text> · {{ item.tag }}</text>
            </view>
          </view>
          <text class="item-toggle">{{ item.expanded ? '收起' : '编辑' }}</text>
        </view>

        <view v-if="item.expanded" class="item-editor">
          <view class="field">
            <text class="label">标题</text>
            <input
              v-model="item.title"
              class="input"
              placeholder="日程 / 待办标题"
              maxlength="60"
            />
          </view>

          <view class="field">
            <view class="row-between mb-xs">
              <text class="label" style="margin-bottom: 0">开始时间</text>
              <text class="op-link" @click="openRangeModal(idx)">
                日历选某天/多天时段
              </text>
            </view>
            <view class="row gap">
              <picker
                mode="date"
                :value="item.startDate || todayStr"
                class="flex-1"
                @change="(e) => onItemStartDateChange(item, e.detail.value)"
              >
                <view class="picker">{{ item.startDate || '选择日期' }}</view>
              </picker>
              <view class="picker flex-1" @click="openTimePicker(idx, 'start')">
                {{ item.startClock || '选择时间' }}
              </view>
            </view>
          </view>

          <view class="field">
            <text class="label">结束时间（可选，多天可改结束日期）</text>
            <view class="row gap">
              <picker
                mode="date"
                :value="item.endDate || item.startDate || todayStr"
                class="flex-1"
                @change="(e) => (item.endDate = e.detail.value)"
              >
                <view class="picker">{{ item.endDate || '结束日期' }}</view>
              </picker>
              <view class="picker flex-1" @click="openTimePicker(idx, 'end')">
                {{ item.endClock || '结束时间' }}
              </view>
            </view>
          </view>

          <view class="field">
            <text class="label">截止时间（可选，仅待办使用）</text>
            <view class="row gap">
              <picker
                mode="date"
                :value="item.deadlineDate || item.startDate || todayStr"
                class="flex-1"
                @change="(e) => (item.deadlineDate = e.detail.value)"
              >
                <view class="picker">{{ item.deadlineDate || '截止日期' }}</view>
              </picker>
              <view class="picker flex-1" @click="openTimePicker(idx, 'deadline')">
                {{ item.deadlineClock || '截止时间' }}
              </view>
            </view>
          </view>

          <view class="field">
            <text class="label">地点</text>
            <input
              v-model="item.location"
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
                :class="{ active: item.tag === tag }"
                @click="item.tag = tag"
                >{{ tag }}</view
              >
            </view>
          </view>

          <view class="field">
            <text class="label">事件类型</text>
            <picker
              :range="eventTypes"
              :value="eventTypeIndexOf(item.eventType)"
              @change="(e) => (item.eventType = eventTypes[Number(e.detail.value)])"
            >
              <view class="picker">{{ item.eventType || '其他' }}</view>
            </picker>
          </view>

          <view class="row-between">
            <text class="muted">可微调后再批量导入</text>
            <text class="danger-link" @click="removeItem(idx)">删除该条</text>
          </view>
        </view>
      </view>

      <view class="batch-actions">
        <view class="btn-17 save-btn" @click="confirmBatch('schedule')">
          <view class="text-container">
            <text class="text">批量导入为行程（{{ selectedCount }} 条）</text>
          </view>
        </view>
        <view class="row gap save-btn">
          <view class="btn-17 sm flex-1" @click="confirmBatch('todo')">
            <view class="text-container">
              <text class="text">批量加入待办（{{ selectedCount }} 条）</text>
            </view>
          </view>
          <view class="btn-17 sm flex-1" @click="confirmBatch('both')">
            <view class="text-container">
              <text class="text">待办与行程一起导入</text>
            </view>
          </view>
        </view>
      </view>
    </view>

    <TimePickerModal
      v-model:visible="tpVisible"
      :value="tpInitialValue"
      :title="tpTitle"
      :presets="['08:00', '09:00', '14:00', '16:00', '19:00']"
      @confirm="onTimePickerConfirm"
    />

    <DateTimeRangeModal
      v-model:visible="dtrVisible"
      title="选择该条日程时间段"
      :modes="['day_time_range', 'multi_day_range']"
      preset-type="schedule"
      :value="dtrInitialValue"
      @confirm="onRangeModalConfirm"
    />

    <!-- 录音转写方式选择弹窗（粗野主义风格：上传音频文件 / 现场开始录音） -->
    <view
      v-if="recordModalVisible"
      class="record-modal-mask"
      data-test="record-asr-modal"
      @click="closeRecordAsrModal"
    >
      <view class="record-modal-box" @click.stop>
        <view class="record-modal-head">
          <view>
            <text class="record-modal-title">录音转写</text>
            <view class="record-modal-sub">选择上传本地音频文件或现场实时录音，自动转为文字</view>
          </view>
          <view class="record-modal-close" @click="closeRecordAsrModal">×</view>
        </view>

        <view class="record-modal-options">
          <view
            class="record-opt-card"
            data-test="record-opt-upload"
            @click="chooseUploadAudio"
          >
            <view class="record-opt-main">
              <view class="record-opt-title">上传音频文件</view>
              <view class="record-opt-desc">
                支持 WAV / MP3 / M4A / AAC / OGG / WebM / FLAC（最大 20MB）
              </view>
            </view>
            <text class="record-opt-badge">选择文件 ›</text>
          </view>

          <view
            class="record-opt-card dark"
            data-test="record-opt-live"
            @click="chooseLiveRecord"
          >
            <view class="record-opt-main">
              <view class="record-opt-title">开始现场录音</view>
              <view class="record-opt-desc">
                打开麦克风实时录制，说完点击「停止并识别」自动转写文字
              </view>
            </view>
            <text class="record-opt-badge">开始录音 ›</text>
          </view>
        </view>

        <view class="record-modal-cancel" @click="closeRecordAsrModal">取消</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onUnload } from '@dcloudio/uni-app';
import CheckBox from '@/components/CheckBox.vue';
import DateTimeRangeModal from '@/components/DateTimeRangeModal.vue';
import TimePickerModal from '@/components/TimePickerModal.vue';
import { scheduleApi } from '@/api/schedule';
import { todoApi } from '@/api/todo';
import { pickAudioFile } from '@/services/filePicker';
import { parseMultipleSchedules } from '@/services/multiScheduleParser';
import { useNotification } from '@/services/notification';
import {
  getNativeSpeechInfo,
  openNativeVoiceSettings,
  startAudioRecordSession,
  startSystemSpeechIntent,
  startVoiceSession,
  stopVoiceSession,
  transcribeAudioFile
} from '@/services/voice';
import { EVENT_TYPES, TAGS } from '@/utils/constants';
import { formatDate, today } from '@/utils/format';

const todayStr = today();
const text = ref('');
const areaFocus = ref(false);
const items = ref([]);
const parsing = ref(false);
const eventTypes = EVENT_TYPES;

/* 语音识别状态 */
const voicePanelVisible = ref(false);
const voiceState = ref('idle'); // idle | listening | processing
const voiceModeLabel = ref('');
const liveTranscript = ref('');
const voiceError = ref('');
const voiceVolume = ref(0);
const speechDiag = ref(null);
let voiceAppendMode = false;
let autoParseAfterStop = false;

/* 弹窗状态 */
const recordModalVisible = ref(false);
const tpVisible = ref(false);
const tpIndex = ref(-1);
const tpField = ref('start');
const dtrVisible = ref(false);
const dtrIndex = ref(-1);

const selectedCount = computed(() => items.value.filter((i) => i.selected).length);
const allSelected = computed(
  () => items.value.length > 0 && items.value.every((i) => i.selected)
);

const waveBars = computed(() => {
  const base = voiceState.value === 'listening' ? Math.max(12, voiceVolume.value) : 10;
  const factors = [0.45, 0.78, 1, 0.72, 0.55, 0.9, 0.6];
  return factors.map((f) => Math.max(10, Math.min(54, Math.round(base * f * 0.62))));
});

const speechDiagSummary = computed(() => {
  const info = speechDiag.value;
  if (!info) return '';
  if (info.brand === 'Web') {
    return info.recognitionAvailable
      ? '环境：浏览器支持 Web Speech（若网络失败会自动切换录音转写）'
      : '环境：浏览器不支持 Web Speech，将自动使用录音转写';
  }
  const realCount = Array.isArray(info.realServices) ? info.realServices.length : 0;
  const parts = [`${info.brand || 'Android'} API ${info.sdkInt || '-'}`];
  parts.push(`语音服务 ${realCount} 个`);
  if (info.onDeviceAvailable) parts.push('支持端侧离线');
  if (info.hasIntentActivity) parts.push('支持系统弹窗');
  return `诊断：${parts.join(' · ')}`;
});

const tpTitle = computed(() => {
  if (tpField.value === 'start') return '选择开始时间';
  if (tpField.value === 'end') return '选择结束时间';
  return '选择截止时间';
});

const tpInitialValue = computed(() => {
  const item = items.value[tpIndex.value];
  if (!item) return '09:00';
  if (tpField.value === 'start') return item.startClock || '09:00';
  if (tpField.value === 'end') return item.endClock || '10:00';
  return item.deadlineClock || '18:00';
});

const dtrInitialValue = computed(() => {
  const item = items.value[dtrIndex.value];
  if (!item) {
    return {
      mode: 'day_time_range',
      startDate: todayStr,
      endDate: todayStr,
      startTime: '09:00',
      endTime: '10:00'
    };
  }
  const sd = item.startDate || todayStr;
  const ed = item.endDate || sd;
  return {
    mode: ed > sd ? 'multi_day_range' : 'day_time_range',
    startDate: sd,
    endDate: ed,
    startTime: item.startClock || '09:00',
    endTime: item.endClock || '10:00'
  };
});

function eventTypeIndexOf(val) {
  const idx = eventTypes.indexOf(val);
  return idx < 0 ? eventTypes.length - 1 : idx;
}

function formatItemTimeSummary(item) {
  const s = item.startDate
    ? `${item.startDate}${item.startClock ? ` ${item.startClock}` : ''}`
    : '';
  const e = item.endClock
    ? item.endDate && item.endDate !== item.startDate
      ? `${item.endDate} ${item.endClock}`
      : item.endClock
    : '';
  if (s && e) return `${s} ~ ${e}`;
  if (s) return s;
  if (item.deadlineDate) {
    return `截止 ${item.deadlineDate}${item.deadlineClock ? ` ${item.deadlineClock}` : ''}`;
  }
  return '未指定时间（可点编辑）';
}

function appendTranscript(segment) {
  const clean = String(segment || '').trim();
  if (!clean) return;
  const cur = text.value.trim();
  if (!cur) {
    text.value = clean;
  } else if (/[，,。；;！!？?\n]$/.test(cur)) {
    text.value = `${cur}${clean}`;
  } else {
    text.value = `${cur}，${clean}`;
  }
}

function buildVoiceCallbacks() {
  return {
    onStateChange: (state, label) => {
      voiceState.value = state;
      if (label !== undefined) voiceModeLabel.value = label;
      if (state === 'idle' && autoParseAfterStop) {
        autoParseAfterStop = false;
        if (text.value.trim()) {
          parse();
        }
      }
    },
    onPartial: (partial) => {
      liveTranscript.value = partial;
    },
    onFinal: (finalText) => {
      liveTranscript.value = finalText;
      if (voiceAppendMode) {
        appendTranscript(finalText);
      } else if (!text.value.trim()) {
        text.value = finalText;
      } else {
        appendTranscript(finalText);
      }
    },
    onVolume: (lvl) => {
      voiceVolume.value = Number(lvl || 0);
    },
    onError: (msg) => {
      voiceError.value = msg || '语音识别失败';
    }
  };
}

function refreshSpeechDiag() {
  speechDiag.value = getNativeSpeechInfo();
}

function toggleVoice() {
  if (voiceState.value === 'listening') {
    finishVoiceAndParse();
    return;
  }
  if (voiceState.value === 'processing') return;
  voicePanelVisible.value = true;
  refreshSpeechDiag();
  startVoiceCapture(Boolean(text.value.trim()));
}

function startVoiceCapture(append = false) {
  voicePanelVisible.value = true;
  voiceAppendMode = append;
  autoParseAfterStop = false;
  voiceError.value = '';
  liveTranscript.value = '';
  refreshSpeechDiag();
  startVoiceSession(buildVoiceCallbacks());
}

function openRecordAsrModal() {
  if (voiceState.value === 'processing') {
    uni.showToast({ title: '正在转写中，请稍候', icon: 'none' });
    return;
  }
  if (voiceState.value === 'listening') {
    stopVoiceSession(true);
    voiceState.value = 'idle';
    voiceVolume.value = 0;
  }
  recordModalVisible.value = true;
}

function closeRecordAsrModal() {
  recordModalVisible.value = false;
}

function chooseLiveRecord() {
  recordModalVisible.value = false;
  voicePanelVisible.value = true;
  voiceAppendMode = Boolean(text.value.trim());
  autoParseAfterStop = false;
  voiceError.value = '';
  liveTranscript.value = '';
  refreshSpeechDiag();
  startAudioRecordSession(buildVoiceCallbacks());
}

async function chooseUploadAudio() {
  recordModalVisible.value = false;
  voicePanelVisible.value = true;
  voiceAppendMode = Boolean(text.value.trim());
  autoParseAfterStop = false;
  voiceError.value = '';
  liveTranscript.value = '';
  refreshSpeechDiag();
  try {
    const picked = await pickAudioFile();
    if (!picked) return;
    const ok = await transcribeAudioFile(picked, buildVoiceCallbacks());
    if (ok) {
      uni.showToast({ title: '音频转写完成', icon: 'success' });
    }
  } catch (e) {
    voiceError.value = (e && e.message) || '音频文件选择失败';
  }
}

function finishVoiceAndParse() {
  autoParseAfterStop = true;
  stopVoiceSession(false);
}

function appendNextVoice() {
  if (voiceState.value === 'listening') {
    if (liveTranscript.value.trim()) {
      appendTranscript(liveTranscript.value);
      liveTranscript.value = '';
    }
    stopVoiceSession(true);
  }
  setTimeout(() => {
    startVoiceCapture(true);
  }, 180);
}

function useSystemVoice() {
  voicePanelVisible.value = true;
  voiceAppendMode = Boolean(text.value.trim());
  autoParseAfterStop = false;
  voiceError.value = '';
  liveTranscript.value = '';
  refreshSpeechDiag();
  startSystemSpeechIntent({
    onStateChange: (state, label) => {
      voiceState.value = state;
      if (label !== undefined) voiceModeLabel.value = label;
    },
    onPartial: (p) => {
      liveTranscript.value = p;
    },
    onFinal: (finalText) => {
      liveTranscript.value = finalText;
      appendTranscript(finalText);
      uni.showToast({ title: '已转写，可继续说或点解析', icon: 'none' });
    },
    onVolume: (lvl) => {
      voiceVolume.value = Number(lvl || 0);
    },
    onError: (msg) => {
      voiceError.value = msg || '系统语音识别失败';
    }
  });
}

function focusKeyboardVoice() {
  areaFocus.value = false;
  setTimeout(() => {
    areaFocus.value = true;
  }, 60);
  uni.showToast({
    title: '请点击手机键盘上的麦克风图标语音输入',
    icon: 'none',
    duration: 2800
  });
}

function cancelVoicePanel() {
  autoParseAfterStop = false;
  stopVoiceSession(true);
  voiceState.value = 'idle';
  voiceVolume.value = 0;
  voicePanelVisible.value = false;
}

function goVoiceSettings() {
  openNativeVoiceSettings();
}

function simulate() {
  useNotification().simulate();
}

function handleNotice(notice) {
  appendTranscript(`${notice.title}：${notice.content}`);
}

function onItemStartDateChange(item, newDate) {
  const prevStart = item.startDate;
  item.startDate = newDate;
  if (!item.endDate || item.endDate === prevStart || item.endDate < newDate) {
    item.endDate = newDate;
  }
}

function openTimePicker(idx, field) {
  tpIndex.value = idx;
  tpField.value = field;
  tpVisible.value = true;
}

function onTimePickerConfirm(val) {
  const item = items.value[tpIndex.value];
  if (!item) return;
  if (tpField.value === 'start') {
    if (!item.startDate) item.startDate = todayStr;
    item.startClock = val;
  } else if (tpField.value === 'end') {
    if (!item.endDate) item.endDate = item.startDate || todayStr;
    item.endClock = val;
  } else {
    if (!item.deadlineDate) item.deadlineDate = item.startDate || todayStr;
    item.deadlineClock = val;
  }
}

function openRangeModal(idx) {
  dtrIndex.value = idx;
  dtrVisible.value = true;
}

function onRangeModalConfirm(payload) {
  const item = items.value[dtrIndex.value];
  if (!item) return;
  item.startDate = payload.startDate;
  item.endDate = payload.endDate;
  item.startClock = payload.startTime;
  item.endClock = payload.endTime;
}

function toggleSelectAll() {
  const next = !allSelected.value;
  items.value.forEach((i) => {
    i.selected = next;
  });
}

function addEmptyItem() {
  items.value.push({
    selected: true,
    expanded: true,
    title: '',
    description: '',
    location: '',
    tag: '生活',
    eventType: '其他',
    confidence: 2,
    score: '',
    startDate: todayStr,
    startClock: '09:00',
    endDate: todayStr,
    endClock: '10:00',
    deadlineDate: '',
    deadlineClock: ''
  });
}

function removeItem(idx) {
  items.value.splice(idx, 1);
}

function buildDateTime(date, clock) {
  if (!date) return null;
  return `${date}T${clock && clock.length === 5 ? `${clock}:00` : '00:00:00'}`;
}

function shiftMinutes(value, minutes) {
  const d = new Date(value);
  d.setMinutes(d.getMinutes() + minutes);
  const pad = (n) => (n < 10 ? `0${n}` : `${n}`);
  return `${formatDate(d)}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`;
}

async function parse() {
  if (!text.value.trim()) {
    uni.showToast({ title: '请先语音录入或输入文本', icon: 'none' });
    return;
  }
  parsing.value = true;
  try {
    items.value = await parseMultipleSchedules(text.value);
    if (items.value.length === 0) {
      uni.showToast({ title: '未识别到有效日程，请补充时间或标题', icon: 'none' });
    } else if (items.value.length > 1) {
      uni.showToast({ title: `已拆分为 ${items.value.length} 条日程`, icon: 'none' });
    }
  } finally {
    parsing.value = false;
  }
}

function buildTodoPayload(item) {
  const startTime = buildDateTime(item.startDate, item.startClock);
  const deadline =
    buildDateTime(item.deadlineDate, item.deadlineClock) ||
    (item.endClock ? buildDateTime(item.endDate || item.startDate, item.endClock) : null);
  return {
    title: item.title.trim(),
    description: item.description || text.value,
    location: item.location,
    tag: item.tag,
    startTime,
    deadline,
    confidence: item.confidence || 2,
    source: 3
  };
}

function buildSchedulePayload(item) {
  const start = buildDateTime(item.startDate, item.startClock);
  const end = buildDateTime(item.endDate || item.startDate, item.endClock);
  const deadline = buildDateTime(item.deadlineDate, item.deadlineClock);
  if (!start && !deadline) return null;
  const startTime = start || shiftMinutes(deadline, -60);
  let endTime = end && item.endClock ? end : deadline && deadline > startTime ? deadline : shiftMinutes(startTime, 60);
  if (endTime <= startTime) {
    endTime = shiftMinutes(startTime, 60);
  }
  return {
    title: item.title.trim(),
    location: item.location,
    startTime,
    endTime,
    hardConstraint: 0,
    source: 2
  };
}

async function confirmBatch(target) {
  const selected = items.value.filter((i) => i.selected);
  if (selected.length === 0) {
    uni.showToast({ title: '请至少勾选一条日程', icon: 'none' });
    return;
  }
  for (let i = 0; i < selected.length; i += 1) {
    if (!selected[i].title || !selected[i].title.trim()) {
      selected[i].expanded = true;
      uni.showToast({ title: '请先补全选中日程的标题', icon: 'none' });
      return;
    }
  }

  const needSchedule = target === 'schedule' || target === 'both';
  const needTodo = target === 'todo' || target === 'both';

  let schedulePayloads = [];
  if (needSchedule) {
    schedulePayloads = selected.map(buildSchedulePayload).filter(Boolean);
    if (schedulePayloads.length === 0) {
      uni.showToast({ title: '请至少为一条选中日程填写日期时间', icon: 'none' });
      return;
    }
  }

  let todoOk = 0;
  let scheduleMsg = '';
  if (needTodo) {
    for (let i = 0; i < selected.length; i += 1) {
      await todoApi.create(buildTodoPayload(selected[i]));
      todoOk += 1;
    }
  }

  if (needSchedule) {
    const res = await scheduleApi.batchImport(schedulePayloads);
    const imported = (res && res.imported) !== undefined ? res.imported : schedulePayloads.length;
    const duplicated = (res && res.duplicated) || 0;
    scheduleMsg = duplicated > 0 ? `行程 ${imported} 条（跳过重复 ${duplicated} 条）` : `行程 ${imported} 条`;
    const dates = schedulePayloads.map((p) => p.startTime.slice(0, 10)).sort();
    if (dates[0]) {
      uni.setStorageSync('schedule_focus_date', dates[0]);
    }
  }

  const toast =
    target === 'both'
      ? `已导入待办 ${todoOk} 条，${scheduleMsg}`
      : target === 'schedule'
        ? `已导入${scheduleMsg}`
        : `已加入待办 ${todoOk} 条`;
  uni.showToast({ title: toast, icon: 'none', duration: 2400 });

  items.value = [];
  text.value = '';
  setTimeout(() => {
    uni.switchTab({
      url: target === 'schedule' ? '/pages/schedule/index' : '/pages/todo/list'
    });
  }, 800);
}

onLoad((options) => {
  const notification = useNotification();
  notification.start(handleNotice);
  uni.$on('notification', handleNotice);
  if (options && options.autoVoice === '1') {
    setTimeout(() => {
      startVoiceCapture(false);
    }, 260);
  }
});

onUnload(() => {
  stopVoiceSession(true);
  useNotification().off(handleNotice);
  uni.$off('notification', handleNotice);
});
</script>

<style scoped>
.parse-area {
  height: 210rpx;
}
.voice-active-btn {
  border-color: #dc2626 !important;
  box-shadow: 4px 4px 0 #dc2626 !important;
}
.voice-panel {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  box-shadow: 6px 6px 0 #000;
  padding: 20rpx;
}
.voice-top {
  display: flex;
  align-items: center;
  gap: 18rpx;
}
.mic-orb {
  width: 86rpx;
  height: 86rpx;
  border-radius: 0;
  background: #000;
  border: 2px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.mic-orb.pulsing {
  background: #dc2626;
  border-color: #000;
  box-shadow: 4px 4px 0 #000;
}
.voice-info {
  flex: 1;
  min-width: 0;
}
.voice-status {
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 800;
  color: #000;
}
.wave-row {
  display: flex;
  align-items: center;
  gap: 8rpx;
  height: 58rpx;
  margin-top: 6rpx;
}
.wave-bar {
  width: 10rpx;
  border-radius: 0;
  background: #000;
  transition: height 0.14s ease;
}
.wave-bar.active {
  background: #dc2626;
}
.voice-preview {
  margin-top: 14rpx;
  background: #f5f6f8;
  border: 2px solid #000;
  border-radius: 0;
  padding: 14rpx 18rpx;
  min-height: 70rpx;
}
.voice-live-text {
  font-size: 27rpx;
  color: #000;
  font-weight: 600;
  line-height: 1.5;
}
.voice-error-box {
  margin-top: 10rpx;
  background: #fef2f2;
  border: 2px solid #dc2626;
  border-radius: 0;
  padding: 12rpx 14rpx;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
}
.voice-error-text {
  flex: 1;
  min-width: 0;
  font-size: 23rpx;
  color: #dc2626;
  font-weight: 600;
  line-height: 1.4;
}
.voice-setting-link {
  flex-shrink: 0;
  font-size: 22rpx;
  font-weight: 700;
  color: #000;
  background: #ffffff;
  border: 1.5px solid #000;
  padding: 6rpx 14rpx;
  border-radius: 0;
}
.voice-diag {
  margin-top: 10rpx;
  font-size: 21rpx;
  color: #4b5563;
  font-family: var(--font-display);
}
.voice-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 14rpx;
}
.vbtn {
  padding: 10rpx 18rpx;
  border-radius: 0;
  border: 2px solid #000;
  font-family: var(--font-display);
  font-size: 23rpx;
  font-weight: 700;
}
.vbtn-primary {
  background: #000;
  color: #ffffff;
  box-shadow: 3px 3px 0 rgba(0, 0, 0, 0.25);
}
.vbtn-soft {
  background: #f5f6f8;
  color: #000;
}
.vbtn-ghost {
  background: #ffffff;
  color: #000;
}
.vbtn-cancel {
  background: #ffffff;
  color: #4b5563;
  border-color: #6b7280;
}
.summary-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10rpx 6rpx 14rpx;
}
.summary-left {
  display: flex;
  align-items: baseline;
  gap: 12rpx;
}
.summary-title {
  font-family: var(--font-display);
  font-size: 29rpx;
  font-weight: 800;
  color: #000;
}
.summary-ops {
  display: flex;
  gap: 22rpx;
}
.op-link {
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 700;
  color: #000;
  text-decoration: underline;
}
.danger-link {
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 700;
  color: #dc2626;
}
.item-card {
  padding: 20rpx 22rpx;
  margin-bottom: 18rpx;
}
.item-card.unselected {
  opacity: 0.58;
}
.item-head {
  display: flex;
  align-items: flex-start;
  gap: 14rpx;
}
.item-check-wrap {
  padding-top: 2rpx;
  flex-shrink: 0;
}
.item-main {
  flex: 1;
  min-width: 0;
}
.item-title-row {
  display: flex;
  align-items: center;
  gap: 10rpx;
  flex-wrap: wrap;
}
.item-title {
  font-size: 29rpx;
  font-weight: 800;
  color: #000;
}
.item-meta {
  margin-top: 6rpx;
  font-size: 23rpx;
  color: #4b5563;
}
.item-toggle {
  font-family: var(--font-display);
  font-size: 23rpx;
  color: #000;
  font-weight: 700;
  flex-shrink: 0;
  margin-top: 4rpx;
}
.item-editor {
  margin-top: 18rpx;
  padding-top: 18rpx;
  border-top: 2px solid #000;
}
.mb-xs {
  margin-bottom: 10rpx;
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
}
.chip {
  padding: 12rpx 28rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #111827;
  font-size: 24rpx;
  font-weight: 600;
}
.chip.active {
  background: #000;
  border: 2px solid #000;
  color: #ffffff;
  font-weight: 700;
}
.batch-actions {
  margin-top: 8rpx;
  padding-bottom: 30rpx;
}
.save-btn {
  margin-top: 16rpx;
}
.record-modal-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.55);
  z-index: 1200;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 36rpx;
}
.record-modal-box {
  width: 100%;
  max-width: 640rpx;
  background: #ffffff;
  border: 3px solid #000000;
  border-radius: 0;
  box-shadow: 8px 8px 0 #000000;
  padding: 28rpx;
  box-sizing: border-box;
}
.record-modal-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
  padding-bottom: 18rpx;
  border-bottom: 2px solid #000000;
}
.record-modal-title {
  font-family: var(--font-display);
  font-size: 32rpx;
  font-weight: 800;
  color: #000000;
}
.record-modal-sub {
  margin-top: 6rpx;
  font-size: 22rpx;
  color: #4b5563;
  line-height: 1.45;
}
.record-modal-close {
  width: 52rpx;
  height: 52rpx;
  border: 2px solid #000000;
  background: #ffffff;
  color: #000000;
  font-family: var(--font-display);
  font-size: 34rpx;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.record-modal-options {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
  margin-top: 22rpx;
}
.record-opt-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  padding: 22rpx 20rpx;
  background: #ffffff;
  color: #000000;
  border: 2.5px solid #000000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000000;
}
.record-opt-card.dark {
  background: #000000;
  color: #ffffff;
}
.record-opt-main {
  flex: 1;
  min-width: 0;
}
.record-opt-title {
  font-family: var(--font-display);
  font-size: 28rpx;
  font-weight: 800;
}
.record-opt-desc {
  margin-top: 6rpx;
  font-size: 22rpx;
  opacity: 0.78;
  line-height: 1.4;
}
.record-opt-badge {
  flex-shrink: 0;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 800;
  padding: 8rpx 14rpx;
  border: 2px solid currentColor;
  white-space: nowrap;
}
.record-modal-cancel {
  margin-top: 22rpx;
  padding: 16rpx 0;
  text-align: center;
  background: #ffffff;
  color: #000000;
  border: 2px solid #000000;
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 700;
}
</style>

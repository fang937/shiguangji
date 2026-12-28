<template>
  <view class="page">
    <view class="card">
      <view class="field">
        <text class="label">行程标题 *</text>
        <input
          v-model="form.title"
          class="input"
          placeholder="例如：项目组周会"
          maxlength="60"
        />
      </view>

      <view class="field">
        <text class="label">地点</text>
        <input
          v-model="form.location"
          class="input"
          placeholder="例如：行政楼 302"
        />
      </view>

      <view class="field">
        <view class="row-between" style="margin-bottom: 10rpx">
          <text class="label" style="margin-bottom: 0">开始时间 *</text>
          <view class="range-chip" @click="rangeModalVisible = true">
            <view class="li-icon li-sm li-calendar-black"></view>
            <text>日历快选时段</text>
          </view>
        </view>
        <view class="row gap">
          <picker
            mode="date"
            :value="dateValue"
            class="flex-1"
            @change="(e) => onStartDateChange(e.detail.value)"
          >
            <view class="picker">{{ dateValue }}</view>
          </picker>
          <view class="picker flex-1" @click="openTime('start')">
            {{ startClock }}
          </view>
        </view>
      </view>

      <view class="field">
        <text class="label">结束时间 *（可跨天）</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="endDateValue"
            class="flex-1"
            @change="(e) => onEndDateChange(e.detail.value)"
          >
            <view class="picker">{{ endDateValue }}</view>
          </picker>
          <view class="picker flex-1" @click="openTime('end')">
            {{ endClock }}
          </view>
        </view>
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">硬约束（不可被 AI 调整）</view>
          <view class="muted">固定课程、会议等，排程时会被锁死</view>
        </view>
        <CubicSwitch
          :checked="form.hardConstraint === 1"
          @change="(v) => (form.hardConstraint = v ? 1 : 0)"
        />
      </view>

      <view class="field">
        <text class="label">提前提醒</text>
        <picker
          :range="remindOptions"
          :value="remindIndex"
          @change="onRemindChange"
        >
          <view class="picker">{{ remindLabel }}</view>
        </picker>
        <view class="muted mt-s"
          >开启「按通勤」后，路程多少分钟就提前多少分钟提醒出发</view
        >
      </view>

      <view class="field">
        <text class="label">地点坐标（可选，用于通勤预估）</text>
        <view class="row gap">
          <input
            v-model="form.longitude"
            class="input flex-1"
            placeholder="经度 118.09"
          />
          <input
            v-model="form.latitude"
            class="input flex-1"
            placeholder="纬度 24.61"
          />
        </view>
        <view class="btn-17 mt-s" @click="calcCommute">
          <view class="text-container">
            <text class="text">按当前位置计算通勤提前量</text>
          </view>
        </view>
      </view>

      <view class="field">
        <text class="label">备注</text>
        <textarea
          v-model="form.remark"
          class="textarea remark-area"
          placeholder="非敏感备注会同步到云端"
          maxlength="300"
        />
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">敏感备注仅存本机</view>
          <view class="muted">开启后备注不上传云端，仅保存在本机</view>
        </view>
        <CubicSwitch
          :checked="form.remarkLocalOnly === 1"
          @change="onLocalOnlyChange"
        />
      </view>

      <view class="btn-17" @click="save">
        <view class="text-container">
          <text class="text">{{ id ? '保存修改' : '创建行程' }}</text>
        </view>
      </view>
      <view v-if="id" class="btn-17 danger-btn" @click="remove">
        <view class="text-container">
          <text class="text">删除行程</text>
        </view>
      </view>
    </view>

    <TimePickerModal
      v-model:visible="pickerVisible"
      :value="pickerField === 'start' ? startClock : endClock"
      :title="pickerField === 'start' ? '行程开始时间' : '行程结束时间'"
      :presets="['09:00', '10:00', '14:00', '16:00', '19:00']"
      @confirm="onTimeConfirm"
    />

    <DateTimeRangeModal
      v-model:visible="rangeModalVisible"
      title="选择行程时间段"
      :modes="['day_time_range', 'multi_day_range']"
      preset-type="schedule"
      :value="{
        mode: endDateValue > dateValue ? 'multi_day_range' : 'day_time_range',
        startDate: dateValue,
        endDate: endDateValue,
        startTime: startClock,
        endTime: endClock
      }"
      @confirm="onRangeConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import DateTimeRangeModal from '@/components/DateTimeRangeModal.vue';
import TimePickerModal from '@/components/TimePickerModal.vue';
import CubicSwitch from '@/components/CubicSwitch.vue';
import { scheduleApi } from '@/api/schedule';
import { getLocalRemark, saveLocalRemark } from '@/services/localdb';
import { today } from '@/utils/format';

const id = ref(null);
const dateValue = ref(today());
const endDateValue = ref(today());
const endDateCustomized = ref(false);
const startClock = ref('09:00');
const endClock = ref('10:00');
const pickerVisible = ref(false);
const pickerField = ref('start');
const rangeModalVisible = ref(false);

const form = ref({
  title: '',
  location: '',
  longitude: '',
  latitude: '',
  hardConstraint: 0,
  remark: '',
  remarkLocalOnly: 0,
  remindOffsetMinutes: 15
});

const remindOptions = [
  '不提醒',
  '提前 5 分钟',
  '提前 15 分钟',
  '提前 30 分钟',
  '提前 60 分钟',
  '按通勤时间'
];
const remindValues = [0, 5, 15, 30, 60];
const remindIndex = computed(() => {
  const idx = remindValues.indexOf(form.value.remindOffsetMinutes);
  return idx < 0 ? remindValues.indexOf(15) : idx;
});

const customOffset = ref(false);
const remindLabel = computed(() => {
  if (
    customOffset.value ||
    remindValues.indexOf(form.value.remindOffsetMinutes) < 0
  ) {
    return `按通勤：提前 ${form.value.remindOffsetMinutes} 分钟`;
  }
  return remindOptions[remindIndex.value];
});

function onStartDateChange(val) {
  dateValue.value = val;
  if (!endDateCustomized.value || endDateValue.value < val) {
    endDateValue.value = val;
  }
}

function onEndDateChange(val) {
  endDateValue.value = val;
  endDateCustomized.value = val !== dateValue.value;
}

function onRangeConfirm(payload) {
  dateValue.value = payload.startDate;
  endDateValue.value = payload.endDate;
  endDateCustomized.value = payload.endDate !== payload.startDate;
  startClock.value = payload.startTime;
  endClock.value = payload.endTime;
}

function openTime(field) {
  pickerField.value = field;
  pickerVisible.value = true;
}

function onTimeConfirm(val) {
  if (pickerField.value === 'start') {
    startClock.value = val;
  } else {
    endClock.value = val;
  }
}

function onRemindChange(e) {
  const index = Number(e.detail.value);
  if (index === remindOptions.length - 1) {
    calcCommute();
    return;
  }
  customOffset.value = false;
  form.value.remindOffsetMinutes = remindValues[index];
}

function calcCommute() {
  if (!id.value) {
    uni.showToast({ title: '请先保存行程，再计算通勤提前量', icon: 'none' });
    return;
  }
  uni.getLocation({
    type: 'gcj02',
    success: async (res) => {
      try {
        const data = await scheduleApi.commuteSuggestion(
          id.value,
          res.longitude,
          res.latitude
        );
        form.value.remindOffsetMinutes = data.suggestOffsetMinutes;
        customOffset.value = true;
        uni.showToast({
          title: `已按直线距离估算：提前 ${data.suggestOffsetMinutes} 分钟`,
          icon: 'none',
          duration: 2500
        });
      } catch (e) {
        uni.showToast({ title: '通勤计算失败，请手动选择', icon: 'none' });
      }
    },
    fail: () => {
      uni.showToast({ title: '定位失败，请手动选择提前时间', icon: 'none' });
    }
  });
}

function onLocalOnlyChange(value) {
  form.value.remarkLocalOnly = value ? 1 : 0;
}

function buildDateTime(date, clock) {
  return `${date}T${clock.length === 5 ? `${clock}:00` : clock}`;
}

async function loadDetail(scheduleId) {
  const data = await scheduleApi.get(scheduleId);
  form.value = {
    title: data.title,
    location: data.location,
    longitude:
      data.longitude === null || data.longitude === undefined
        ? ''
        : String(data.longitude),
    latitude:
      data.latitude === null || data.latitude === undefined
        ? ''
        : String(data.latitude),
    hardConstraint: data.hardConstraint || 0,
    remark: data.remark || '',
    remarkLocalOnly: data.remarkLocalOnly || 0,
    remindOffsetMinutes:
      data.remindOffsetMinutes === null || data.remindOffsetMinutes === undefined
        ? 15
        : data.remindOffsetMinutes
  };
  customOffset.value = remindValues.indexOf(form.value.remindOffsetMinutes) < 0;
  if (data.startTime) {
    dateValue.value = String(data.startTime).slice(0, 10);
    startClock.value = String(data.startTime).slice(11, 16);
  }
  if (data.endTime) {
    endDateValue.value = String(data.endTime).slice(0, 10);
    endClock.value = String(data.endTime).slice(11, 16);
    endDateCustomized.value = endDateValue.value !== dateValue.value;
  } else {
    endDateValue.value = dateValue.value;
  }
  if (data.remarkLocalOnly === 1) {
    const localRemark = await getLocalRemark(data.id);
    if (localRemark) form.value.remark = localRemark;
  }
}

async function findConflicts(startTime, endTime) {
  const list = await scheduleApi.list({
    startDate: dateValue.value,
    endDate: endDateValue.value
  });
  return (list || []).filter((item) => {
    if (id.value && Number(item.id) === Number(id.value)) return false;
    if (item.status === 3) return false;
    return item.startTime < endTime && startTime < item.endTime;
  });
}

async function remove() {
  const res = await uni.showModal({
    title: '删除行程',
    content: '确定删除该行程？删除后不可恢复'
  });
  if (!res.confirm) return;
  await scheduleApi.remove(id.value);
  uni.showToast({ title: '已删除', icon: 'none' });
  setTimeout(() => uni.navigateBack(), 600);
}

async function save() {
  if (!form.value.title.trim()) {
    uni.showToast({ title: '请填写标题', icon: 'none' });
    return;
  }
  const startTime = buildDateTime(dateValue.value, startClock.value);
  const endTime = buildDateTime(endDateValue.value, endClock.value);
  if (endTime <= startTime) {
    uni.showToast({ title: '结束时间必须晚于开始时间', icon: 'none' });
    return;
  }

  const conflicts = await findConflicts(startTime, endTime);
  if (conflicts.length > 0) {
    const names = conflicts
      .map(
        (item) =>
          `「${item.title}」时间（${String(item.startTime).slice(11, 16)}-${String(
            item.endTime
          ).slice(11, 16)}）`
      )
      .join('、');
    const res = await uni.showModal({
      title: '时间冲突',
      content: `与${names}冲突，是否仍然保存？`,
      confirmText: '仍然保存',
      cancelText: '取消'
    });
    if (!res.confirm) return;
  }

  const payload = {
    title: form.value.title,
    location: form.value.location,
    longitude: form.value.longitude ? Number(form.value.longitude) : null,
    latitude: form.value.latitude ? Number(form.value.latitude) : null,
    startTime,
    endTime,
    hardConstraint: form.value.hardConstraint,
    remark: form.value.remarkLocalOnly === 1 ? null : form.value.remark,
    remarkLocalOnly: form.value.remarkLocalOnly,
    remindOffsetMinutes: form.value.remindOffsetMinutes,
    source: 2
  };

  if (form.value.remarkLocalOnly === 1 && form.value.remark) {
    await saveLocalRemark(id.value || `new_${Date.now()}`, form.value.remark);
  }

  if (id.value) {
    await scheduleApi.update(id.value, payload);
    uni.showToast({ title: '已保存', icon: 'success' });
  } else {
    await scheduleApi.create(payload);
    uni.showToast({ title: '已创建', icon: 'success' });
  }
  uni.setStorageSync('schedule_focus_date', dateValue.value);
  setTimeout(() => uni.navigateBack(), 600);
}

onLoad((options) => {
  if (options && options.date) {
    dateValue.value = options.date;
    endDateValue.value = options.date;
  }
  if (options && options.id) {
    id.value = Number(options.id);
    loadDetail(id.value);
  }
});
</script>

<style scoped>
.range-chip {
  display: inline-flex;
  align-items: center;
  gap: 6rpx;
  padding: 6rpx 16rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  box-shadow: 2px 2px 0 #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 700;
}
.label-inline {
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 800;
  color: #000;
  margin-bottom: 4rpx;
  letter-spacing: 0.5rpx;
}
.remark-area {
  height: 150rpx;
}
.danger-btn {
  margin-top: 20rpx;
}
</style>

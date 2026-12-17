<template>
  <view class="page">
    <view class="card">
      <view class="field">
        <text class="label">标题 *</text>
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
        <text class="label">开始时间 *</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="dateValue"
            @change="(e) => (dateValue = e.detail.value)"
          >
            <view class="picker">{{ dateValue }}</view>
          </picker>
          <picker
            mode="time"
            :value="startClock"
            @change="(e) => (startClock = e.detail.value)"
          >
            <view class="picker">{{ startClock }}</view>
          </picker>
        </view>
      </view>

      <view class="field">
        <text class="label">结束时间 *</text>
        <view class="row gap">
          <picker
            mode="time"
            :value="endClock"
            @change="(e) => (endClock = e.detail.value)"
          >
            <view class="picker">{{ endClock }}</view>
          </picker>
        </view>
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">硬约束（不可被 AI 调整）</view>
          <view class="muted">固定课程、会议等，排程时会被锁死</view>
        </view>
        <switch
          :checked="form.hardConstraint === 1"
          color="#f2664c"
          @change="(e) => (form.hardConstraint = e.detail.value ? 1 : 0)"
        />
      </view>

      <view class="field">
        <text class="label">提前提醒</text>
        <picker
          :range="remindOptions"
          :value="remindIndex"
          @change="onRemindChange"
        >
          <view class="picker full">{{ remindLabel }}</view>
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
        <view class="btn-ghost mt-s" @click="resolveLocation"
          >按地点名称解析坐标</view
        >
        <view class="btn-ghost mt-s" @click="calcCommute"
          >按当前位置计算通勤提前量</view
        >
      </view>

      <view class="field">
        <text class="label">备注</text>
        <textarea
          v-model="form.remark"
          class="textarea"
          placeholder="非敏感备注会同步到云端"
          maxlength="300"
        />
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">敏感备注仅存本机</view>
          <view class="muted">开启后备注不上传云端，仅保存在本机</view>
        </view>
        <switch
          :checked="form.remarkLocalOnly === 1"
          color="#f2664c"
          @change="onLocalOnlyChange"
        />
      </view>

      <view class="btn-primary" @click="save">{{
        id ? '保存修改' : '创建行程'
      }}</view>
      <view v-if="id" class="btn-ghost danger-btn" @click="remove"
        >删除行程</view
      >
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import { mapApi } from '@/api/map';
import { getLocalRemark, saveLocalRemark } from '@/services/localdb';
import { today } from '@/utils/format';

const id = ref(null);
const dateValue = ref(today());
const startClock = ref('09:00');
const endClock = ref('10:00');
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

function onRemindChange(e) {
  const index = Number(e.detail.value);
  if (index === remindOptions.length - 1) {
    calcCommute();
    return;
  }
  customOffset.value = false;
  form.value.remindOffsetMinutes = remindValues[index];
}

/** 按当前位置到行程地点的通勤时长设置提前量 */
/** 通过高德地理编码把地点名称解析为经纬度（未配置 Key 时提示手动填写） */
async function resolveLocation() {
  const address = (form.value.location || '').trim();
  if (!address) {
    uni.showToast({ title: '请先填写地点名称', icon: 'none' });
    return;
  }
  try {
    const data = await mapApi.geocode(address);
    if (!data || data.longitude === null || data.longitude === undefined) {
      uni.showToast({
        title: '未配置高德 Key 或未匹配到地点，请手动填写',
        icon: 'none'
      });
      return;
    }
    form.value.longitude = String(data.longitude);
    form.value.latitude = String(data.latitude);
    uni.showToast({ title: '已解析坐标', icon: 'success' });
  } catch (e) {
    uni.showToast({ title: '地点解析失败，请手动填写', icon: 'none' });
  }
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
        const tip = data.fallback
          ? '未配置地图 Key，按直线距离估算'
          : '已按实际通勤时长设置';
        uni.showToast({
          title: `${tip}：提前 ${data.suggestOffsetMinutes} 分钟`,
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

function onLocalOnlyChange(e) {
  form.value.remarkLocalOnly = e.detail.value ? 1 : 0;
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
    endClock.value = String(data.endTime).slice(11, 16);
  }
  // 敏感备注仅存本机，进入编辑时从本地库回填
  if (data.remarkLocalOnly === 1) {
    const localRemark = await getLocalRemark(data.id);
    if (localRemark) form.value.remark = localRemark;
  }
}

/** 保存前检查与当天已有行程是否时间冲突 */
async function findConflicts(startTime, endTime) {
  const list = await scheduleApi.list({
    startDate: dateValue.value,
    endDate: dateValue.value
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
  const endTime = buildDateTime(dateValue.value, endClock.value);
  if (endTime <= startTime) {
    uni.showToast({ title: '结束时间必须晚于开始时间', icon: 'none' });
    return;
  }

  const conflicts = await findConflicts(startTime, endTime);
  if (conflicts.length > 0) {
    // 冲突出现在弹窗里要能看清对方行程的起止时间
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
  // 返回行程页时定位到当前编辑的日期，确保新建/修改后的行程可见
  uni.setStorageSync('schedule_focus_date', dateValue.value);
  setTimeout(() => uni.navigateBack(), 600);
}

onLoad((options) => {
  if (options && options.date) dateValue.value = options.date;
  if (options && options.id) {
    id.value = Number(options.id);
    loadDetail(id.value);
  }
});
</script>

<style scoped>
.field {
  margin-bottom: 28rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #7a7168;
  margin-bottom: 12rpx;
}
.label-inline {
  font-size: 28rpx;
  margin-bottom: 6rpx;
}
.input {
  height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
}
.textarea {
  width: 100%;
  height: 160rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 18rpx 22rpx;
  font-size: 28rpx;
  box-sizing: border-box;
}
.row.gap {
  gap: 16rpx;
}
.flex-1 {
  flex: 1;
}
.mt-s {
  margin-top: 12rpx;
}
.picker {
  min-width: 220rpx;
  height: 84rpx;
  line-height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
  text-align: center;
}
.picker.full {
  width: 100%;
  box-sizing: border-box;
}
.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
}
.danger-btn {
  margin-top: 20rpx;
  color: #d9483b;
}
</style>

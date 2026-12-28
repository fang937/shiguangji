<template>
  <view class="page">
    <view class="card">
      <view class="title">查看好友忙闲</view>
      <view class="row gap mt">
        <input
          v-model="userId"
          class="input flex-1"
          type="number"
          placeholder="好友用户 ID"
        />
        <picker
          mode="date"
          :value="date"
          @change="(e) => (date = e.detail.value)"
        >
          <view class="picker date-picker">{{ date }}</view>
        </picker>
      </view>
      <view class="row gap mt">
        <view class="btn-17 flex-1" @click="loadBusy">
          <view class="text-container"><text class="text">查看忙闲</text></view>
        </view>
        <view class="btn-17 flex-1" @click="loadDetail">
          <view class="text-container">
            <text class="text">查看完整行程</text>
          </view>
        </view>
      </view>
      <view class="muted mt-s"
        >完整行程需对方授予“授权 2”，否则只能查看忙闲</view
      >
    </view>

    <view v-if="maskedHint" class="card hint">{{ maskedHint }}</view>

    <view v-if="slots.length === 0" class="card empty"
      >当天没有可查看的记录</view
    >

    <view v-for="(slot, index) in slots" :key="index" class="card slot-card">
      <view class="row-between">
        <view class="time-block">
          <text class="time">{{ formatClock(slot.startTime) }}</text>
          <text class="time-sub">{{ formatClock(slot.endTime) }}</text>
        </view>
        <view class="slot-main">
          <view v-if="slot.masked" class="busy-block"
            >忙碌（该时段已有安排）</view
          >
          <template v-else>
            <view class="slot-title">{{ slot.title }}</view>
            <view class="sub">{{ slot.location || '未填写地点' }}</view>
          </template>
          <view v-if="!slot.masked && slot.remark" class="remark"
            >备注：{{ slot.remark }}</view
          >
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { grantApi } from '@/api/grant';
import { formatClock, today } from '@/utils/format';

const userId = ref('');
const date = ref(today());
const slots = ref([]);
const maskedHint = ref('');

async function loadBusy() {
  if (!userId.value) {
    uni.showToast({ title: '请输入好友 ID', icon: 'none' });
    return;
  }
  maskedHint.value = '';
  const res = await grantApi.busy(Number(userId.value), date.value);
  slots.value = (res || []).map((slot) => ({
    startTime: slot.startTime,
    endTime: slot.endTime,
    masked: true
  }));
}

async function loadDetail() {
  if (!userId.value) {
    uni.showToast({ title: '请输入好友 ID', icon: 'none' });
    return;
  }
  try {
    const res = await grantApi.schedules(Number(userId.value), date.value);
    slots.value = res || [];
    maskedHint.value = '';
  } catch (e) {
    maskedHint.value = '对方仅开放忙闲时间（授权 1），无法查看行程详情';
  }
}

onLoad((options) => {
  if (options && options.userId) userId.value = String(options.userId);
});
</script>

<style scoped>
.date-picker {
  min-width: 210rpx;
}
.hint {
  background: #ffffff;
  border-color: #000;
  box-shadow: 6px 6px 0 #4a90e2;
  color: #111827;
  font-size: 26rpx;
}
.slot-card {
  padding: 24rpx 28rpx;
}
.time-block {
  width: 100rpx;
  display: flex;
  flex-direction: column;
}
.time {
  font-family: var(--font-display);
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
}
.time-sub {
  font-size: 22rpx;
  color: #4b5563;
}
.slot-main {
  flex: 1;
  margin-left: 20rpx;
}
.slot-title {
  font-size: 30rpx;
  font-weight: 700;
  color: #000;
}
.busy-block {
  background: #000;
  color: #ffffff;
  border-radius: 0;
  padding: 18rpx;
  font-size: 26rpx;
  font-weight: 600;
  text-align: center;
}
.remark {
  margin-top: 12rpx;
  font-size: 24rpx;
  color: #4b5563;
}
</style>

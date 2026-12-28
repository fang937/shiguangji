<template>
  <view v-if="visible" class="tp-mask" @click="close">
    <view class="tp-panel" @click.stop>
      <view class="tp-head">
        <text class="tp-cancel" @click="close">取消</text>
        <text class="tp-title">{{ title || '选择时间' }}</text>
        <text class="tp-confirm" @click="confirm">确定</text>
      </view>

      <view class="tp-preview">
        <text class="tp-clock">{{ selectedHour }}:{{ selectedMinute }}</text>
      </view>

      <view v-if="presets && presets.length" class="tp-presets">
        <view
          v-for="p in presets"
          :key="p"
          class="tp-preset"
          :class="{ active: `${selectedHour}:${selectedMinute}` === p }"
          @click="applyPreset(p)"
        >
          {{ p }}
        </view>
      </view>

      <view class="tp-columns">
        <view class="tp-col">
          <view class="tp-col-label">小时</view>
          <scroll-view scroll-y class="tp-scroll">
            <view
              v-for="h in hours"
              :key="h"
              class="tp-option"
              :class="{ active: selectedHour === h }"
              @click="selectedHour = h"
            >
              {{ h }} 时
            </view>
          </scroll-view>
        </view>
        <view class="tp-col">
          <view class="tp-col-label">分钟</view>
          <scroll-view scroll-y class="tp-scroll">
            <view
              v-for="m in minutes"
              :key="m"
              class="tp-option"
              :class="{ active: selectedMinute === m }"
              @click="selectedMinute = m"
            >
              {{ m }} 分
            </view>
          </scroll-view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref, watch } from 'vue';

const props = defineProps({
  visible: { type: Boolean, default: false },
  value: { type: String, default: '09:00' },
  title: { type: String, default: '选择时间' },
  presets: { type: Array, default: () => [] }
});

const emit = defineEmits(['update:visible', 'confirm']);

const hours = Array.from({ length: 24 }, (_, i) => String(i).padStart(2, '0'));
const minutes = Array.from({ length: 60 }, (_, i) => String(i).padStart(2, '0'));

const selectedHour = ref('09');
const selectedMinute = ref('00');

watch(
  () => [props.visible, props.value],
  ([open, val]) => {
    if (!open) return;
    const str = String(val || '09:00');
    const parts = str.split(':');
    selectedHour.value = hours.includes(parts[0]) ? parts[0] : '09';
    selectedMinute.value = minutes.includes(parts[1]) ? parts[1] : '00';
  },
  { immediate: true }
);

function applyPreset(p) {
  const [h, m] = String(p).split(':');
  if (hours.includes(h)) selectedHour.value = h;
  if (minutes.includes(m)) selectedMinute.value = m;
}

function close() {
  emit('update:visible', false);
}

function confirm() {
  emit('confirm', `${selectedHour.value}:${selectedMinute.value}`);
  emit('update:visible', false);
}
</script>

<style scoped>
.tp-mask {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1350;
  padding: 32rpx;
}
.tp-panel {
  width: 620rpx;
  max-width: 400px;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  overflow: hidden;
  box-shadow: 8px 8px 0 #000;
}
.tp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 26rpx 32rpx;
  border-bottom: 1px solid #000;
}
.tp-title {
  font-family: var(--font-display);
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
}
.tp-cancel {
  font-size: 28rpx;
  color: #4b5563;
  padding: 6rpx 8rpx;
}
.tp-confirm {
  font-size: 28rpx;
  font-weight: 700;
  color: #000;
  padding: 6rpx 8rpx;
}
.tp-preview {
  padding: 20rpx 32rpx 12rpx;
  text-align: center;
}
.tp-clock {
  font-size: 52rpx;
  font-weight: 700;
  color: #111827;
  letter-spacing: 4rpx;
  font-variant-numeric: tabular-nums;
}
.tp-presets {
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 12rpx;
  padding: 4rpx 28rpx 20rpx;
}
.tp-preset {
  padding: 8rpx 22rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  background: #ffffff;
  color: #4b5563;
  font-size: 24rpx;
}
.tp-preset.active {
  background: #000;
  color: #ffffff;
  font-weight: 700;
}
.tp-columns {
  display: flex;
  padding: 0 24rpx 28rpx;
  gap: 16rpx;
}
.tp-col {
  flex: 1;
  background: #ffffff;
  border: 1.5px solid #000;
  border-radius: 0;
  padding: 14rpx 10rpx;
}
.tp-col-label {
  text-align: center;
  font-size: 22rpx;
  color: #9aa1ab;
  margin-bottom: 10rpx;
}
.tp-scroll {
  height: 360rpx;
}
.tp-option {
  height: 68rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28rpx;
  color: #374151;
  border-radius: 12rpx;
  margin-bottom: 6rpx;
}
.tp-option.active {
  background: #000;
  color: #ffffff;
  font-weight: 700;
}
</style>

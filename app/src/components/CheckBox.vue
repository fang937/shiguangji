<template>
  <view class="ckb" :style="{ '--checkbox-size': size }">
    <view class="ckb-mark" :class="{ checked: !!checked }">
      <svg viewBox="0 0 24 24">
        <g
          fill="none"
          stroke="currentColor"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <rect
            x="1.5"
            y="1.5"
            width="21"
            height="21"
            rx="5"
            ry="5"
            stroke-width="3"
          />
          <polyline points="7 10 12 16 22 2" stroke-width="4" />
        </g>
      </svg>
      <text v-if="label" class="ckb-text">{{ label }}</text>
    </view>
  </view>
</template>

<script setup>
defineProps({
  checked: { type: Boolean, default: false },
  size: { type: String, default: '22px' },
  label: { type: String, default: '' }
});
</script>

<style scoped>
.ckb {
  --checkbox-size: 22px;
  display: inline-block;
  position: relative;
}
.ckb-mark {
  display: flex;
  align-items: center;
  gap: calc(var(--checkbox-size) / 2.5);
  opacity: 0.7;
  transition: opacity 150ms ease;
}
.ckb-mark:hover {
  opacity: 0.85;
}
.ckb-mark.checked {
  opacity: 1;
}
.ckb-mark svg {
  width: var(--checkbox-size);
  height: var(--checkbox-size);
  flex-shrink: 0;
}
.ckb-mark svg rect {
  stroke-dasharray: 88 0;
  stroke-dashoffset: 73;
  transition: stroke-dasharray 100ms ease;
}
.ckb-mark.checked svg rect {
  stroke-dasharray: 80 18;
}
.ckb-mark svg polyline {
  stroke-dasharray: 0 30;
  stroke-dashoffset: 1;
  transition: stroke-dasharray 150ms ease;
}
.ckb-mark.checked svg polyline {
  stroke-dasharray: 30 30;
}
.ckb-text {
  font-size: 24rpx;
  color: #111827;
  font-weight: 600;
}
</style>

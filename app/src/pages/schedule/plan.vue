<template>
  <view class="page">
    <view class="card hero-plan">
      <view class="row-between">
        <text class="title">智能排程建议</text>
        <picker
          mode="date"
          :value="date"
          @change="
            (e) => {
              date = e.detail.value;
              planList = [];
            }
          "
        >
          <view class="date-chip">{{ date }} ▾</view>
        </picker>
      </view>
      <view class="muted tip">
        综合优先级、截止时间、无时间待办与通勤缓冲生成排程，确认后才会写入行程
      </view>
      <view class="btn-17" @click="generate">
        <view class="text-container">
          <text class="text">{{ loading ? '生成中...' : '生成排程建议' }}</text>
        </view>
      </view>
    </view>

    <view v-if="planList.length === 0 && generated" class="card empty">
      当天没有可排的待办，或时间窗已排满（08:00-22:00）
    </view>

    <view v-for="(item, index) in planList" :key="index" class="card plan-card">
      <view class="row-between">
        <view class="row gap-s flex-1">
          <view class="time-block">
            <text class="time">{{ formatClock(item.startTime) }}</text>
            <text class="time-sub">{{ formatClock(item.endTime) }}</text>
          </view>
          <view class="flex-1">
            <view class="plan-title">
              <text v-if="item.conflict" class="tag danger conflict-tag">冲突</text>
              {{ item.title }}
            </view>
            <view class="muted">{{ item.location || '未填写地点' }}</view>
          </view>
        </view>
        <CheckBox
          :checked="item.accepted"
          size="24px"
          class="plan-check"
          @click="toggle(index)"
        />
      </view>
      <view class="reason">{{ item.reason }}</view>
    </view>

    <view v-if="planList.length > 0" class="bottom-bar">
      <view class="sub">已选 {{ acceptedCount }} / {{ planList.length }}</view>
      <view class="btn-17 confirm-btn" @click="confirm">
        <view class="text-container">
          <text class="text">确认写入行程</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import CheckBox from '@/components/CheckBox.vue';
import { computed, ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import { formatClock, today } from '@/utils/format';

const date = ref(today());
const planList = ref([]);
const loading = ref(false);
const generated = ref(false);

const acceptedCount = computed(
  () => planList.value.filter((p) => p.accepted).length
);

function toggle(index) {
  planList.value[index].accepted = !planList.value[index].accepted;
}

async function generate() {
  loading.value = true;
  try {
    const res = await scheduleApi.plan(date.value);
    planList.value = (res || []).map((item) => ({ ...item, accepted: true }));
    generated.value = true;
    if (planList.value.length === 0) {
      uni.showToast({ title: '没有可排的待办', icon: 'none' });
    }
  } finally {
    loading.value = false;
  }
}

async function confirm() {
  const accepted = planList.value.filter((p) => p.accepted);
  if (accepted.length === 0) {
    uni.showToast({ title: '请至少选择一条建议', icon: 'none' });
    return;
  }
  await scheduleApi.confirm(accepted);
  uni.showToast({ title: '已写入行程', icon: 'success' });
  setTimeout(() => {
    uni.switchTab({ url: '/pages/schedule/index' });
  }, 800);
}

onLoad((options) => {
  if (options && options.date) date.value = options.date;
});
</script>

<style scoped>
.tip {
  margin: 12rpx 0 24rpx;
}
.date-chip {
  padding: 10rpx 22rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 700;
}
.time-block {
  width: 104rpx;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  box-sizing: border-box;
  background: #ffffff;
  border: 1.5px solid #000;
  box-shadow: 3px 3px 0 #000;
  padding: 6rpx 6rpx;
}
.time {
  font-family: var(--font-display);
  font-size: 26rpx;
  font-weight: 700;
  color: #000;
}
.time-sub {
  font-size: 22rpx;
  color: #4b5563;
}
.plan-title {
  font-size: 30rpx;
  font-weight: 700;
  color: #000;
}
.conflict-tag {
  margin-right: 8rpx;
}
.plan-check {
  margin-left: 16rpx;
  margin-top: 4rpx;
  flex-shrink: 0;
}
.check {
  width: 48rpx;
  height: 48rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  font-size: 26rpx;
  font-weight: 700;
  flex-shrink: 0;
  margin-left: 16rpx;
  box-sizing: border-box;
}
.check.checked {
  background: #000;
  border-color: #000;
}
.reason {
  margin-top: 18rpx;
  background: #ffffff;
  color: #374151;
  font-size: 24rpx;
  padding: 14rpx 18rpx;
  border: 1.5px solid #000;
  border-radius: 0;
  box-shadow: 4px 4px 0 #000;
}
.bottom-bar {
  position: sticky;
  bottom: 0;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 20rpx 24rpx;
  display: flex;
  align-items: center;
  gap: 20rpx;
  box-shadow: 0 6px 0 #000;
}
.confirm-btn {
  flex: 1;
}
</style>

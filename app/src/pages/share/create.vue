<template>
  <view class="page">
    <view class="card">
      <view class="title">分享我的行程</view>
      <view class="muted mt-s"
        >生成链接后可直接推送给好友，对方在「好友页」或「消息中心」点击即可一键复制为独立行程</view
      >

      <view class="field mt">
        <text class="label">选择日期</text>
        <picker mode="date" :value="date" @change="onDateChange">
          <view class="picker">{{ date }}</view>
        </picker>
      </view>

      <view class="field">
        <text class="label"
          >选择行程（可多选，已选 {{ selectedIds.length }} 条）</text
        >
        <view v-if="mySchedules.length === 0" class="empty">当天没有行程</view>
        <view
          v-for="item in mySchedules"
          :key="item.id"
          class="schedule-option"
          :class="{ active: selectedIds.includes(item.id) }"
          @click="toggle(item.id)"
        >
          <view class="row-between">
            <text class="opt-title">{{ item.title }}</text>
            <text class="opt-time"
              >{{ formatClock(item.startTime) }}-{{
                formatClock(item.endTime)
              }}</text
            >
          </view>
          <text class="muted">{{ item.location || '未填写地点' }}</text>
        </view>
      </view>

      <view class="field">
        <text class="label">分享级别</text>
        <view class="chip-row">
          <view class="chip" :class="{ active: level === 1 }" @click="level = 1"
            >仅忙闲（授权 1）</view
          >
          <view class="chip" :class="{ active: level === 2 }" @click="level = 2"
            >完整行程（授权 2）</view
          >
        </view>
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">包含备注</view>
          <view class="muted">需对方也拥有备注授权</view>
        </view>
        <switch
          :checked="allowRemark === 1"
          color="#06c755"
          @change="(e) => (allowRemark = e.detail.value ? 1 : 0)"
        />
      </view>

      <view class="field">
        <text class="label">链接有效期</text>
        <view class="chip-row">
          <view
            v-for="opt in expireOptions"
            :key="opt.value"
            class="chip"
            :class="{ active: expireHours === opt.value }"
            @click="expireHours = opt.value"
            >{{ opt.label }}</view
          >
        </view>
      </view>

      <view class="btn-primary" @click="generate">{{
        generating ? '生成中...' : '生成分享链接'
      }}</view>
    </view>

    <view v-if="link" class="card link-card">
      <view class="row-between">
        <text class="title">分享链接已生成</text>
        <text class="tag info">{{ shareCount }} 条行程</text>
      </view>
      <view class="link-box">{{ link }}</view>
      <view class="row gap mt">
        <view class="btn-outline flex-1" @click="copyLink">复制链接</view>
        <view class="btn-primary flex-1" @click="sendToFriend">发给好友</view>
      </view>
      <view class="muted mt-s">
        点击「发给好友」后将直接推送到好友的「消息中心」和「好友页 - 好友发来的行程」
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad, onShow } from '@dcloudio/uni-app';
import { scheduleApi } from '@/api/schedule';
import { shareApi } from '@/api/share';
import { formatClock, today } from '@/utils/format';

const date = ref(today());
const mySchedules = ref([]);
const selectedIds = ref([]);
const level = ref(1);
const allowRemark = ref(0);
const expireHours = ref(24);
const generating = ref(false);
const link = ref('');
const shareCount = ref(0);

const expireOptions = [
  { label: '1 天', value: 24 },
  { label: '7 天', value: 168 },
  { label: '长期', value: 0 }
];

async function load() {
  mySchedules.value = await scheduleApi.list({
    startDate: date.value,
    endDate: date.value
  });
  const ids = mySchedules.value.map((item) => item.id);
  selectedIds.value = selectedIds.value.filter((id) => ids.includes(id));
}

function onDateChange(e) {
  date.value = e.detail.value;
  link.value = '';
  load();
}

function toggle(id) {
  const index = selectedIds.value.indexOf(id);
  if (index >= 0) {
    selectedIds.value.splice(index, 1);
  } else {
    selectedIds.value.push(id);
  }
}

async function generate() {
  if (selectedIds.value.length === 0) {
    uni.showToast({ title: '请选择行程', icon: 'none' });
    return;
  }
  generating.value = true;
  try {
    const data = await shareApi.create({
      scheduleIds: selectedIds.value,
      level: level.value,
      allowRemark: allowRemark.value,
      expireHours: expireHours.value === 0 ? null : expireHours.value
    });
    link.value = data.link;
    shareCount.value = data.count || selectedIds.value.length;
  } finally {
    generating.value = false;
  }
}

function copyLink() {
  uni.setClipboardData({
    data: link.value,
    success: () => uni.showToast({ title: '已复制', icon: 'success' })
  });
}

function sendToFriend() {
  if (!link.value) {
    uni.showToast({ title: '请先生成分享链接', icon: 'none' });
    return;
  }
  uni.setStorageSync('share_pick_link', link.value);
  uni.switchTab({ url: '/pages/friend/list' });
}

onLoad((options) => {
  if (options && options.scheduleId) {
    selectedIds.value = [Number(options.scheduleId)];
  }
});
onShow(load);
</script>

<style scoped>
.schedule-option {
  border: 1.5rpx solid #e5e7eb;
  border-radius: 18rpx;
  padding: 22rpx;
  margin-bottom: 14rpx;
  background: #f8f9fb;
}
.schedule-option.active {
  border-color: #06c755;
  background: #e8f9ef;
}
.opt-title {
  font-size: 29rpx;
  font-weight: 600;
  color: #191f28;
}
.opt-time {
  font-size: 24rpx;
  color: #049c42;
  font-weight: 600;
}
.chip-row {
  display: flex;
  gap: 14rpx;
  flex-wrap: wrap;
}
.chip {
  padding: 13rpx 26rpx;
  border-radius: 999rpx;
  background: #f2f4f7;
  color: #5c6470;
  font-size: 25rpx;
  font-weight: 500;
}
.chip.active {
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
  color: #049c42;
  font-weight: 600;
}
.label-inline {
  font-size: 28rpx;
  font-weight: 500;
  color: #191f28;
  margin-bottom: 4rpx;
}
.link-card {
  border-color: #c3f0d5;
}
.link-box {
  margin-top: 18rpx;
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
  border-radius: 16rpx;
  padding: 20rpx 22rpx;
  font-size: 25rpx;
  font-weight: 600;
  color: #046c30;
  word-break: break-all;
}
</style>

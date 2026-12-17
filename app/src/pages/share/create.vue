<template>
  <view class="page">
    <view class="card">
      <view class="title">分享我的行程</view>
      <view class="muted mt-s"
        >生成链接后发送给好友，对方粘贴并确认后复制为独立行程（单向复制，无同步）</view
      >

      <view class="field mt">
        <text class="label">选择日期</text>
        <picker mode="date" :value="date" @change="onDateChange">
          <view class="picker full">{{ date }}</view>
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
            <text class="sub"
              >{{ formatClock(item.startTime) }}-{{
                formatClock(item.endTime)
              }}</text
            >
          </view>
          <text class="sub">{{ item.location || '未填写地点' }}</text>
        </view>
      </view>

      <view class="field">
        <text class="label">分享级别</text>
        <view class="chip-row">
          <view class="chip" :class="{ active: level === 1 }" @click="level = 1"
            >仅忙闲（授权1）</view
          >
          <view class="chip" :class="{ active: level === 2 }" @click="level = 2"
            >完整行程（授权2）</view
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
          color="#f2664c"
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

    <view v-if="link" class="card">
      <view class="title">分享链接</view>
      <view class="muted mt-s">该链接包含 {{ shareCount }} 条行程</view>
      <view class="link-box">{{ link }}</view>
      <view class="row gap mt">
        <view class="btn-ghost flex-1" @click="copyLink">复制链接</view>
        <view class="btn-primary flex-1" @click="sendToFriend">发给好友</view>
      </view>
      <view class="muted mt-s">对方在 App 内粘贴该链接即可复制行程</view>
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
  // 切换日期后只保留当天仍存在的已选行程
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

/** 跳转到好友列表选择接收人，由好友列表页完成发送（好友页是 tabBar 页，需先存下链接再 switchTab） */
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
.mt {
  margin-top: 20rpx;
}
.mt-s {
  margin-top: 12rpx;
}
.field {
  margin-top: 26rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #7a7168;
  margin-bottom: 12rpx;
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
.schedule-option {
  border: 2rpx solid #e6ddd2;
  border-radius: 14rpx;
  padding: 20rpx;
  margin-bottom: 14rpx;
}
.schedule-option.active {
  border-color: #f2664c;
  background: #f3f7ff;
}
.opt-title {
  font-size: 28rpx;
  font-weight: 500;
}
.chip-row {
  display: flex;
  gap: 14rpx;
  flex-wrap: wrap;
}
.chip {
  padding: 14rpx 26rpx;
  border-radius: 999rpx;
  background: #f7f3ee;
  color: #7a7168;
  font-size: 24rpx;
}
.chip.active {
  background: #f2664c;
  color: #ffffff;
}
.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
}
.label-inline {
  font-size: 28rpx;
  margin-bottom: 6rpx;
}
.link-box {
  margin-top: 18rpx;
  background: #f7f3ee;
  border-radius: 12rpx;
  padding: 20rpx;
  font-size: 24rpx;
  color: #f2664c;
  word-break: break-all;
}
.row.gap {
  gap: 16rpx;
}
.flex-1 {
  flex: 1;
}
</style>

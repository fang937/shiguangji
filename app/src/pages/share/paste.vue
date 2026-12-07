<template>
  <view class="page">
    <view class="card">
      <view class="title">粘贴行程链接</view>
      <view class="muted mt-s"
        >复制好友发来的链接后点击“读取剪贴板”，或手动粘贴</view
      >
      <textarea
        v-model="raw"
        class="textarea mt"
        placeholder="smartschedule://share/XXXXXXXX"
        maxlength="300"
      />
      <view class="row gap">
        <view class="btn-ghost flex-1" @click="readClipboard">读取剪贴板</view>
        <view class="btn-primary flex-1" @click="resolve">{{
          resolving ? '解析中...' : '解析行程'
        }}</view>
      </view>
    </view>

    <view v-if="detail" class="card">
      <view class="row-between">
        <text class="title">行程内容</text>
        <text class="tag" :class="detail.masked ? 'warn' : 'ok'">
          {{ detail.masked ? '忙闲掩码' : '完整信息' }}
        </text>
      </view>

      <view class="kv">
        <text class="k">标题</text>
        <text class="v">{{ detail.masked ? '忙碌' : detail.title }}</text>
      </view>
      <view class="kv">
        <text class="k">地点</text>
        <text class="v">{{
          detail.masked ? '未开放' : detail.location || '-'
        }}</text>
      </view>
      <view class="kv">
        <text class="k">时间</text>
        <text class="v"
          >{{ formatTime(detail.startTime) }} -
          {{ formatTime(detail.endTime) }}</text
        >
      </view>
      <view class="kv">
        <text class="k">备注</text>
        <text class="v">{{ detail.remark || '未开放' }}</text>
      </view>

      <view class="btn-primary mt" @click="copySchedule">{{
        copying ? '复制中...' : '复制到我的日程'
      }}</view>
      <view class="muted center">复制后为你的独立行程，不会与好友同步</view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { shareApi } from '@/api/share';
import { SHARE_SCHEME } from '@/config';
import { formatTime } from '@/utils/format';

const raw = ref('');
const detail = ref(null);
const resolving = ref(false);
const copying = ref(false);

function extractCode(text) {
  if (!text) return '';
  const trimmed = text.trim();
  if (trimmed.startsWith(SHARE_SCHEME)) {
    return trimmed.slice(SHARE_SCHEME.length).split(/[\s?]/)[0];
  }
  // 兼容直接粘贴分享码或带 http 前缀的情况
  const parts = trimmed.split('/');
  return parts[parts.length - 1].split('?')[0];
}

function readClipboard() {
  uni.getClipboardData({
    success: (res) => {
      raw.value = res.data || '';
      if (!raw.value) uni.showToast({ title: '剪贴板为空', icon: 'none' });
    }
  });
}

async function resolve() {
  const code = extractCode(raw.value);
  if (!code) {
    uni.showToast({ title: '请输入有效的分享链接', icon: 'none' });
    return;
  }
  resolving.value = true;
  try {
    detail.value = await shareApi.resolve(code);
  } finally {
    resolving.value = false;
  }
}

async function copySchedule() {
  copying.value = true;
  try {
    const code = extractCode(raw.value);
    await shareApi.copy(code);
    uni.showToast({ title: '已复制到我的日程', icon: 'success' });
    detail.value = null;
    raw.value = '';
    setTimeout(() => uni.switchTab({ url: '/pages/schedule/index' }), 800);
  } finally {
    copying.value = false;
  }
}

onLoad((options) => {
  if (options && options.code) {
    raw.value = `${SHARE_SCHEME}${options.code}`;
    resolve();
  }
});
</script>

<style scoped>
.mt {
  margin-top: 20rpx;
}
.mt-s {
  margin-top: 10rpx;
}
.textarea {
  width: 100%;
  height: 140rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
  font-size: 28rpx;
  box-sizing: border-box;
  margin-bottom: 20rpx;
}
.row.gap {
  gap: 16rpx;
}
.flex-1 {
  flex: 1;
}
.kv {
  display: flex;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.kv:last-of-type {
  border-bottom: none;
}
.k {
  width: 140rpx;
  color: #7a7168;
  font-size: 26rpx;
}
.v {
  flex: 1;
  font-size: 28rpx;
}
.tag.ok {
  background: #e8f6ee;
  color: #2e9e6b;
}
.tag.warn {
  background: #fdf0e2;
  color: #e08a2b;
}
.center {
  text-align: center;
  margin-top: 16rpx;
}
</style>

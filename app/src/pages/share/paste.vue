<template>
  <view class="page">
    <view class="card">
      <view class="title">粘贴行程链接</view>
      <view class="muted mt-s"
        >复制好友发来的链接后点击“读取剪贴板”，或手动粘贴</view
      >
      <textarea
        v-model="raw"
        class="textarea mt paste-area"
        placeholder="smartschedule://share/XXXXXXXX"
        maxlength="300"
      />
      <view class="row gap mt">
        <view class="btn-17 flex-1" @click="readClipboard">
          <view class="text-container">
            <text class="text">读取剪贴板</text>
          </view>
        </view>
        <view class="btn-17 flex-1" @click="resolve">
          <view class="text-container">
            <text class="text">{{ resolving ? '解析中...' : '解析行程' }}</text>
          </view>
        </view>
      </view>
    </view>

    <view v-if="details.length > 0" class="card">
      <view class="row-between">
        <text class="title">行程内容</text>
        <text class="tag info">共 {{ details.length }} 条行程</text>
      </view>

      <view
        v-for="(item, index) in details"
        :key="item.shareCode || index"
        class="share-item"
      >
        <view class="row-between mb-s">
          <text class="sub">行程 {{ index + 1 }}</text>
          <text class="tag" :class="item.masked ? 'warn' : 'ok'">
            {{ item.masked ? '忙闲掩码' : '完整信息' }}
          </text>
        </view>

        <view class="kv">
          <text class="k">标题</text>
          <text class="v">{{ item.masked ? '忙碌' : item.title }}</text>
        </view>
        <view class="kv">
          <text class="k">地点</text>
          <text class="v">{{
            item.masked ? '未开放' : item.location || '-'
          }}</text>
        </view>
        <view class="kv">
          <text class="k">时间</text>
          <text class="v"
            >{{ formatTime(item.startTime) }} -
            {{ formatTime(item.endTime) }}</text
          >
        </view>
        <view class="kv">
          <text class="k">备注</text>
          <text class="v">{{ item.remark || '未开放' }}</text>
        </view>

        <view class="btn-17 mt" @click="copySchedule(item)">
          <view class="text-container">
            <text class="text">{{
              copyingCode === item.shareCode ? '复制中...' : '复制到我的行程'
            }}</text>
          </view>
        </view>
      </view>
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
const details = ref([]);
const resolving = ref(false);
const copyingCode = ref('');

function extractCode(text) {
  if (!text) return '';
  const trimmed = text.trim();
  if (trimmed.startsWith(SHARE_SCHEME)) {
    return trimmed.slice(SHARE_SCHEME.length).split(/[\s?]/)[0];
  }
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
    const res = await shareApi.resolve(code);
    details.value = Array.isArray(res) ? res : [res];
  } finally {
    resolving.value = false;
  }
}

async function copySchedule(item) {
  if (copyingCode.value) return;
  const code = item.shareCode || extractCode(raw.value);
  copyingCode.value = item.shareCode;
  try {
    const added = await shareApi.copy(code);
    if (added?.startTime) uni.setStorageSync('schedule_focus_date', String(added.startTime).slice(0, 10));
    uni.showToast({ title: '已复制到我的日程', icon: 'none' });
    details.value = details.value.filter(
      (detail) => detail.shareCode !== item.shareCode
    );
    if (details.value.length === 0) {
      raw.value = '';
      setTimeout(() => uni.switchTab({ url: '/pages/schedule/index' }), 800);
    }
  } finally {
    copyingCode.value = '';
  }
}

onLoad((options) => {
  if (options && options.code) {
    raw.value = `${SHARE_SCHEME}${options.code}`;
    resolve();
    return;
  }
  const pending = uni.getStorageSync('share_pending_link');
  if (pending) {
    uni.removeStorageSync('share_pending_link');
    raw.value = pending;
    resolve();
  }
});
</script>

<style scoped>
.paste-area {
  height: 140rpx;
}
.mb-s {
  margin-bottom: 8rpx;
}
.share-item {
  margin-top: 22rpx;
  padding-top: 20rpx;
  border-top: 1px solid rgba(0, 0, 0, 0.16);
}
.kv {
  display: flex;
  padding: 16rpx 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.12);
}
.k {
  width: 130rpx;
  color: #4b5563;
  font-family: var(--font-display);
  font-weight: 700;
  font-size: 26rpx;
}
.v {
  flex: 1;
  font-size: 28rpx;
  color: #111827;
}
.center {
  text-align: center;
  margin-top: 18rpx;
}
</style>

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

    <view v-if="details.length > 0" class="card">
      <view class="row-between">
        <text class="title">行程内容</text>
        <text class="muted">该链接包含 {{ details.length }} 条行程</text>
      </view>

      <view
        v-for="(item, index) in details"
        :key="item.shareCode || index"
        class="share-item"
      >
        <view class="row-between">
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

        <view class="btn-primary mt" @click="copySchedule(item)">{{
          copyingCode === item.shareCode ? '复制中...' : '复制到我的行程'
        }}</view>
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
    const res = await shareApi.resolve(code);
    // 一条链接可包含多条行程
    details.value = Array.isArray(res) ? res : [res];
  } finally {
    resolving.value = false;
  }
}

/** 每条行程单独复制，复制的是该条行程自己的分享码 */
async function copySchedule(item) {
  const code = item.shareCode || extractCode(raw.value);
  copyingCode.value = item.shareCode;
  try {
    await shareApi.copy(code);
    uni.showToast({ title: '已复制到我的日程', icon: 'success' });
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
  // 从好友发来的分享消息进入：自动填入并解析
  const pending = uni.getStorageSync('share_pending_link');
  if (pending) {
    uni.removeStorageSync('share_pending_link');
    raw.value = pending;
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
.share-item {
  margin-top: 24rpx;
  padding-top: 20rpx;
  border-top: 1rpx solid #f1ebe3;
}
.kv {
  display: flex;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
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

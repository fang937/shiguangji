<template>
  <view class="page msg-page">
    <view class="status-banner">
      <view class="row gap-s">
        <view class="status-dot" :class="{ online: wsOnline }"></view>
        <view class="flex-1">
          <view class="status-title">
            {{ wsOnline ? '实时推送通道已连接' : '站内推送收件箱已就绪' }}
          </view>
          <view class="status-sub">
            {{
              unreadTotal > 0
                ? `当前有 ${unreadTotal} 条未读消息，离线也不会丢失`
                : '提醒、好友申请与行程分享均实时推送并留存'
            }}
          </view>
        </view>
      </view>
      <view class="status-actions">
        <view
          v-if="showBrowserNotifyBtn"
          class="pill-btn outline"
          @click="enableBrowserNotify"
        >
          开启浏览器弹窗
        </view>
        <!-- #ifdef APP-PLUS -->
        <view
          v-if="!notifyEnabled"
          class="pill-btn outline"
          @click="openNotifySettings"
        >
          开启系统通知
        </view>
        <view class="pill-btn outline" @click="openAutostart">
          后台保活设置
        </view>
        <!-- #endif -->
        <view class="pill-btn primary" @click="sendTestPush">
          {{ testing ? '推送中...' : '测试推送' }}
        </view>
      </view>
    </view>

    <view class="segmented">
      <view
        v-for="tab in tabs"
        :key="tab.value"
        class="segmented-item"
        :class="{ active: activeType === tab.value }"
        @click="changeTab(tab.value)"
      >
        <text>{{ tab.label }}</text>
        <text v-if="tabBadge(tab.value) > 0" class="tab-dot">
          {{ tabBadge(tab.value) > 99 ? '99+' : tabBadge(tab.value) }}
        </text>
      </view>
    </view>

    <view class="toolbar">
      <text class="muted">共 {{ total }} 条消息</text>
      <text
        v-if="unreadTotal > 0"
        class="btn-text"
        @click="markAllRead"
      >
        全部标为已读
      </text>
    </view>

    <view v-if="list.length === 0 && !loading" class="card">
      <view class="empty">
        暂无推送消息，点击「测试推送」体验
      </view>
    </view>

    <view
      v-for="item in list"
      :key="item.id"
      class="card msg-card"
      :class="{ unread: item.isRead === 0 }"
    >
      <view class="msg-head">
        <view class="msg-icon" :class="iconBg(item.type)">
          <view class="li-icon li-sm" :class="iconSvg(item.type)"></view>
        </view>
        <view class="msg-main">
          <view class="row-between">
            <view class="row gap-xs flex-1">
              <view v-if="item.isRead === 0" class="unread-dot"></view>
              <text class="msg-title">{{ item.title }}</text>
            </view>
            <text class="msg-time">{{ formatTime(item.createTime) }}</text>
          </view>
          <view class="msg-content">{{ item.content }}</view>
        </view>
      </view>

      <view class="msg-footer">
        <view class="channel-tags">
          <text class="tag info">{{ typeLabel(item.type) }}</text>
          <text v-if="item.isRead === 0" class="tag warn">未读</text>
        </view>
        <view class="row gap-s">
          <view
            v-if="item.type === 'share_link'"
            class="mini-action primary"
            @click="handleAction(item)"
          >
            查看并导入
          </view>
          <view
            v-else-if="item.type === 'friend_request'"
            class="mini-action primary"
            @click="handleAction(item)"
          >
            去处理
          </view>
          <view
            v-else-if="item.type === 'reminder' || item.type === 'schedule_replan'"
            class="mini-action primary"
            @click="handleAction(item)"
          >
            看行程
          </view>
          <view
            v-else-if="item.type === 'grant_changed' || item.type === 'grant_revoked'"
            class="mini-action primary"
            @click="handleAction(item)"
          >
            看授权
          </view>
          <view
            v-if="item.isRead === 0"
            class="mini-action ghost"
            @click="markOneRead(item)"
          >
            已读
          </view>
          <view class="mini-action danger" @click="removeItem(item)">删除</view>
        </view>
      </view>
    </view>

    <view v-if="hasMore && list.length > 0" class="load-more" @click="loadMore">
      {{ loading ? '加载中...' : '加载更多消息' }}
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app';
import { pushApi } from '@/api/push';
import {
  checkAndroidNotificationEnabled,
  getBrowserNotifyState,
  openPushTarget,
  openSystemNotificationSettings,
  openVendorAutostartSettings,
  refreshUnreadCount,
  requestBrowserNotifyPermission
} from '@/services/push';
import { isSocketConnected } from '@/utils/socket';
import { requireLogin } from '@/utils/auth';
import { formatTime } from '@/utils/format';

const tabs = [
  { label: '全部', value: '' },
  { label: '行程分享', value: 'share' },
  { label: '提醒', value: 'reminder' },
  { label: '好友授权', value: 'social' }
];

const activeType = ref('');
const list = ref([]);
const total = ref(0);
const current = ref(1);
const size = 15;
const loading = ref(false);
const hasMore = ref(false);
const testing = ref(false);
const wsOnline = ref(isSocketConnected());
const unread = ref({ total: 0, shareLink: 0, reminder: 0, social: 0 });
const browserNotifyState = ref(getBrowserNotifyState());
const notifyEnabled = ref(checkAndroidNotificationEnabled());

const unreadTotal = computed(() => Number(unread.value.total || 0));
const showBrowserNotifyBtn = computed(
  () =>
    browserNotifyState.value === 'default' ||
    browserNotifyState.value === 'denied'
);

function tabBadge(value) {
  if (value === '') return unread.value.total || 0;
  if (value === 'share') return unread.value.shareLink || 0;
  if (value === 'reminder') return unread.value.reminder || 0;
  if (value === 'social') return unread.value.social || 0;
  return 0;
}

function iconSvg(type) {
  if (type === 'share_link') return 'li-share';
  if (type === 'reminder' || type === 'schedule_replan') return 'li-clock';
  if (type && type.startsWith('friend_')) return 'li-users';
  if (type && type.startsWith('grant_')) return 'li-shield-blue';
  return 'li-bell-green';
}

function iconBg(type) {
  if (type === 'share_link') return 'ic-sky';
  if (type === 'reminder' || type === 'schedule_replan') return 'ic-amber';
  if (type && type.startsWith('friend_')) return 'ic-green';
  if (type && type.startsWith('grant_')) return 'ic-sky';
  return 'ic-green';
}

function typeLabel(type) {
  const map = {
    share_link: '好友分享',
    reminder: '行程提醒',
    schedule_replan: '重排建议',
    friend_request: '好友申请',
    friend_accepted: '好友通过',
    friend_rejected: '申请未通过',
    grant_changed: '授权变更',
    grant_revoked: '授权撤回',
    system: '系统推送'
  };
  return map[type] || '通知';
}

async function load(reset = true) {
  if (!requireLogin()) return;
  if (reset) {
    current.value = 1;
    list.value = [];
  }
  loading.value = true;
  try {
    const [page, counts, status] = await Promise.all([
      pushApi.messages({
        type: activeType.value || undefined,
        current: current.value,
        size
      }),
      refreshUnreadCount(),
      pushApi.status().catch(() => null)
    ]);
    const records = (page && page.records) || [];
    list.value = reset ? records : list.value.concat(records);
    total.value = (page && page.total) || 0;
    hasMore.value = list.value.length < total.value;
    if (counts) unread.value = counts;
    wsOnline.value = isSocketConnected() || !!(status && status.wsOnline);
  } finally {
    loading.value = false;
  }
}

function changeTab(val) {
  activeType.value = val;
  load(true);
}

function loadMore() {
  if (loading.value || !hasMore.value) return;
  current.value += 1;
  load(false);
}

async function handleAction(item) {
  openPushTarget(item);
}

async function markOneRead(item) {
  await pushApi.markRead(item.id);
  item.isRead = 1;
  unread.value = await refreshUnreadCount();
}

async function markAllRead() {
  await pushApi.markAllRead(activeType.value || undefined);
  uni.showToast({ title: '已全部标为已读', icon: 'success' });
  load(true);
}

async function removeItem(item) {
  await pushApi.remove(item.id);
  list.value = list.value.filter((x) => x.id !== item.id);
  total.value = Math.max(0, total.value - 1);
  unread.value = await refreshUnreadCount();
  uni.showToast({ title: '已删除', icon: 'none' });
}

async function enableBrowserNotify() {
  const res = await requestBrowserNotifyPermission();
  browserNotifyState.value = res;
  notifyEnabled.value = checkAndroidNotificationEnabled();
  if (res === 'granted') {
    uni.showToast({ title: '已开启浏览器系统通知', icon: 'success' });
  } else {
    uni.showToast({ title: '请在浏览器设置中允许通知权限', icon: 'none' });
  }
}

function openNotifySettings() {
  openSystemNotificationSettings();
}

function openAutostart() {
  openVendorAutostartSettings();
}

async function sendTestPush() {
  if (testing.value) return;
  testing.value = true;
  try {
    await pushApi.test({
      title: '拾光集实时推送测试',
      content: '消息已通过服务端实时推送并同步存入通知中心，离线也不漏接！'
    });
    setTimeout(() => load(true), 300);
  } finally {
    testing.value = false;
  }
}

function onLivePush() {
  load(true);
}

function onWsStatus(e) {
  wsOnline.value = !!(e && e.connected);
}

onLoad((options) => {
  if (options && options.type) {
    activeType.value = options.type;
  }
  uni.$on('notify', onLivePush);
  uni.$on('ws_status', onWsStatus);
});

onShow(() => {
  notifyEnabled.value = checkAndroidNotificationEnabled();
  load(true);
});

onUnload(() => {
  uni.$off('notify', onLivePush);
  uni.$off('ws_status', onWsStatus);
});
</script>

<style scoped>
.status-banner {
  background: #ffffff;
  border: 1rpx solid #ebedf0;
  border-radius: 24rpx;
  padding: 26rpx 26rpx 22rpx;
  margin-bottom: 18rpx;
  box-shadow: 0 2rpx 10rpx rgba(17, 24, 39, 0.025);
}
.status-dot {
  width: 16rpx;
  height: 16rpx;
  border-radius: 50%;
  background: #f59e0b;
  flex-shrink: 0;
}
.status-dot.online {
  background: #06c755;
  box-shadow: 0 0 0 8rpx rgba(6, 199, 85, 0.16);
}
.status-title {
  font-size: 30rpx;
  font-weight: 600;
  color: #111827;
}
.status-sub {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #6b7280;
}
.status-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}
.pill-btn {
  padding: 11rpx 24rpx;
  border-radius: 999rpx;
  font-size: 24rpx;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.pill-btn.primary {
  background: #06c755;
  color: #ffffff;
}
.pill-btn.outline {
  background: #f5f6f8;
  color: #374151;
  border: 1rpx solid #e5e7eb;
}
.tab-dot {
  margin-left: 6rpx;
  padding: 0 9rpx;
  min-width: 28rpx;
  height: 28rpx;
  border-radius: 999rpx;
  background: #ef4444;
  color: #ffffff;
  font-size: 18rpx;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18rpx 6rpx 12rpx;
}
.msg-card {
  padding: 22rpx 24rpx;
}
.msg-card.unread {
  border-color: #c3f0d5;
  background: #f7fdf9;
}
.msg-head {
  display: flex;
  align-items: flex-start;
  gap: 18rpx;
}
.msg-icon {
  width: 72rpx;
  height: 72rpx;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.ic-green {
  background: #e8f9ef;
}
.ic-amber {
  background: #fff8e6;
}
.ic-sky {
  background: #f0f9ff;
}
.msg-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 10rpx;
}
.unread-dot {
  width: 12rpx;
  height: 12rpx;
  border-radius: 50%;
  background: #06c755;
  flex-shrink: 0;
}
.msg-title {
  font-size: 29rpx;
  font-weight: 600;
  color: #191f28;
}
.msg-time {
  font-size: 22rpx;
  color: #9aa1ab;
  flex-shrink: 0;
  margin-left: 10rpx;
}
.msg-content {
  margin-top: 8rpx;
  font-size: 25rpx;
  color: #5c6470;
  line-height: 1.5;
}
.msg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16rpx;
  padding-top: 14rpx;
  border-top: 1rpx solid #eff1f4;
  flex-wrap: wrap;
  gap: 12rpx;
}
.channel-tags {
  display: flex;
  gap: 10rpx;
}
.mini-action {
  padding: 9rpx 20rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.mini-action.primary {
  background: #06c755;
  color: #ffffff;
}
.mini-action.ghost {
  background: #e8f9ef;
  color: #049c42;
  border: 1rpx solid #c3f0d5;
}
.mini-action.danger {
  background: #fef2f2;
  color: #ef4444;
}
.load-more {
  text-align: center;
  color: #6b7280;
  font-size: 26rpx;
  padding: 20rpx 0 40rpx;
}
</style>

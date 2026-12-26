<template>
  <view class="page msg-page">
    <view class="status-banner">
      <view class="row gap-s">
        <view class="status-dot" :class="{ online: wsOnline }"></view>
        <view>
          <view class="status-title">
            {{ wsOnline ? '实时推送通道已连接' : '站内推送收件箱已就绪' }}
          </view>
          <view class="status-sub">
            {{
              unreadTotal > 0
                ? `当前有 ${unreadTotal} 条未读推送，离线也不会丢失`
                : '提醒、好友申请与行程分享均会实时推送并留存'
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
        <view class="pill-btn primary" @click="sendTestPush">
          {{ testing ? '推送中...' : '测试推送' }}
        </view>
      </view>
    </view>

    <view class="card vendor-card">
      <view class="row-between">
        <view class="vendor-head">
          <text class="vendor-title">多厂商推送适配</text>
          <text class="vendor-badge">
            {{ vendorInfo.label }} · {{ vendorInfo.rom }}
          </text>
        </view>
        <text
          class="tag vendor-status-tag"
          :class="notifyEnabled ? 'ok' : 'warn'"
        >
          {{ notifyEnabled ? '通知已开启' : '待开启通知' }}
        </text>
      </view>
      <view class="vendor-chips">
        <text
          v-for="v in adaptedVendors"
          :key="v.key"
          class="vendor-chip"
          :class="{ active: vendorInfo.key === v.key }"
        >
          {{ v.name }}
        </text>
      </view>
      <view class="vendor-tip">{{ vendorInfo.tips }}</view>
      <!-- #ifdef APP-PLUS -->
      <view class="vendor-actions">
        <view class="vendor-btn" @click="openNotifySettings">
          通知渠道设置
        </view>
        <view class="vendor-btn" @click="openAutostart">
          自启动 / 保活
        </view>
        <view class="vendor-btn" @click="openBattery">
          忽略电池优化
        </view>
      </view>
      <!-- #endif -->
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
        暂无推送消息，你可以点击上方「测试推送」体验实时送达
      </view>
    </view>

    <view
      v-for="item in list"
      :key="item.id"
      class="card msg-card"
      :class="{ unread: item.isRead === 0 }"
    >
      <view class="msg-head">
        <view class="msg-icon" :class="iconClass(item.type)">
          {{ iconChar(item.type) }}
        </view>
        <view class="msg-main">
          <view class="row-between">
            <view class="row gap-xs">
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
            标为已读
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
  ADAPTED_VENDORS,
  checkAndroidNotificationEnabled,
  getBrowserNotifyState,
  getDeviceVendorInfo,
  openPushTarget,
  openSystemNotificationSettings,
  openVendorAutostartSettings,
  refreshUnreadCount,
  requestBrowserNotifyPermission,
  requestIgnoreBatteryOptimization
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
const vendorInfo = ref(getDeviceVendorInfo());
const adaptedVendors = ADAPTED_VENDORS;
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

function iconChar(type) {
  if (type === 'share_link') return '享';
  if (type === 'reminder' || type === 'schedule_replan') return '醒';
  if (type && type.startsWith('friend_')) return '友';
  if (type && type.startsWith('grant_')) return '权';
  return '通';
}

function iconClass(type) {
  if (type === 'share_link') return 'ic-indigo';
  if (type === 'reminder' || type === 'schedule_replan') return 'ic-amber';
  if (type && type.startsWith('friend_')) return 'ic-emerald';
  if (type && type.startsWith('grant_')) return 'ic-sky';
  return 'ic-slate';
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

function openBattery() {
  requestIgnoreBatteryOptimization();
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
  vendorInfo.value = getDeviceVendorInfo();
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
  background: linear-gradient(145deg, #141417 0%, #24242a 100%);
  border-radius: 24rpx;
  padding: 28rpx;
  color: #ffffff;
  margin-bottom: 20rpx;
  box-shadow: 0 12rpx 28rpx rgba(24, 24, 27, 0.22);
}
.status-dot {
  width: 18rpx;
  height: 18rpx;
  border-radius: 50%;
  background: #fbbf24;
  flex-shrink: 0;
}
.status-dot.online {
  background: #34d399;
  box-shadow: 0 0 0 8rpx rgba(52, 211, 153, 0.28);
}
.status-title {
  font-size: 30rpx;
  font-weight: 600;
  color: #ffffff;
}
.status-sub {
  margin-top: 6rpx;
  font-size: 23rpx;
  color: rgba(255, 255, 255, 0.72);
}
.status-actions {
  display: flex;
  justify-content: flex-end;
  gap: 14rpx;
  margin-top: 22rpx;
}
.pill-btn {
  padding: 12rpx 24rpx;
  border-radius: 999rpx;
  font-size: 24rpx;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.pill-btn.primary {
  background: linear-gradient(135deg, #f59e0b 0%, #d97706 100%);
  color: #ffffff;
}
.pill-btn.outline {
  background: rgba(255, 255, 255, 0.12);
  color: #ffffff;
  border: 1rpx solid rgba(255, 255, 255, 0.28);
}
.vendor-card {
  padding: 24rpx 26rpx;
  margin-bottom: 20rpx;
}
.vendor-head {
  display: flex;
  align-items: center;
  gap: 12rpx;
  flex-wrap: wrap;
  flex: 1;
  min-width: 0;
}
.vendor-status-tag {
  white-space: nowrap;
  flex-shrink: 0;
  margin-left: 12rpx;
}
.vendor-title {
  font-size: 28rpx;
  font-weight: 700;
  color: #18181b;
}
.vendor-badge {
  font-size: 22rpx;
  color: #b45309;
  background: #fffbeb;
  border: 1rpx solid #fde68a;
  padding: 4rpx 14rpx;
  border-radius: 999rpx;
}
.vendor-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 16rpx;
}
.vendor-chip {
  font-size: 22rpx;
  padding: 6rpx 16rpx;
  border-radius: 999rpx;
  background: #f4f4f5;
  color: #52525b;
  border: 1rpx solid #e4e4e7;
}
.vendor-chip.active {
  background: #18181b;
  color: #fbbf24;
  border-color: #18181b;
  font-weight: 600;
}
.vendor-tip {
  margin-top: 14rpx;
  font-size: 23rpx;
  color: #71717a;
  line-height: 1.5;
}
.vendor-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}
.vendor-btn {
  padding: 10rpx 20rpx;
  border-radius: 999rpx;
  background: #18181b;
  color: #fbbf24;
  font-size: 22rpx;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.tab-dot {
  margin-left: 6rpx;
  padding: 0 10rpx;
  min-width: 28rpx;
  height: 28rpx;
  border-radius: 999rpx;
  background: #dc2626;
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
  padding: 20rpx 6rpx 14rpx;
}
.msg-card {
  padding: 24rpx 26rpx;
}
.msg-card.unread {
  border-color: #fde68a;
  background: #fffefb;
}
.msg-head {
  display: flex;
  align-items: flex-start;
  gap: 20rpx;
}
.msg-icon {
  width: 76rpx;
  height: 76rpx;
  border-radius: 20rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30rpx;
  font-weight: 700;
  flex-shrink: 0;
}
.ic-indigo {
  background: #18181b;
  color: #fbbf24;
}
.ic-amber {
  background: #fef3c7;
  color: #b45309;
}
.ic-emerald {
  background: #ecfdf5;
  color: #059669;
}
.ic-sky {
  background: #f0fdfa;
  color: #0f766e;
}
.ic-slate {
  background: #f4f4f5;
  color: #52525b;
}
.msg-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 10rpx;
}
.unread-dot {
  width: 14rpx;
  height: 14rpx;
  border-radius: 50%;
  background: #d97706;
  flex-shrink: 0;
}
.msg-title {
  font-size: 30rpx;
  font-weight: 600;
  color: #18181b;
}
.msg-time {
  font-size: 22rpx;
  color: #9a9aa3;
  flex-shrink: 0;
}
.msg-content {
  margin-top: 10rpx;
  font-size: 26rpx;
  color: #52525b;
  line-height: 1.55;
}
.msg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 18rpx;
  padding-top: 16rpx;
  border-top: 1rpx solid #efeff2;
  flex-wrap: wrap;
  gap: 12rpx;
}
.channel-tags {
  display: flex;
  gap: 10rpx;
}
.mini-action {
  padding: 10rpx 22rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.mini-action.primary {
  background: linear-gradient(135deg, #18181b 0%, #2b2b31 100%);
  color: #fbbf24;
}
.mini-action.ghost {
  background: #fffbeb;
  color: #b45309;
  border: 1rpx solid #fde68a;
}
.mini-action.danger {
  background: #fef2f2;
  color: #dc2626;
}
.load-more {
  text-align: center;
  color: #71717a;
  font-size: 26rpx;
  padding: 20rpx 0 40rpx;
}
</style>

<template>
  <view class="page contacts-page">
    <view class="hero-card">
      <view class="hero-badge">手机通讯录发现好友</view>
      <view class="hero-title">读取手机联系人，一键加好友</view>
      <view class="hero-desc">
        仅即时比对手机号识别已注册拾光集的好友，服务端不存储通讯录原文，保护你与联系人的隐私。
      </view>
      <view class="hero-cap">当前支持：{{ capability.label }}</view>

      <view class="hero-actions">
        <view class="btn-17" @click="readNativeOrPicker">
          <view class="text-container">
            <text class="text">{{
              reading ? '读取匹配中...' : '读取手机通讯录'
            }}</text>
          </view>
        </view>
        <view class="hero-sub-row">
          <view class="btn-17 flex-1" @click="triggerFileImport">
            <view class="text-container">
              <text class="text">导入 .vcf / .csv</text>
            </view>
          </view>
          <view class="btn-17 flex-1" @click="showManual = !showManual">
            <view class="text-container">
              <text class="text">{{
                showManual ? '收起手动粘贴' : '粘贴手机号匹配'
              }}</text>
            </view>
          </view>
        </view>
      </view>
    </view>

    <!-- H5 隐藏文件选择器，用于导入手机导出的 .vcf / .csv 通讯录 -->
    <!-- #ifdef H5 -->
    <input
      ref="fileInputRef"
      type="file"
      accept=".vcf,.csv,.txt,text/vcard,text/x-vcard"
      style="display: none"
      @change="onFileSelected"
    />
    <!-- #endif -->

    <view v-if="showManual" class="card">
      <view class="row-between">
        <text class="title">批量输入或粘贴联系人</text>
        <text class="btn-text" @click="fillSample">填入示例</text>
      </view>
      <view class="muted mt-s">
        每行一位联系人，支持「姓名 手机号」或直接粘贴纯手机号（自动识别 +86、空格和横杠）
      </view>
      <textarea
        v-model="manualText"
        class="textarea mt manual-area"
        placeholder="例如：&#10;张三 13800000000&#10;李四 138-0000-2020"
        maxlength="3000"
      />
      <view class="btn-17 mt" @click="matchFromManual">
        <view class="text-container">
          <text class="text">{{
            reading ? '匹配中...' : '开始匹配已注册好友'
          }}</text>
        </view>
      </view>
    </view>

    <view v-if="results.length > 0" class="card stats-card">
      <view class="stats-row">
        <view class="stat-box">
          <view class="stat-num">{{ results.length }}</view>
          <view class="stat-label">读取联系人</view>
        </view>
        <view class="stat-sep"></view>
        <view class="stat-box">
          <view class="stat-num accent">{{ registeredList.length }}</view>
          <view class="stat-label">已注册用户</view>
        </view>
        <view class="stat-sep"></view>
        <view class="stat-box">
          <view class="stat-num muted-num">{{ unregisteredList.length }}</view>
          <view class="stat-label">未注册</view>
        </view>
      </view>
      <input
        v-model="keyword"
        class="input mt"
        placeholder="按通讯录姓名、昵称或手机号筛选"
      />
    </view>

    <view v-if="filteredRegistered.length > 0" class="card">
      <view class="row-between mb-s">
        <text class="title">已注册，可添加为好友</text>
        <text class="tag info">{{ filteredRegistered.length }} 人</text>
      </view>
      <view
        v-for="item in filteredRegistered"
        :key="item.normalizedPhone"
        class="contact-row"
      >
        <view class="avatar reg">
          {{ (item.contactName || item.nickname || '友').slice(0, 1) }}
        </view>
        <view class="contact-main">
          <view class="contact-name">{{ item.contactName }}</view>
          <view class="contact-sub">
            拾光集：{{ item.nickname || '用户' + item.userId }} · {{ item.phone }}
          </view>
        </view>
        <view
          v-if="item.relationStatus === 'NONE'"
          class="btn-17 xs"
          @click="addFromContact(item)"
        >
          <view class="text-container"><text class="text">添加好友</text></view>
        </view>
        <view
          v-else-if="item.relationStatus === 'PENDING_RECEIVED'"
          class="btn-17 xs"
          @click="acceptFromContact(item)"
        >
          <view class="text-container"><text class="text">同意申请</text></view>
        </view>
        <text
          v-else-if="item.relationStatus === 'PENDING_SENT'"
          class="tag warn"
        >
          已申请
        </text>
        <text v-else class="tag ok">已是好友</text>
      </view>
    </view>

    <view v-if="filteredUnregistered.length > 0" class="card">
      <view class="row-between mb-s">
        <text class="title">未注册联系人</text>
        <text class="tag">{{ filteredUnregistered.length }} 人</text>
      </view>
      <view
        v-for="item in filteredUnregistered"
        :key="item.normalizedPhone"
        class="contact-row"
      >
        <view class="avatar unreg">
          {{ (item.contactName || '联').slice(0, 1) }}
        </view>
        <view class="contact-main">
          <view class="contact-name">{{ item.contactName }}</view>
          <view class="contact-sub">{{ item.phone }} · 暂未注册</view>
        </view>
        <view class="btn-17 xs" @click="inviteContact(item)">
          <view class="text-container"><text class="text">复制邀请</text></view>
        </view>
      </view>
    </view>

    <view v-if="hasMatched && results.length === 0" class="card">
      <view class="empty">未识别到有效的 11 位手机号码</view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { friendApi } from '@/api/friend';
import {
  getContactCapability,
  parseContactText,
  readPhoneContacts
} from '@/services/contacts';
import { getUser, requireLogin } from '@/utils/auth';

const capability = getContactCapability();
const reading = ref(false);
const showManual = ref(capability.mode === 'import');
const manualText = ref('');
const keyword = ref('');
const results = ref([]);
const hasMatched = ref(false);
const fileInputRef = ref(null);
const me = ref(getUser() || {});

const registeredList = computed(() => results.value.filter((x) => x.registered));
const unregisteredList = computed(() =>
  results.value.filter((x) => !x.registered)
);

function matchesKeyword(item) {
  const kw = keyword.value.trim().toLowerCase();
  if (!kw) return true;
  return (
    String(item.contactName || '').toLowerCase().includes(kw) ||
    String(item.nickname || '').toLowerCase().includes(kw) ||
    String(item.normalizedPhone || '').includes(kw) ||
    String(item.phone || '').includes(kw)
  );
}

const filteredRegistered = computed(() =>
  registeredList.value.filter(matchesKeyword)
);
const filteredUnregistered = computed(() =>
  unregisteredList.value.filter(matchesKeyword)
);

async function matchContactList(contacts) {
  if (!requireLogin()) return;
  if (!contacts || contacts.length === 0) {
    uni.showToast({ title: '未提取到有效手机号', icon: 'none' });
    return;
  }
  reading.value = true;
  try {
    const matched = await friendApi.matchContacts(contacts);
    results.value = matched || [];
    hasMatched.value = true;
    const regCount = results.value.filter((x) => x.registered).length;
    uni.showToast({
      title: `已读取 ${results.value.length} 人，匹配 ${regCount} 位已注册好友`,
      icon: 'none',
      duration: 2400
    });
  } finally {
    reading.value = false;
  }
}

async function readNativeOrPicker() {
  if (reading.value) return;
  reading.value = true;
  try {
    const res = await readPhoneContacts();
    reading.value = false;
    if (res.mode === 'fallback') {
      showManual.value = true;
      uni.showToast({
        title: 'H5 桌面端请导入 .vcf 文件或粘贴手机号匹配',
        icon: 'none',
        duration: 2600
      });
      return;
    }
    await matchContactList(res.contacts);
  } catch (e) {
    reading.value = false;
    showManual.value = true;
    uni.showToast({ title: e.message || '读取通讯录失败', icon: 'none' });
  }
}

function triggerFileImport() {
  // #ifdef H5
  if (fileInputRef.value) {
    fileInputRef.value.value = '';
    fileInputRef.value.click();
    return;
  }
  // #endif
  showManual.value = true;
  uni.showToast({ title: '请直接点击「读取手机通讯录」或手动输入', icon: 'none' });
}

function onFileSelected(e) {
  const file = e && e.target && e.target.files && e.target.files[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = async (ev) => {
    const text = String((ev && ev.target && ev.target.result) || '');
    const contacts = parseContactText(text);
    if (contacts.length === 0) {
      uni.showToast({ title: '文件中未识别到有效手机号', icon: 'none' });
      return;
    }
    await matchContactList(contacts);
  };
  reader.readAsText(file, 'utf-8');
}

function fillSample() {
  manualText.value =
    '系统管理员 13800000000\n同学小李 138-0000-2020\n未注册联系人 13900009999';
}

async function matchFromManual() {
  const contacts = parseContactText(manualText.value);
  if (contacts.length === 0) {
    uni.showToast({ title: '请输入至少一个有效 11 位手机号', icon: 'none' });
    return;
  }
  await matchContactList(contacts);
}

async function addFromContact(item) {
  await friendApi.request(item.userId);
  item.relationStatus = 'PENDING_SENT';
  uni.showToast({ title: `已向 ${item.contactName} 发送申请`, icon: 'success' });
}

async function acceptFromContact(item) {
  if (!item.friendshipId) return;
  await friendApi.accept(item.friendshipId);
  item.relationStatus = 'FRIEND';
  uni.showToast({ title: '已同意好友申请', icon: 'success' });
}

function inviteContact(item) {
  const text = `我正在使用「拾光集」管理日程和同步忙闲，下载后搜索我的用户 ID：${me.value.id || ''} 即可加我为好友！`;
  uni.setClipboardData({
    data: text,
    success: () =>
      uni.showToast({
        title: `已复制给 ${item.contactName} 的邀请文案`,
        icon: 'none'
      })
  });
}
</script>

<style scoped>
.hero-card {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 30rpx 26rpx;
  margin-bottom: 28rpx;
  box-shadow: 6px 6px 0 #000;
}
.hero-badge {
  display: inline-flex;
  padding: 6rpx 18rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 22rpx;
  font-weight: 700;
}
.hero-title {
  margin-top: 16rpx;
  font-family: var(--font-display);
  font-size: 36rpx;
  font-weight: 800;
  color: #000;
}
.hero-desc {
  margin-top: 10rpx;
  font-size: 24rpx;
  line-height: 1.55;
  color: #4b5563;
}
.hero-cap {
  margin-top: 12rpx;
  font-size: 22rpx;
  color: #4b5563;
  font-weight: 500;
}
.hero-actions {
  margin-top: 24rpx;
}
.hero-sub-row {
  display: flex;
  gap: 14rpx;
  margin-top: 14rpx;
}
.manual-area {
  height: 180rpx;
}
.stats-card {
  padding: 24rpx 28rpx;
}
.stats-row {
  display: flex;
  align-items: center;
}
.stat-box {
  flex: 1;
  text-align: center;
}
.stat-num {
  font-family: var(--font-display);
  font-size: 40rpx;
  font-weight: 800;
  color: #000;
}
.stat-num.accent {
  color: #06c755;
}
.stat-num.muted-num {
  color: #4b5563;
}
.stat-label {
  font-size: 22rpx;
  color: #4b5563;
  margin-top: 4rpx;
}
.stat-sep {
  width: 2rpx;
  height: 44rpx;
  background: #000;
}
.mb-s {
  margin-bottom: 10rpx;
}
.contact-row {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.12);
}
.contact-row:last-child {
  border-bottom: none;
}
.avatar {
  width: 78rpx;
  height: 78rpx;
  border-radius: 0;
  border: 2px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30rpx;
  font-weight: 800;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.avatar.reg {
  background: #ffffff;
  color: #000;
}
.avatar.unreg {
  background: #ffffff;
  color: #4b5563;
}
.contact-main {
  flex: 1;
  min-width: 0;
}
.contact-name {
  font-size: 30rpx;
  font-weight: 700;
  color: #000;
}
.contact-sub {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #4b5563;
}
.contact-row .btn-17 {
  flex-shrink: 0;
}
</style>

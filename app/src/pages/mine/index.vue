<template>
  <view class="page mine-page">
    <view class="profile-card">
      <view class="avatar">{{ (user.nickname || 'U').slice(0, 1) }}</view>
      <view class="profile-main">
        <view class="row gap-xs">
          <text class="name">{{ user.nickname || '未设置昵称' }}</text>
          <text class="role-badge">{{
            user.role === 1 ? '管理员' : '普通用户'
          }}</text>
        </view>
        <view class="profile-meta" @click="copyId">
          ID：{{ user.id || '-' }}（点此复制）
        </view>
        <view class="profile-meta">{{ maskPhone(user.phone) }}</view>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">消息推送</text>
    </view>
    <view class="card group">
      <view class="cell" @click="go('/pages/message/index')">
        <view class="cell-icon ic-indigo">推</view>
        <view class="cell-main">
          <view class="cell-title">消息与推送中心</view>
          <view class="cell-desc">
            好友分享行程、日程提醒、授权变更与通道状态
          </view>
        </view>
        <text v-if="unreadTotal > 0" class="badge-dot">{{
          unreadTotal > 99 ? '99+' : unreadTotal
        }}</text>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">免打扰</text>
    </view>
    <view class="card group">
      <view class="cell quiet-cell">
        <view class="cell-icon ic-amber">静</view>
        <view class="cell-main">
          <view class="cell-title">免打扰时段</view>
          <view class="cell-desc">该时段内的提醒将顺延到结束后推送</view>
        </view>
        <view class="quiet-times">
          <view class="time-pill" @click="openQuietPicker('start')">
            {{ quietStart || '开始' }}
          </view>
          <text class="quiet-dash">—</text>
          <view class="time-pill" @click="openQuietPicker('end')">
            {{ quietEnd || '结束' }}
          </view>
        </view>
      </view>
      <view class="cell quiet-switch-cell">
        <view class="cell-icon ic-slate">开</view>
        <view class="cell-main">
          <view class="cell-title">免打扰设置</view>
          <view class="cell-desc">{{
            quietEnabled
              ? '已开启，时段内提醒顺延到结束后'
              : '已关闭，所有提醒正常推送'
          }}</view>
        </view>
        <switch
          :checked="quietEnabled"
          color="#d97706"
          @change="onQuietSwitch"
        />
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">通知抓取与日历</text>
    </view>
    <view class="card group">
      <view class="cell">
        <view class="cell-icon ic-sky">抓</view>
        <view class="cell-main">
          <view class="cell-title">通知抓取监听</view>
          <view class="cell-desc">默认不读取任何应用，需逐一授权</view>
        </view>
        <switch :checked="listening" color="#d97706" @change="toggleListen" />
      </view>
      <view class="cell" @click="go('/pages/capture/index')">
        <view class="cell-icon ic-emerald">记</view>
        <view class="cell-main">
          <view class="cell-title">抓取授权与记录</view>
          <view class="cell-desc">应用级开关、留痕查看与一键清空</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/calendar/index')">
        <view class="cell-icon ic-indigo">历</view>
        <view class="cell-main">
          <view class="cell-title">日历行程导入与同步</view>
          <view class="cell-desc">导入手机日历 / .ics 日历文件并双向同步</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">好友与协同</text>
    </view>
    <view class="card group">
      <view class="cell" @click="go('/pages/friend/contacts')">
        <view class="cell-icon ic-indigo">通</view>
        <view class="cell-main">
          <view class="cell-title">手机通讯录加好友</view>
          <view class="cell-desc">读取联系人快速匹配已注册好友</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/grant/index')">
        <view class="cell-icon ic-emerald">权</view>
        <view class="cell-main">
          <view class="cell-title">授权管理</view>
          <view class="cell-desc">两级授权、临时共享与撤回</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/share/create')">
        <view class="cell-icon ic-sky">享</view>
        <view class="cell-main">
          <view class="cell-title">分享我的行程</view>
          <view class="cell-desc">生成单向复制链接并直推好友</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/todo/parse')">
        <view class="cell-icon ic-amber">AI</view>
        <view class="cell-main">
          <view class="cell-title">AI 解析待办</view>
          <view class="cell-desc">粘贴文本或语音快速建待办</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">关于与安全</text>
    </view>
    <view class="card group">
      <view class="cell" @click="openPasswordModal">
        <view class="cell-icon ic-indigo">密</view>
        <view class="cell-main">
          <view class="cell-title">{{
            user.hasPassword ? '修改登录密码' : '设置登录密码'
          }}</view>
          <view class="cell-desc">设置密码后可配合「记住密码」快速登录</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="checkUpdate">
        <view class="cell-icon ic-slate">更</view>
        <view class="cell-main">
          <view class="cell-title">检查版本更新</view>
          <view class="cell-desc">当前版本 v{{ appVersion }} · 支持自动更新</view>
        </view>
        <text v-if="hasNewVersion" class="badge-dot">新</text>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="logout" @click="logout">退出登录</view>

    <view v-if="pwdModalVisible" class="pwd-mask" @click="pwdModalVisible = false">
      <view class="pwd-dialog" @click.stop>
        <view class="pwd-title">{{
          user.hasPassword ? '修改登录密码' : '设置登录密码'
        }}</view>
        <view v-if="user.hasPassword" class="field mt">
          <text class="label">原密码</text>
          <input
            v-model="pwdForm.oldPassword"
            class="input"
            :password="true"
            placeholder="请输入原密码"
          />
        </view>
        <view class="field mt">
          <text class="label">新密码（6-32位）</text>
          <input
            v-model="pwdForm.newPassword"
            class="input"
            :password="true"
            placeholder="请输入新密码"
          />
        </view>
        <view class="row gap mt">
          <view class="btn-outline flex-1" @click="pwdModalVisible = false">
            取消
          </view>
          <view class="btn-primary flex-1" @click="submitPassword">
            保存密码
          </view>
        </view>
      </view>
    </view>

    <TimePickerModal
      v-model:visible="pickerVisible"
      :value="pickerValue"
      :title="pickerTitle"
      :presets="pickerPresets"
      @confirm="onQuietTimeConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import TimePickerModal from '@/components/TimePickerModal.vue';
import { userApi } from '@/api/user';
import {
  clearAuth,
  getUser,
  loadLoginPrefs,
  markManualLogout,
  saveLoginPrefs,
  setUser
} from '@/utils/auth';
import { closeNotify } from '@/utils/socket';
import { refreshUnreadCount, resetPushState } from '@/services/push';
import { checkForUpdates, getCurrentAppVersion } from '@/services/updater';
import { isRunning, startCapture, stopCapture } from '@/services/capture';
import { clearLocalData } from '@/services/localdb';

const user = ref(getUser() || {});
const quietStart = ref('23:00');
const quietEnd = ref('07:00');
const quietEnabled = ref(false);
const listening = ref(false);
const unreadTotal = ref(0);
const appVersion = ref('1.1.0');
const hasNewVersion = ref(false);
const pwdModalVisible = ref(false);
const pwdForm = ref({ oldPassword: '', newPassword: '' });

const pickerVisible = ref(false);
const pickerField = ref('start');

const pickerTitle = computed(() =>
  pickerField.value === 'start' ? '免打扰开始时间' : '免打扰结束时间'
);
const pickerValue = computed(() =>
  pickerField.value === 'start'
    ? quietStart.value || '23:00'
    : quietEnd.value || '07:00'
);
const pickerPresets = computed(() =>
  pickerField.value === 'start'
    ? ['21:30', '22:00', '23:00', '23:30']
    : ['06:30', '07:00', '07:30', '08:00']
);

function maskPhone(phone) {
  if (!phone || phone.length !== 11) return phone || '';
  return `${phone.slice(0, 3)}****${phone.slice(7)}`;
}

function copyId() {
  if (!user.value.id) return;
  uni.setClipboardData({
    data: String(user.value.id),
    success: () => uni.showToast({ title: '已复制用户 ID', icon: 'success' })
  });
}

async function load() {
  const [profile, counts] = await Promise.all([
    userApi.me(),
    refreshUnreadCount()
  ]);
  user.value = profile;
  setUser(profile);
  quietStart.value = profile.quietStart
    ? String(profile.quietStart).slice(0, 5)
    : '';
  quietEnd.value = profile.quietEnd ? String(profile.quietEnd).slice(0, 5) : '';
  quietEnabled.value = !!(profile.quietStart && profile.quietEnd);
  listening.value = isRunning();
  unreadTotal.value = Number((counts && counts.total) || 0);
  const ver = await getCurrentAppVersion();
  appVersion.value = ver.versionName;
  const upd = await checkForUpdates({ silent: true });
  hasNewVersion.value = !!(upd && upd.hasUpdate);
}

function checkUpdate() {
  checkForUpdates({ manual: true });
}

function openQuietPicker(field) {
  pickerField.value = field;
  pickerVisible.value = true;
}

/** 保存免打扰时段（免打扰开启时修改时间即时保存） */
async function persistQuiet() {
  if (!quietStart.value || !quietEnd.value) return;
  const updated = await userApi.update({
    quietStart: `${quietStart.value}:00`,
    quietEnd: `${quietEnd.value}:00`
  });
  user.value = updated;
  setUser(updated);
}

async function onQuietTimeConfirm(val) {
  if (pickerField.value === 'start') {
    quietStart.value = val;
  } else {
    quietEnd.value = val;
  }
  if (quietEnabled.value) {
    if (!quietStart.value) quietStart.value = '23:00';
    if (!quietEnd.value) quietEnd.value = '07:00';
    await persistQuiet();
    uni.showToast({ title: '免打扰时段已更新', icon: 'none' });
  }
}

/** 免打扰设置开关：开=开启免打扰并保存时段；关=关闭免打扰并清空时段 */
async function onQuietSwitch(e) {
  const on = !!e.detail.value;
  if (on) {
    if (!quietStart.value) quietStart.value = '23:00';
    if (!quietEnd.value) quietEnd.value = '07:00';
    await persistQuiet();
    quietEnabled.value = true;
    uni.showToast({ title: '已开启免打扰', icon: 'success' });
  } else {
    const updated = await userApi.update({ clearQuiet: true });
    user.value = updated;
    setUser(updated);
    quietStart.value = '';
    quietEnd.value = '';
    quietEnabled.value = false;
    uni.showToast({ title: '已关闭免打扰', icon: 'success' });
  }
}

function toggleListen(e) {
  if (e.detail.value) {
    startCapture();
    listening.value = true;
    uni.showToast({ title: '已开启监听', icon: 'none' });
  } else {
    stopCapture();
    listening.value = false;
    uni.showToast({ title: '已关闭监听', icon: 'none' });
  }
}

function openPasswordModal() {
  pwdForm.value = { oldPassword: '', newPassword: '' };
  pwdModalVisible.value = true;
}

async function submitPassword() {
  const newPwd = String(pwdForm.value.newPassword || '').trim();
  if (newPwd.length < 6 || newPwd.length > 32) {
    uni.showToast({ title: '新密码需为 6-32 位', icon: 'none' });
    return;
  }
  await userApi.setPassword({
    oldPassword: pwdForm.value.oldPassword,
    newPassword: newPwd
  });
  user.value = { ...user.value, hasPassword: true };
  setUser(user.value);
  const prefs = loadLoginPrefs();
  if (prefs.rememberPassword) {
    saveLoginPrefs({ ...prefs, phone: user.value.phone || prefs.phone, password: newPwd });
  }
  pwdModalVisible.value = false;
  uni.showToast({ title: '登录密码设置成功', icon: 'success' });
}

function go(url) {
  uni.navigateTo({ url });
}

async function logout() {
  const res = await uni.showModal({
    title: '退出登录',
    content: '确定退出当前账号？'
  });
  if (!res.confirm) return;
  await userApi.logout().catch(() => {});
  closeNotify();
  resetPushState();
  await clearLocalData();
  markManualLogout();
  clearAuth();
  uni.reLaunch({ url: '/pages/login/index' });
}

onShow(load);
</script>

<style scoped>
.mine-page {
  padding-top: 20rpx;
}
.profile-card {
  display: flex;
  align-items: center;
  padding: 32rpx 28rpx;
  border-radius: 26rpx;
  background: linear-gradient(145deg, #141417 0%, #24242a 100%);
  color: #ffffff;
  margin-bottom: 12rpx;
  box-shadow: 0 14rpx 34rpx rgba(24, 24, 27, 0.22);
}
.avatar {
  width: 108rpx;
  height: 108rpx;
  border-radius: 50%;
  background: rgba(251, 191, 36, 0.14);
  border: 3rpx solid rgba(251, 191, 36, 0.55);
  color: #fbbf24;
  font-size: 42rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 24rpx;
  flex-shrink: 0;
}
.profile-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 12rpx;
}
.name {
  font-size: 36rpx;
  font-weight: 700;
  color: #ffffff;
}
.role-badge {
  padding: 4rpx 14rpx;
  border-radius: 999rpx;
  background: rgba(251, 191, 36, 0.18);
  border: 1rpx solid rgba(251, 191, 36, 0.35);
  color: #fbbf24;
  font-size: 20rpx;
}
.profile-meta {
  margin-top: 8rpx;
  font-size: 24rpx;
  color: rgba(255, 255, 255, 0.72);
}
.group {
  padding: 4rpx 26rpx;
}
.cell-icon {
  width: 64rpx;
  height: 64rpx;
  border-radius: 18rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26rpx;
  font-weight: 700;
  margin-right: 20rpx;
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
.quiet-cell {
  align-items: center;
}
.quiet-cell .cell-main {
  padding-right: 16rpx;
}
.quiet-switch-cell {
  align-items: center;
}
.quiet-times {
  display: flex;
  align-items: center;
  gap: 10rpx;
  flex-shrink: 0;
}
.time-pill {
  min-width: 108rpx;
  height: 66rpx;
  padding: 0 18rpx;
  background: #fffbeb;
  border: 1rpx solid #fde68a;
  border-radius: 14rpx;
  font-size: 25rpx;
  font-weight: 600;
  color: #b45309;
  display: flex;
  align-items: center;
  justify-content: center;
}
.quiet-dash {
  color: #a1a1aa;
  font-size: 24rpx;
}
.logout {
  margin: 36rpx 0 60rpx;
  height: 92rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #ffffff;
  border: 1rpx solid #fee2e2;
  border-radius: 22rpx;
  color: #dc2626;
  font-size: 30rpx;
  font-weight: 600;
}
.pwd-mask {
  position: fixed;
  inset: 0;
  z-index: 999;
  background: rgba(17, 17, 20, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40rpx;
}
.pwd-dialog {
  width: 100%;
  max-width: 620rpx;
  background: #ffffff;
  border-radius: 26rpx;
  padding: 34rpx 32rpx;
  box-shadow: 0 24rpx 60rpx rgba(0, 0, 0, 0.25);
}
.pwd-title {
  font-size: 32rpx;
  font-weight: 700;
  color: #18181b;
}
</style>

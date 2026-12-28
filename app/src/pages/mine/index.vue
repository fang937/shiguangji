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
        <view class="cell-icon ic-green"><view class="li-icon li-sm li-bell-green"></view></view>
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
      <view class="cell quiet-cell" @click="openQuietModal">
        <view class="cell-icon ic-amber"><view class="li-icon li-sm li-moon"></view></view>
        <view class="cell-main">
          <view class="row gap-xs">
            <view class="cell-title">免打扰时段</view>
            <text v-if="quietRule.enabled" class="tag info">{{ quietModeLabel }}</text>
          </view>
          <view class="cell-desc tabular">{{ quietSummaryText }}</view>
        </view>
        <view class="quiet-cal-btn" @click.stop="openQuietModal">
          <view class="li-icon li-sm li-calendar-black"></view>
        </view>
      </view>
      <view class="cell quiet-switch-cell">
        <view class="cell-icon ic-gray"><view class="li-icon li-sm li-toggle"></view></view>
        <view class="cell-main">
          <view class="cell-title">免打扰设置</view>
          <view class="cell-desc">{{
            quietRule.enabled
              ? '已开启，时段内提醒静默顺延'
              : '已关闭，所有提醒正常推送'
          }}</view>
        </view>
        <CubicSwitch :checked="quietRule.enabled" @change="onQuietSwitch" />
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">通知抓取与日历</text>
    </view>
    <view class="card group">
      <view class="cell">
        <view class="cell-icon ic-sky"><view class="li-icon li-sm li-radar"></view></view>
        <view class="cell-main">
          <view class="cell-title">通知抓取监听</view>
          <view class="cell-desc">默认不读取任何应用，需逐一授权</view>
        </view>
        <CubicSwitch :checked="listening" @change="toggleListen" />
      </view>
      <view class="cell" @click="go('/pages/capture/index')">
        <view class="cell-icon ic-green"><view class="li-icon li-sm li-doc"></view></view>
        <view class="cell-main">
          <view class="cell-title">抓取授权与记录</view>
          <view class="cell-desc">应用级开关、留痕查看与一键清空</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/calendar/index')">
        <view class="cell-icon ic-blue"><view class="li-icon li-sm li-calendar"></view></view>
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
        <view class="cell-icon ic-green"><view class="li-icon li-sm li-contacts"></view></view>
        <view class="cell-main">
          <view class="cell-title">手机通讯录加好友</view>
          <view class="cell-desc">读取联系人快速匹配已注册好友</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/grant/index')">
        <view class="cell-icon ic-sky"><view class="li-icon li-sm li-shield-blue"></view></view>
        <view class="cell-main">
          <view class="cell-title">授权管理</view>
          <view class="cell-desc">两级授权、临时共享与撤回</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/share/create')">
        <view class="cell-icon ic-sky"><view class="li-icon li-sm li-share"></view></view>
        <view class="cell-main">
          <view class="cell-title">分享我的行程</view>
          <view class="cell-desc">生成单向复制链接并直推好友</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/todo/parse')">
        <view class="cell-icon ic-green"><view class="li-icon li-sm li-spark"></view></view>
        <view class="cell-main">
          <view class="cell-title">语音 / AI 解析</view>
          <view class="cell-desc">语音连说多条日程或粘贴文本自动拆分建单</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">关于与安全</text>
    </view>
    <view class="card group">
      <view class="cell" @click="openPasswordModal">
        <view class="cell-icon ic-gray"><view class="li-icon li-sm li-lock"></view></view>
        <view class="cell-main">
          <view class="cell-title">{{
            user.hasPassword ? '修改登录密码' : '设置登录密码'
          }}</view>
          <view class="cell-desc">配合「记住密码」快速登录</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="checkUpdate">
        <view class="cell-icon ic-green"><view class="li-icon li-sm li-refresh"></view></view>
        <view class="cell-main">
          <view class="cell-title">检查版本更新</view>
          <view class="cell-desc">当前版本 v{{ appVersion }} · 支持自动更新</view>
        </view>
        <text v-if="hasNewVersion" class="badge-dot">新</text>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="fancy logout-btn" @click="logout">
      <view class="top-key"></view>
      <text class="text">退出登录</text>
      <view class="bottom-key-1"></view>
      <view class="bottom-key-2"></view>
    </view>

    <view v-if="logoutVisible" class="pwd-mask" @click="logoutVisible = false">
      <view class="pwd-dialog" @click.stop>
        <view class="pwd-title">退出登录</view>
        <view class="confirm-text">
          确定退出当前账号？退出后本机缓存与消息推送将一并关闭。
        </view>
        <view class="row gap mt">
          <view class="btn-17 flex-1" @click="logoutVisible = false">
            <view class="text-container"><text class="text">取消</text></view>
          </view>
          <view class="btn-17 flex-1" @click="confirmLogout">
            <view class="text-container"><text class="text">确定退出</text></view>
          </view>
        </view>
      </view>
    </view>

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
          <view class="btn-17 flex-1" @click="pwdModalVisible = false">
            <view class="text-container"><text class="text">取消</text></view>
          </view>
          <view class="btn-17 flex-1" @click="submitPassword">
            <view class="text-container"><text class="text">保存密码</text></view>
          </view>
        </view>
      </view>
    </view>

    <DateTimeRangeModal
      v-model:visible="quietModalVisible"
      title="设置免打扰时间"
      :modes="['daily', 'day_time_range', 'multi_day_range']"
      :allow-multi-day-sub-mode="true"
      preset-type="quiet"
      :value="quietModalValue"
      @confirm="onQuietModalConfirm"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import DateTimeRangeModal from '@/components/DateTimeRangeModal.vue';
import CubicSwitch from '@/components/CubicSwitch.vue';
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
import {
  clearQuietRule,
  defaultQuietRule,
  formatQuietModeLabel,
  formatQuietSummary,
  loadQuietRule,
  saveQuietRule
} from '@/services/quietHours';
import { checkForUpdates, getCurrentAppVersion } from '@/services/updater';
import { isRunning, startCapture, stopCapture } from '@/services/capture';
import { clearLocalData } from '@/services/localdb';
import { today } from '@/utils/format';

const user = ref(getUser() || {});
const quietRule = ref(defaultQuietRule());
const quietModalVisible = ref(false);
const listening = ref(false);
const unreadTotal = ref(0);
const appVersion = ref('1.3.4');
const hasNewVersion = ref(false);
const pwdModalVisible = ref(false);
const logoutVisible = ref(false);
const pwdForm = ref({ oldPassword: '', newPassword: '' });

const quietModeLabel = computed(() => formatQuietModeLabel(quietRule.value.mode));
const quietSummaryText = computed(() => formatQuietSummary(quietRule.value));
const quietModalValue = computed(() => {
  const r = quietRule.value;
  let modalMode = 'daily';
  let multiDayRepeatDaily = false;
  if (r.mode === 'single_day') modalMode = 'day_time_range';
  else if (r.mode === 'multi_day_continuous') {
    modalMode = 'multi_day_range';
    multiDayRepeatDaily = false;
  } else if (r.mode === 'multi_day_daily') {
    modalMode = 'multi_day_range';
    multiDayRepeatDaily = true;
  }
  return {
    mode: modalMode,
    startDate: r.startDate || today(),
    endDate: r.endDate || r.startDate || today(),
    startTime: r.startTime || '23:00',
    endTime: r.endTime || '07:00',
    multiDayRepeatDaily
  };
});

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
  quietRule.value = loadQuietRule(profile);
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

function openQuietModal() {
  quietModalVisible.value = true;
}

async function persistQuietRule(rule) {
  const payload = {
    quietStart: `${rule.startTime}:00`,
    quietEnd: `${rule.endTime}:00`,
    quietMode: rule.mode || 'daily',
    quietStartDate: rule.mode === 'daily' ? null : rule.startDate || null,
    quietEndDate:
      rule.mode === 'multi_day_continuous' || rule.mode === 'multi_day_daily'
        ? rule.endDate || rule.startDate || null
        : null
  };
  const updated = await userApi.update(payload);
  user.value = updated;
  setUser(updated);
  saveQuietRule(updated.id || user.value.id, rule);
  quietRule.value = { ...rule };
}

async function onQuietModalConfirm(payload) {
  let mode = 'daily';
  if (payload.mode === 'day_time_range') mode = 'single_day';
  else if (payload.mode === 'multi_day_range') {
    mode = payload.multiDayRepeatDaily ? 'multi_day_daily' : 'multi_day_continuous';
  }
  const nextRule = {
    enabled: true,
    mode,
    startDate: mode === 'daily' ? '' : payload.startDate,
    endDate: mode === 'daily' ? '' : payload.endDate || payload.startDate,
    startTime: payload.startTime || '23:00',
    endTime: payload.endTime || '07:00'
  };
  await persistQuietRule(nextRule);
  uni.showToast({ title: '免打扰规则已保存', icon: 'success' });
}

async function onQuietSwitch(value) {
  const on = !!value;
  if (on) {
    const nextRule = {
      ...quietRule.value,
      enabled: true,
      mode: quietRule.value.mode || 'daily',
      startTime: quietRule.value.startTime || '23:00',
      endTime: quietRule.value.endTime || '07:00'
    };
    await persistQuietRule(nextRule);
    uni.showToast({ title: '已开启免打扰', icon: 'success' });
  } else {
    const updated = await userApi.update({ clearQuiet: true });
    user.value = updated;
    setUser(updated);
    clearQuietRule(updated.id || user.value.id);
    quietRule.value = defaultQuietRule();
    uni.showToast({ title: '已关闭免打扰', icon: 'success' });
  }
}

function toggleListen(value) {
  if (value) {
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
  logoutVisible.value = true;
}

async function confirmLogout() {
  logoutVisible.value = false;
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
  padding-top: 16rpx;
}
.profile-card {
  display: flex;
  align-items: center;
  padding: 30rpx 26rpx;
  border-radius: 0;
  background: #ffffff;
  border: 3px solid #000;
  margin-bottom: 28rpx;
  box-shadow: 6px 6px 0 #000;
}
.avatar {
  width: 108rpx;
  height: 108rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  color: #000;
  font-size: 42rpx;
  font-weight: 800;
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
  font-family: var(--font-display);
  font-size: 36rpx;
  font-weight: 800;
  color: #000;
}
.role-badge {
  padding: 4rpx 14rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 20rpx;
  font-weight: 700;
}
.profile-meta {
  margin-top: 6rpx;
  font-size: 24rpx;
  color: #4b5563;
}
.group {
  padding: 4rpx 24rpx;
}
.cell-icon {
  width: 64rpx;
  height: 64rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.ic-green,
.ic-amber,
.ic-sky,
.ic-blue,
.ic-gray {
  background: #ffffff;
}
.quiet-cell {
  align-items: center;
}
.quiet-cell .cell-main {
  padding-right: 14rpx;
}
.quiet-switch-cell {
  align-items: center;
}
.quiet-cal-btn {
  width: 66rpx;
  height: 66rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  box-shadow: 3px 3px 0 #000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.fancy {
  background-color: transparent;
  border: 2px solid #000;
  border-radius: 0;
  box-sizing: border-box;
  color: #fff;
  cursor: pointer;
  display: block;
  width: -webkit-fit-content;
  width: fit-content;
  max-width: 100%;
  font-weight: 700;
  letter-spacing: 0.05em;
  margin: 0;
  outline: none;
  overflow: visible;
  padding: 1.25em 2em;
  position: relative;
  text-align: center;
  text-decoration: none;
  transition: all 0.3s ease-in-out;
  user-select: none;
  font-size: 13px;
}
.fancy::before {
  content: ' ';
  width: 1.5625rem;
  height: 2px;
  background: #000;
  top: 50%;
  left: 1.5em;
  position: absolute;
  transform: translateY(-50%);
  transform-origin: center;
  transition: background 0.3s linear, width 0.3s linear;
}
.fancy .text {
  font-size: 1.125em;
  line-height: 1.33333em;
  padding-left: 2em;
  display: block;
  text-align: left;
  transition: all 0.3s ease-in-out;
  text-transform: uppercase;
  text-decoration: none;
  color: #000;
}
.fancy .top-key {
  height: 2px;
  width: 1.5625rem;
  top: -2px;
  left: 0.625rem;
  position: absolute;
  background: #f5f6f8;
  transition: width 0.5s ease-out, left 0.3s ease-out;
}
.fancy .bottom-key-1 {
  height: 2px;
  width: 1.5625rem;
  right: 1.875rem;
  bottom: -2px;
  position: absolute;
  background: #f5f6f8;
  transition: width 0.5s ease-out, right 0.3s ease-out;
}
.fancy .bottom-key-2 {
  height: 2px;
  width: 0.625rem;
  right: 0.625rem;
  bottom: -2px;
  position: absolute;
  background: #f5f6f8;
  transition: width 0.5s ease-out, right 0.3s ease-out;
}
.fancy:hover {
  color: #ffffff;
  background: #000;
}
.fancy:hover::before {
  width: 0.9375rem;
  background: #ffffff;
}
.fancy:hover .text {
  color: #ffffff;
  padding-left: 1.5em;
}
.fancy:hover .top-key {
  left: -2px;
  width: 0;
}
.fancy:hover .bottom-key-1,
.fancy:hover .bottom-key-2 {
  right: 0;
  width: 0;
}
.logout-btn {
  margin: 44rpx auto 70rpx;
}
.pwd-mask {
  position: fixed;
  inset: 0;
  z-index: 999;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40rpx;
}
.pwd-dialog {
  width: 100%;
  max-width: 620rpx;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 34rpx 32rpx;
  box-shadow: 8px 8px 0 #000;
}
.pwd-title {
  font-family: var(--font-display);
  font-size: 32rpx;
  font-weight: 800;
  color: #000;
}
.confirm-text {
  margin-top: 18rpx;
  font-size: 26rpx;
  line-height: 1.6;
  color: #4b5563;
}
</style>

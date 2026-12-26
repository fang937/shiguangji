<template>
  <view class="login">
    <view class="hero">
      <view class="hero-orb orb-1"></view>
      <view class="hero-orb orb-2"></view>
      <view class="brand">
        <view class="brand-logo">拾</view>
        <view class="brand-name">拾光集</view>
        <view class="brand-desc">AI 智能行程协同 · 学习通课表 · 实时推送</view>
      </view>
    </view>

    <view class="panel">
      <view class="login-tabs">
        <view
          class="tab-item"
          :class="{ active: mode === 'code' }"
          @click="mode = 'code'"
        >
          验证码登录 / 注册
        </view>
        <view
          class="tab-item"
          :class="{ active: mode === 'password' }"
          @click="mode = 'password'"
        >
          密码登录
        </view>
      </view>

      <view class="field">
        <text class="label">手机号</text>
        <input
          v-model="phone"
          class="input"
          type="number"
          maxlength="11"
          placeholder="请输入 11 位手机号"
        />
      </view>

      <view v-if="mode === 'code'">
        <view class="field">
          <text class="label">验证码</text>
          <view class="code-row">
            <input
              v-model="code"
              class="input flex-1"
              type="number"
              maxlength="6"
              placeholder="6 位验证码"
            />
            <view
              class="code-btn"
              :class="{ disabled: sending }"
              @click="sendCode"
            >
              {{ sending ? '发送中' : '获取验证码' }}
            </view>
          </view>
        </view>

        <view v-if="devCode" class="dev-tip">
          演示验证码：<text class="dev-code">{{ devCode }}</text> 已自动填入
        </view>

        <view class="field">
          <text class="label">顺便设置登录密码（选填，6-32位）</text>
          <input
            v-model="initPassword"
            class="input"
            :password="true"
            maxlength="32"
            placeholder="留空则跳过，设置后下次可直接密码登录"
          />
        </view>
      </view>

      <view v-else>
        <view class="field">
          <text class="label">登录密码</text>
          <input
            v-model="password"
            class="input"
            :password="true"
            maxlength="32"
            placeholder="请输入 6-32 位登录密码"
          />
        </view>
      </view>

      <view class="prefs-row">
        <view class="pref-check" @click="rememberPassword = !rememberPassword">
          <view class="check-dot" :class="{ checked: rememberPassword }">
            {{ rememberPassword ? '✓' : '' }}
          </view>
          <text class="pref-text">记住密码</text>
        </view>
        <view class="pref-check" @click="autoLogin = !autoLogin">
          <view class="check-dot" :class="{ checked: autoLogin }">
            {{ autoLogin ? '✓' : '' }}
          </view>
          <text class="pref-text">下次自动登录（免二次登录）</text>
        </view>
      </view>

      <view class="btn-primary submit-btn" @click="login">
        {{ loading ? '登录中...' : '立即进入拾光集' }}
      </view>
    </view>

    <view class="feature-pills">
      <text class="f-pill">AI 自动排程</text>
      <text class="f-pill">学习通·课表导入</text>
      <text class="f-pill">实时消息推送</text>
    </view>

    <view class="footer">登录即表示同意《用户协议》与《隐私政策》</view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { authApi } from '@/api/auth';
import {
  loadLoginPrefs,
  saveLoginPrefs,
  setToken,
  setUser
} from '@/utils/auth';
import { connectNotify } from '@/utils/socket';
import { initPushClient } from '@/services/push';

const mode = ref('code');
const phone = ref('');
const code = ref('');
const password = ref('');
const initPassword = ref('');
const rememberPassword = ref(true);
const autoLogin = ref(true);
const sending = ref(false);
const loading = ref(false);
const devCode = ref('');

onLoad(() => {
  const prefs = loadLoginPrefs();
  if (prefs.phone) phone.value = prefs.phone;
  if (prefs.rememberPassword && prefs.password) {
    password.value = prefs.password;
    mode.value = 'password';
  }
  rememberPassword.value = prefs.phone ? !!prefs.rememberPassword : true;
  autoLogin.value = prefs.autoLogin !== false;
});

async function sendCode() {
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    uni.showToast({ title: '请输入正确的手机号', icon: 'none' });
    return;
  }
  sending.value = true;
  try {
    const data = await authApi.sendCode(phone.value);
    if (data && data.devCode) {
      devCode.value = data.devCode;
      code.value = data.devCode;
    } else {
      uni.showToast({ title: '验证码已发送', icon: 'none' });
    }
  } finally {
    sending.value = false;
  }
}

async function login() {
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    uni.showToast({ title: '请输入正确的手机号', icon: 'none' });
    return;
  }
  if (mode.value === 'code') {
    if (!code.value || code.value.length < 4) {
      uni.showToast({ title: '请输入验证码', icon: 'none' });
      return;
    }
    if (initPassword.value && initPassword.value.trim().length < 6) {
      uni.showToast({ title: '密码至少需要 6 位', icon: 'none' });
      return;
    }
  } else {
    if (!password.value || password.value.length < 6) {
      uni.showToast({ title: '请输入 6 位以上登录密码', icon: 'none' });
      return;
    }
  }

  loading.value = true;
  try {
    const pwdToSave =
      mode.value === 'password'
        ? password.value
        : initPassword.value.trim() || password.value;
    const data =
      mode.value === 'password'
        ? await authApi.loginByPassword(phone.value, password.value)
        : await authApi.login(
            phone.value,
            code.value,
            initPassword.value.trim() || undefined
          );
    setToken(data.token);
    setUser(data.user);
    saveLoginPrefs({
      phone: phone.value,
      password: pwdToSave,
      rememberPassword: rememberPassword.value,
      autoLogin: autoLogin.value
    });
    connectNotify();
    initPushClient();
    uni.switchTab({
      url: '/pages/index/index',
      fail: () => uni.reLaunch({ url: '/pages/index/index' })
    });
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login {
  min-height: 100vh;
  background: #f7f7f8;
  display: flex;
  flex-direction: column;
}
.hero {
  position: relative;
  overflow: hidden;
  background: linear-gradient(145deg, #111113 0%, #1c1c20 55%, #27272c 100%);
  padding: 112rpx 44rpx 112rpx;
  border-radius: 0 0 44rpx 44rpx;
}
.hero-orb {
  position: absolute;
  border-radius: 50%;
}
.orb-1 {
  width: 320rpx;
  height: 320rpx;
  right: -70rpx;
  top: -60rpx;
  background: radial-gradient(circle, rgba(245, 158, 11, 0.28) 0%, rgba(245, 158, 11, 0) 70%);
}
.orb-2 {
  width: 220rpx;
  height: 220rpx;
  left: -50rpx;
  bottom: -10rpx;
  background: radial-gradient(circle, rgba(251, 191, 36, 0.16) 0%, rgba(251, 191, 36, 0) 70%);
}
.brand {
  position: relative;
  z-index: 1;
}
.brand-logo {
  width: 100rpx;
  height: 100rpx;
  border-radius: 28rpx;
  background: linear-gradient(135deg, #27272a 0%, #18181b 100%);
  border: 2rpx solid rgba(251, 191, 36, 0.55);
  color: #fbbf24;
  font-size: 46rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 24rpx;
  box-shadow: 0 10rpx 28rpx rgba(0, 0, 0, 0.35);
}
.brand-name {
  font-size: 48rpx;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 3rpx;
}
.brand-desc {
  margin-top: 10rpx;
  font-size: 24rpx;
  color: rgba(255, 255, 255, 0.72);
}
.panel {
  position: relative;
  z-index: 2;
  margin: -64rpx 32rpx 0;
  background: #ffffff;
  border: 1rpx solid #e6e6ea;
  border-radius: 28rpx;
  padding: 32rpx 34rpx 36rpx;
  box-shadow: 0 18rpx 44rpx rgba(24, 24, 27, 0.08);
}
.login-tabs {
  display: flex;
  background: #f4f4f6;
  border-radius: 16rpx;
  padding: 6rpx;
  margin-bottom: 30rpx;
}
.tab-item {
  flex: 1;
  height: 70rpx;
  border-radius: 12rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26rpx;
  font-weight: 500;
  color: #71717a;
}
.tab-item.active {
  background: #18181b;
  color: #fbbf24;
  font-weight: 600;
  box-shadow: 0 4rpx 12rpx rgba(24, 24, 27, 0.16);
}
.code-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
}
.code-btn {
  width: 210rpx;
  height: 86rpx;
  border-radius: 16rpx;
  background: #fffbeb;
  border: 1rpx solid #fde68a;
  color: #b45309;
  font-size: 26rpx;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.code-btn.disabled {
  opacity: 0.6;
}
.dev-tip {
  font-size: 24rpx;
  color: #059669;
  background: #ecfdf5;
  border: 1rpx solid #a7f3d0;
  border-radius: 14rpx;
  padding: 14rpx 20rpx;
  margin-bottom: 22rpx;
}
.dev-code {
  font-weight: 700;
  letter-spacing: 3rpx;
}
.prefs-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 14rpx;
  margin: 6rpx 0 26rpx;
}
.pref-check {
  display: flex;
  align-items: center;
  gap: 10rpx;
}
.check-dot {
  width: 34rpx;
  height: 34rpx;
  border-radius: 10rpx;
  border: 2rpx solid #d4d4d8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20rpx;
  font-weight: 700;
  color: #fbbf24;
}
.check-dot.checked {
  background: #18181b;
  border-color: #18181b;
}
.pref-text {
  font-size: 24rpx;
  color: #52525b;
}
.submit-btn {
  margin-top: 4rpx;
  height: 92rpx;
}
.feature-pills {
  display: flex;
  justify-content: center;
  gap: 16rpx;
  margin-top: 32rpx;
  padding: 0 32rpx;
}
.f-pill {
  padding: 8rpx 20rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1rpx solid #e4e4e7;
  font-size: 22rpx;
  color: #52525b;
}
.footer {
  margin: auto 0 48rpx;
  padding-top: 30rpx;
  text-align: center;
  font-size: 22rpx;
  color: #a1a1aa;
}
</style>

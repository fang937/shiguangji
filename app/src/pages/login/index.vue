<template>
  <view class="login">
    <view class="hero">
      <image class="brand-mark" src="/static/brand-mark.png" mode="aspectFit" />
      <view class="brand-name">拾光集</view>
      <view class="brand-desc">AI 智能行程协同 · 课表识取 · 实时推送</view>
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
          <text class="label">设置登录密码（选填，6-32位）</text>
          <input
            v-model="initPassword"
            class="input"
            :password="true"
            maxlength="32"
            placeholder="留空跳过，设置后支持密码登录"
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
          <text class="pref-text">下次自动登录</text>
        </view>
      </view>

      <view class="btn-primary submit-btn" @click="login">
        {{ loading ? '登录中...' : '立即进入拾光集' }}
      </view>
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
  background: #ffffff;
  display: flex;
  flex-direction: column;
  padding: 0 36rpx;
}
.hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 112rpx 0 56rpx;
}
.brand-mark {
  width: 128rpx;
  height: 128rpx;
  margin-bottom: 20rpx;
}
.brand-name {
  font-size: 46rpx;
  font-weight: 700;
  color: #111827;
  letter-spacing: 3rpx;
}
.brand-desc {
  margin-top: 10rpx;
  font-size: 25rpx;
  color: #6b7280;
}
.panel {
  width: 100%;
}
.login-tabs {
  display: flex;
  border-bottom: 1.5rpx solid #eff1f4;
  margin-bottom: 34rpx;
}
.tab-item {
  position: relative;
  flex: 1;
  height: 76rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 27rpx;
  font-weight: 500;
  color: #9aa1ab;
}
.tab-item.active {
  color: #111827;
  font-weight: 600;
}
.tab-item.active::after {
  content: '';
  position: absolute;
  bottom: -2rpx;
  left: 22%;
  right: 22%;
  height: 5rpx;
  border-radius: 999rpx;
  background: #06c755;
}
.code-row {
  display: flex;
  align-items: center;
  gap: 14rpx;
}
.code-btn {
  width: 204rpx;
  height: 86rpx;
  border-radius: 16rpx;
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
  color: #049c42;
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
  color: #049c42;
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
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
  margin: 6rpx 0 28rpx;
}
.pref-check {
  display: flex;
  align-items: center;
  gap: 10rpx;
}
.check-dot {
  width: 34rpx;
  height: 34rpx;
  border-radius: 50%;
  border: 2rpx solid #d1d5db;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20rpx;
  font-weight: 700;
  color: #ffffff;
}
.check-dot.checked {
  background: #06c755;
  border-color: #06c755;
}
.pref-text {
  font-size: 25rpx;
  color: #5c6470;
}
.submit-btn {
  height: 92rpx;
  font-size: 31rpx;
}
.footer {
  margin: auto 0 48rpx;
  padding-top: 32rpx;
  text-align: center;
  font-size: 22rpx;
  color: #9aa1ab;
}
</style>

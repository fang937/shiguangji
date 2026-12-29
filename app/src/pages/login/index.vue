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
        <view class="brutalist-container">
          <input
            v-model="phone"
            class="brutalist-input smooth-type"
            type="number"
            maxlength="11"
            placeholder="请输入 11 位手机号"
          />
          <text class="brutalist-label">手机号</text>
        </view>
      </view>

      <view v-if="mode === 'code'">
        <view class="field">
          <view class="code-row">
            <view class="brutalist-container flex-1">
              <input
                v-model="code"
                class="brutalist-input smooth-type"
                type="number"
                maxlength="6"
                placeholder="6 位验证码"
              />
              <text class="brutalist-label">验证码</text>
            </view>
            <view
              class="btn-17 code-btn"
              :class="{ disabled: sending }"
              @click="sendCode"
            >
              <view class="text-container">
                <text class="text">{{ sending ? '发送中' : '获取验证码' }}</text>
              </view>
            </view>
          </view>
        </view>

        <view v-if="devCode" class="dev-tip">
          演示验证码：<text class="dev-code">{{ devCode }}</text> 已自动填入
        </view>

        <view class="field">
          <view class="brutalist-container">
            <input
              v-model="initPassword"
              class="brutalist-input smooth-type"
              :password="true"
              maxlength="32"
              placeholder="留空跳过，设置后可密码登录"
            />
            <text class="brutalist-label">设置登录密码（选填）</text>
          </view>
        </view>
      </view>

      <view v-else>
        <view class="field">
          <view class="brutalist-container">
            <input
              v-model="password"
              class="brutalist-input smooth-type"
              :password="true"
              maxlength="32"
              placeholder="请输入 6-32 位登录密码"
            />
            <text class="brutalist-label">登录密码</text>
          </view>
        </view>
      </view>

      <view class="prefs-row">
        <view class="checkbox" @click="rememberPassword = !rememberPassword">
          <view class="checkmark" :class="{ checked: rememberPassword }">
            <svg viewBox="0 0 24 24">
              <g
                fill="none"
                stroke="currentColor"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <rect
                  x="1.5"
                  y="1.5"
                  width="21"
                  height="21"
                  rx="5"
                  ry="5"
                  stroke-width="3"
                />
                <polyline points="7 10 12 16 22 2" stroke-width="4" />
              </g>
            </svg>
            <text class="pref-text">记住密码</text>
          </view>
        </view>
        <view class="checkbox" @click="autoLogin = !autoLogin">
          <view class="checkmark" :class="{ checked: autoLogin }">
            <svg viewBox="0 0 24 24">
              <g
                fill="none"
                stroke="currentColor"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <rect
                  x="1.5"
                  y="1.5"
                  width="21"
                  height="21"
                  rx="5"
                  ry="5"
                  stroke-width="3"
                />
                <polyline points="7 10 12 16 22 2" stroke-width="4" />
              </g>
            </svg>
            <text class="pref-text">下次自动登录</text>
          </view>
        </view>
      </view>

      <view class="fancy submit-btn" @click="login">
        <view class="top-key"></view>
        <text class="text">{{ loading ? '登录中...' : '立即进入拾光集' }}</text>
        <view class="bottom-key-1"></view>
        <view class="bottom-key-2"></view>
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
    uni.$emit('auth_ready');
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
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  padding: 0 36rpx 40rpx;
  background-color: #eef2f8;
  background-image: linear-gradient(180deg, #f8fafd 0%, #e6edf7 100%);
  background-repeat: no-repeat;
}
.hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 96rpx 0 26rpx;
}
.brand-mark {
  width: 128rpx;
  height: 128rpx;
  margin-bottom: 26rpx;
  box-sizing: border-box;
  padding: 10rpx;
  background: #ffffff;
  border: 3px solid #000;
  box-shadow: 6px 6px 0 #000;
}
.brand-name {
  font-family: var(--font-display);
  font-size: 52rpx;
  font-weight: 800;
  color: #000;
  letter-spacing: 8rpx;
}
.brand-desc {
  margin-top: 14rpx;
  font-family: var(--font-display);
  font-size: 23rpx;
  color: #4b5563;
  letter-spacing: 1rpx;
}
.panel {
  width: 100%;
  box-sizing: border-box;
  background: #ffffff;
  border: 3px solid #000;
  box-shadow: 8px 8px 0 #000;
  padding: 38rpx 30rpx 46rpx;
}
.field {
  margin: 74rpx 0 34rpx;
}
.login-tabs + .field {
  margin-top: 108rpx;
}
.brutalist-container {
  position: relative;
  width: 100%;
  box-sizing: border-box;
  font-family: var(--font-display);
  padding-bottom: 10px;
}
.brutalist-container.flex-1 {
  flex: 1;
  min-width: 0;
}
.brutalist-input {
  position: relative;
  display: block;
  box-sizing: border-box;
  width: 100%;
  height: 64px;
  padding: 15px;
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: bold;
  color: #000;
  background-color: #fff;
  border: 4px solid #000;
  overflow: hidden;
  border-radius: 0;
  outline: none;
  transition: all 0.3s cubic-bezier(0.25, 0.8, 0.25, 1);
  box-shadow: 5px 5px 0 #000, 10px 10px 0 #4a90e2;
}
@keyframes glitch {
  0% {
    transform: translate(0);
  }
  20% {
    transform: translate(-2px, 2px);
  }
  40% {
    transform: translate(-2px, -2px);
  }
  60% {
    transform: translate(2px, 2px);
  }
  80% {
    transform: translate(2px, -2px);
  }
  100% {
    transform: translate(0);
  }
}
.brutalist-input:focus {
  animation: focus-pulse 4s cubic-bezier(0.25, 0.8, 0.25, 1) infinite,
    glitch 0.3s cubic-bezier(0.25, 0.8, 0.25, 1) infinite;
}
.brutalist-label {
  position: absolute;
  left: -3px;
  top: -35px;
  font-size: 14px;
  font-weight: bold;
  font-family: var(--font-display);
  color: #fff;
  background-color: #000;
  padding: 5px 10px;
  transform: rotate(-1deg);
  z-index: 1;
  transition: all 0.3s cubic-bezier(0.25, 0.8, 0.25, 1);
}
.brutalist-input:focus + .brutalist-label {
  transform: rotate(0deg) scale(1.05);
  background-color: #4a90e2;
}
.smooth-type {
  position: relative;
  overflow: hidden;
}
.brutalist-input::placeholder {
  color: #888;
  transition: color 0.3s ease;
}
.brutalist-input:focus::placeholder {
  color: transparent;
}
.brutalist-input :deep(.uni-input-wrapper) {
  height: 100%;
}
.brutalist-input :deep(.uni-input-input) {
  width: 100%;
  height: 100%;
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: bold;
  color: #000;
  background: transparent;
  border: none;
  outline: none;
}
.brutalist-input :deep(.uni-input-placeholder) {
  color: #888;
  font-weight: bold;
  pointer-events: none;
}
@keyframes focus-pulse {
  0%,
  100% {
    border-color: #000;
  }
  50% {
    border-color: #4a90e2;
  }
}
.login-tabs {
  display: flex;
  gap: 16rpx;
  border-bottom: none;
  margin-bottom: 28rpx;
}
.tab-item {
  position: relative;
  flex: 1;
  box-sizing: border-box;
  height: 68rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-display);
  font-size: 25rpx;
  font-weight: 700;
  color: #4b5563;
  background: #ffffff;
  border: 2px solid #000;
  box-shadow: 3px 3px 0 #000;
  transition: all 0.2s ease-in-out;
}
.tab-item.active {
  color: #ffffff;
  background: #000;
  font-weight: 700;
}
.tab-item.active::after {
  display: none;
}
.code-row {
  display: flex;
  align-items: flex-start;
  gap: 26rpx;
}
.code-btn {
  width: 228rpx;
  height: 64px;
  min-height: 64px;
  padding: 0;
  font-size: 24rpx;
  letter-spacing: 0;
  flex-shrink: 0;
}
.code-btn.disabled {
  opacity: 0.6;
}
.dev-tip {
  font-family: var(--font-display);
  font-size: 23rpx;
  color: #000;
  background: #ffffff;
  border: 2px solid #000;
  border-radius: 0;
  box-shadow: 3px 3px 0 #4a90e2;
  padding: 14rpx 18rpx;
  margin-bottom: 26rpx;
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
.checkbox {
  --checkbox-color: #111827;
  --checkbox-size: 22px;
  display: block;
  position: relative;
  cursor: pointer;
  user-select: none;
  font-size: var(--checkbox-size);
  font-weight: 600;
  color: var(--checkbox-color);
}
.checkbox .checkmark {
  display: flex;
  align-items: center;
  gap: calc(var(--checkbox-size) / 2.5);
  opacity: 0.7;
  transition: opacity 150ms ease;
}
.checkbox .checkmark:hover {
  opacity: 0.85;
}
.checkbox .checkmark.checked {
  opacity: 1;
}
.checkbox .checkmark svg {
  width: var(--checkbox-size);
  height: var(--checkbox-size);
  flex-shrink: 0;
}
.checkbox .checkmark svg rect {
  stroke-dasharray: 88 0;
  stroke-dashoffset: 73;
  transition: stroke-dasharray 100ms ease;
}
.checkbox .checkmark.checked svg rect {
  stroke-dasharray: 80 18;
}
.checkbox .checkmark svg polyline {
  stroke-dasharray: 0 30;
  stroke-dashoffset: 1;
  transition: stroke-dasharray 150ms ease;
}
.checkbox .checkmark.checked svg polyline {
  stroke-dasharray: 30 30;
}
.pref-text {
  font-size: 24rpx;
  color: #111827;
  font-weight: 600;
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
  background: #ffffff;
  transition: width 0.5s ease-out, left 0.3s ease-out;
}
.fancy .bottom-key-1 {
  height: 2px;
  width: 1.5625rem;
  right: 1.875rem;
  bottom: -2px;
  position: absolute;
  background: #ffffff;
  transition: width 0.5s ease-out, right 0.3s ease-out;
}
.fancy .bottom-key-2 {
  height: 2px;
  width: 0.625rem;
  right: 0.625rem;
  bottom: -2px;
  position: absolute;
  background: #ffffff;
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
.submit-btn {
  margin: 10rpx auto 0;
}
.footer {
  margin: auto 0 20rpx;
  padding-top: 40rpx;
  text-align: center;
  font-family: var(--font-display);
  font-size: 22rpx;
  color: #4b5563;
  letter-spacing: 1rpx;
}
</style>

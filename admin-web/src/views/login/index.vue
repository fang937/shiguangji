<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand">
        <div class="brand-logo">拾</div>
        <div>
          <div class="brand-name">拾光集 · AI 智能行程协同</div>
          <div class="brand-sub">Web 运营与安全审计后台</div>
        </div>
      </div>

      <el-form :model="form" label-position="top" @submit.prevent>
        <el-form-item label="手机号">
          <el-input
            v-model="form.phone"
            size="large"
            maxlength="11"
            placeholder="管理员手机号"
          />
        </el-form-item>
        <el-form-item label="验证码">
          <div class="code-row">
            <el-input
              v-model="form.code"
              size="large"
              maxlength="6"
              placeholder="验证码"
            />
            <el-button size="large" :loading="sending" @click="sendCode">
              获取验证码
            </el-button>
          </div>
        </el-form-item>
        <div v-if="devCode" class="dev-tip">演示模式验证码：{{ devCode }}</div>
        <el-button
          type="primary"
          size="large"
          class="login-btn"
          :loading="loading"
          @click="login"
        >
          登录
        </el-button>
      </el-form>

      <div class="tips">默认管理员账号：13800000000</div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import http from '@/utils/request';

const router = useRouter();
const form = ref({ phone: '', code: '' });
const sending = ref(false);
const loading = ref(false);
const devCode = ref('');

async function sendCode() {
  if (!/^1[3-9]\d{9}$/.test(form.value.phone)) {
    ElMessage.warning('请输入正确的手机号');
    return;
  }
  sending.value = true;
  try {
    const data = await http.post('/auth/send-code', {
      phone: form.value.phone
    });
    if (data && data.devCode) {
      devCode.value = data.devCode;
      form.value.code = data.devCode;
    } else {
      ElMessage.success('验证码已发送');
    }
  } finally {
    sending.value = false;
  }
}

async function login() {
  if (!form.value.phone || !form.value.code) {
    ElMessage.warning('请输入手机号和验证码');
    return;
  }
  loading.value = true;
  try {
    const data = await http.post('/auth/login', form.value);
    localStorage.setItem('satoken', data.token);
    localStorage.setItem('admin_user', JSON.stringify(data.user || {}));
    if (data.user && data.user.role !== 1) {
      ElMessage.warning('当前账号不是管理员，后台功能将受限');
    }
    router.replace('/dashboard');
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at top left, #dbeafe 0%, #f4f7fb 46%, #e0e7ff 100%);
}
.login-card {
  width: 420px;
  background: #ffffff;
  border: 1px solid #e7edf5;
  border-radius: 22px;
  padding: 38px 36px;
  box-shadow: 0 22px 54px rgba(37, 99, 235, 0.14);
}
.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 28px;
}
.brand-logo {
  width: 48px;
  height: 48px;
  border-radius: 15px;
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  color: #ffffff;
  font-size: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  box-shadow: 0 8px 18px rgba(37, 99, 235, 0.25);
}
.brand-name {
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
}
.brand-sub {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}
.code-row {
  display: flex;
  gap: 10px;
  width: 100%;
}
.login-btn {
  width: 100%;
  margin-top: 10px;
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  border: none;
}
.dev-tip {
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  color: #059669;
  border-radius: 10px;
  padding: 10px 14px;
  font-size: 13px;
  margin-bottom: 14px;
}
.tips {
  margin-top: 20px;
  text-align: center;
  color: #94a3b8;
  font-size: 12px;
}
</style>

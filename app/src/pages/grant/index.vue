<template>
  <view class="page">
    <view class="card">
      <view class="title">发起授权</view>
      <view class="muted mt-s"
        >授权 1 仅显示忙/闲，保护隐私；授权 2 可看标题地点，备注需二次授权</view
      >

      <view class="field mt">
        <text class="label">好友 ID</text>
        <input
          v-model="form.granteeId"
          class="input"
          type="number"
          placeholder="对方用户 ID"
        />
      </view>

      <view class="field">
        <text class="label">授权级别</text>
        <view class="level-row">
          <view
            class="level"
            :class="{ active: form.level === 1 }"
            @click="selectLevel(1)"
          >
            <view class="level-title">授权 1 · 忙闲掩码</view>
            <view class="level-desc">仅知忙/闲，不含任何行程内容</view>
          </view>
          <view
            class="level"
            :class="{ active: form.level === 2 }"
            @click="selectLevel(2)"
          >
            <view class="level-title">授权 2 · 完整行程</view>
            <view class="level-desc">可见标题与地点，备注默认隐藏</view>
          </view>
        </view>
      </view>

      <view class="field switch-row">
        <view>
          <view class="label-inline">允许查看敏感备注</view>
          <view class="muted">在授权 2 基础上再次单独授权</view>
        </view>
        <switch
          :checked="form.allowRemark === 1"
          :disabled="form.level !== 2"
          color="#f2664c"
          @change="(e) => (form.allowRemark = e.detail.value ? 1 : 0)"
        />
      </view>
      <view v-if="form.level !== 2" class="muted mt-s"
        >仅授权 1（忙闲掩码）时不可开放敏感备注</view
      >

      <view class="field">
        <text class="label">有效期</text>
        <view class="chip-row">
          <view
            v-for="opt in durationOptions"
            :key="opt.value"
            class="chip"
            :class="{ active: form.durationHours === opt.value }"
            @click="form.durationHours = opt.value"
            >{{ opt.label }}</view
          >
        </view>
      </view>

      <view class="btn-primary" @click="submit">确认授权</view>
    </view>

    <view class="card">
      <view class="tabs">
        <view
          class="tab"
          :class="{ active: tab === 'out' }"
          @click="tab = 'out'"
          >我发出的</view
        >
        <view class="tab" :class="{ active: tab === 'in' }" @click="tab = 'in'"
          >我收到的</view
        >
      </view>

      <view v-if="currentList.length === 0" class="empty">暂无授权记录</view>
      <view v-for="item in currentList" :key="item.id" class="grant-item">
        <view class="row-between">
          <text class="grant-title">
            {{
              tab === 'out'
                ? `授予用户 ${item.granteeId}`
                : `来自用户 ${item.grantorId}`
            }}
          </text>
          <text class="tag" :class="statusClass(item.status)">{{
            statusText(item.status)
          }}</text>
        </view>
        <view class="sub mt-s">
          {{ item.level === 1 ? '忙闲掩码' : '完整行程' }}
          · {{ item.allowRemark === 1 ? '允许查看备注' : '备注隐藏' }} ·
          {{
            item.expireTime
              ? `到期 ${item.expireTime.replace('T', ' ').slice(0, 16)}`
              : '长期有效'
          }}
        </view>
        <view
          v-if="tab === 'out' && item.status === 0"
          class="revoke"
          @click="revoke(item)"
          >撤回授权</view
        >
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onShow } from '@dcloudio/uni-app';
import { grantApi } from '@/api/grant';
import { requireLogin } from '@/utils/auth';
import { GRANT_STATUS_TEXT } from '@/utils/constants';

const tab = ref('out');
const outgoing = ref([]);
const incoming = ref([]);
const form = ref({
  granteeId: '',
  level: 1,
  allowRemark: 0,
  durationHours: 24
});

const durationOptions = [
  { label: '1 天', value: 24 },
  { label: '7 天', value: 168 },
  { label: '长期', value: 0 }
];

const currentList = computed(() =>
  tab.value === 'out' ? outgoing.value : incoming.value
);

function statusText(status) {
  return GRANT_STATUS_TEXT[status] || '';
}

/** 敏感备注属于授权 2 的二次授权，切回授权 1 时自动关闭 */
function selectLevel(level) {
  form.value.level = level;
  if (level !== 2) form.value.allowRemark = 0;
}
function statusClass(status) {
  if (status === 0) return 'ok';
  if (status === 2) return 'mute';
  return 'warn';
}

async function load() {
  if (!requireLogin()) return;
  const [outList, inList] = await Promise.all([
    grantApi.outgoing(),
    grantApi.incoming()
  ]);
  outgoing.value = outList || [];
  incoming.value = inList || [];
}

async function submit() {
  if (!form.value.granteeId) {
    uni.showToast({ title: '请输入好友 ID', icon: 'none' });
    return;
  }
  await grantApi.grant({
    granteeId: Number(form.value.granteeId),
    level: form.value.level,
    allowRemark: form.value.allowRemark,
    durationHours:
      form.value.durationHours === 0 ? null : form.value.durationHours
  });
  uni.showToast({ title: '授权成功', icon: 'success' });
  form.value.granteeId = '';
  load();
}

async function revoke(item) {
  const res = await uni.showModal({
    title: '撤回授权',
    content: '撤回后对方将无法查看，确定继续？'
  });
  if (!res.confirm) return;
  await grantApi.revoke(item.id);
  uni.showToast({ title: '已撤回', icon: 'none' });
  load();
}

onLoad((options) => {
  if (options && options.friendId)
    form.value.granteeId = String(options.friendId);
});
onShow(load);
</script>

<style scoped>
.field {
  margin-top: 24rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #7a7168;
  margin-bottom: 12rpx;
}
.input {
  height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
}
.level-row {
  display: flex;
  gap: 16rpx;
}
.level {
  flex: 1;
  border: 2rpx solid #e6ddd2;
  border-radius: 16rpx;
  padding: 20rpx;
}
.level.active {
  border-color: #f2664c;
  background: #f3f7ff;
}
.level-title {
  font-size: 28rpx;
  font-weight: 600;
}
.level-desc {
  font-size: 22rpx;
  color: #7a7168;
  margin-top: 8rpx;
}
.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
}
.label-inline {
  font-size: 28rpx;
  margin-bottom: 6rpx;
}
.chip-row {
  display: flex;
  gap: 14rpx;
}
.chip {
  padding: 14rpx 30rpx;
  border-radius: 999rpx;
  background: #f7f3ee;
  color: #7a7168;
  font-size: 26rpx;
}
.chip.active {
  background: #f2664c;
  color: #ffffff;
}
.tabs {
  display: flex;
  background: #f7f3ee;
  border-radius: 999rpx;
  padding: 6rpx;
  margin-bottom: 10rpx;
}
.tab {
  flex: 1;
  text-align: center;
  padding: 14rpx 0;
  font-size: 26rpx;
  color: #7a7168;
  border-radius: 999rpx;
}
.tab.active {
  background: #ffffff;
  color: #f2664c;
  font-weight: 600;
}
.grant-item {
  padding: 22rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.grant-item:last-child {
  border-bottom: none;
}
.grant-title {
  font-size: 28rpx;
  font-weight: 500;
}
.mt-s {
  margin-top: 10rpx;
}
.mt {
  margin-top: 20rpx;
}
.tag.ok {
  background: #e8f6ee;
  color: #2e9e6b;
}
.tag.warn {
  background: #fdf0e2;
  color: #e08a2b;
}
.tag.mute {
  background: #f1ebe3;
  color: #a79c90;
}
.revoke {
  margin-top: 14rpx;
  color: #d9483b;
  font-size: 24rpx;
}
</style>

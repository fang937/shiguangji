<template>
  <view class="page">
    <view class="card">
      <view class="field">
        <text class="label">标题 *</text>
        <input
          v-model="form.title"
          class="input"
          placeholder="例如：图书馆小组讨论"
          maxlength="60"
        />
      </view>

      <view class="field">
        <text class="label">描述</text>
        <textarea
          v-model="form.description"
          class="textarea"
          placeholder="补充说明（可选）"
          maxlength="300"
        />
      </view>

      <view class="field">
        <text class="label">地点</text>
        <input
          v-model="form.location"
          class="input"
          placeholder="例如：图书馆三楼"
        />
      </view>

      <view class="field">
        <text class="label">开始时间</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="startDate"
            @change="(e) => (startDate = e.detail.value)"
          >
            <view class="picker">{{ startDate || '选择日期' }}</view>
          </picker>
          <picker
            mode="time"
            :value="startClock"
            @change="(e) => (startClock = e.detail.value)"
          >
            <view class="picker">{{ startClock || '选择时间' }}</view>
          </picker>
        </view>
      </view>

      <view class="field">
        <text class="label">截止时间</text>
        <view class="row gap">
          <picker
            mode="date"
            :value="deadlineDate"
            @change="(e) => (deadlineDate = e.detail.value)"
          >
            <view class="picker">{{ deadlineDate || '选择日期' }}</view>
          </picker>
          <picker
            mode="time"
            :value="deadlineClock"
            @change="(e) => (deadlineClock = e.detail.value)"
          >
            <view class="picker">{{ deadlineClock || '选择时间' }}</view>
          </picker>
        </view>
      </view>

      <view class="field">
        <text class="label">标签</text>
        <view class="chip-row">
          <view
            v-for="tag in TAGS"
            :key="tag"
            class="chip"
            :class="{ active: form.tag === tag }"
            @click="form.tag = tag"
            >{{ tag }}</view
          >
        </view>
      </view>

      <view class="field">
        <text class="label">优先级</text>
        <view class="chip-row">
          <view
            v-for="p in priorities"
            :key="p.value"
            class="chip"
            :class="{ active: form.priority === p.value }"
            @click="form.priority = p.value"
            >{{ p.label }}</view
          >
        </view>
      </view>

      <view class="field">
        <text class="label">周期重复</text>
        <picker
          :range="rruleLabels"
          :value="rruleIndex"
          @change="onRruleChange"
        >
          <view class="picker full">{{ rruleLabels[rruleIndex] }}</view>
        </picker>
      </view>

      <view class="btn-primary" @click="save">{{
        id ? '保存修改' : '创建待办'
      }}</view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { todoApi } from '@/api/todo';
import { enqueue } from '@/services/localdb';
import { RRULE_PRESETS, TAGS } from '@/utils/constants';
import { today } from '@/utils/format';

const id = ref(null);
const form = ref({
  title: '',
  description: '',
  location: '',
  tag: '学习',
  priority: 2,
  rrule: ''
});

const startDate = ref(today());
const startClock = ref('');
const deadlineDate = ref('');
const deadlineClock = ref('');

const priorities = [
  { label: '低', value: 1 },
  { label: '中', value: 2 },
  { label: '高', value: 3 }
];

const rruleLabels = RRULE_PRESETS.map((p) => p.label);
const rruleIndex = computed(() => {
  const idx = RRULE_PRESETS.findIndex((p) => p.value === form.value.rrule);
  return idx < 0 ? 0 : idx;
});

function onRruleChange(e) {
  form.value.rrule = RRULE_PRESETS[Number(e.detail.value)].value;
}

function buildDateTime(date, clock) {
  if (!date) return null;
  return `${date}T${clock && clock.length === 5 ? `${clock}:00` : '00:00:00'}`;
}

async function loadDetail(todoId) {
  const data = await todoApi.get(todoId);
  form.value = {
    title: data.title,
    description: data.description,
    location: data.location,
    tag: data.tag || '学习',
    priority: data.priority || 2,
    rrule: data.rrule || ''
  };
  if (data.startTime) {
    startDate.value = String(data.startTime).slice(0, 10);
    startClock.value = String(data.startTime).slice(11, 16);
  }
  if (data.deadline) {
    deadlineDate.value = String(data.deadline).slice(0, 10);
    deadlineClock.value = String(data.deadline).slice(11, 16);
  }
}

async function save() {
  if (!form.value.title.trim()) {
    uni.showToast({ title: '请填写标题', icon: 'none' });
    return;
  }
  const payload = {
    ...form.value,
    startTime: buildDateTime(startDate.value, startClock.value),
    deadline: buildDateTime(deadlineDate.value, deadlineClock.value)
  };
  try {
    if (id.value) {
      await todoApi.update(id.value, payload);
      uni.showToast({ title: '已保存', icon: 'success' });
    } else {
      await todoApi.create({ ...payload, source: 2 });
      uni.showToast({ title: '已创建', icon: 'success' });
    }
  } catch (e) {
    // 离线兜底：写入本地队列，联网后自动补传
    if (id.value) {
      await enqueue('todo.update', { id: id.value, body: payload });
    } else {
      await enqueue('todo.create', { ...payload, source: 2 });
    }
    uni.showToast({
      title: '网络不可用，已保存本机，联网后同步',
      icon: 'none',
      duration: 2500
    });
  }
  setTimeout(() => uni.navigateBack(), 600);
}

onLoad((options) => {
  if (options && options.id) {
    id.value = Number(options.id);
    loadDetail(id.value);
  }
});
</script>

<style scoped>
.field {
  margin-bottom: 28rpx;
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
.textarea {
  width: 100%;
  height: 160rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 18rpx 22rpx;
  font-size: 28rpx;
  box-sizing: border-box;
}
.row.gap {
  gap: 16rpx;
}
.picker {
  min-width: 220rpx;
  height: 84rpx;
  line-height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
  color: #2b2622;
  text-align: center;
}
.picker.full {
  width: 100%;
  box-sizing: border-box;
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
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
</style>

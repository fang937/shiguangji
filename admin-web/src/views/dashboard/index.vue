<template>
  <div>
    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label">注册用户</div>
        <div class="stat-value">{{ stats.userCount }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">待办总数</div>
        <div class="stat-value">{{ stats.todoCount }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">行程总数</div>
        <div class="stat-value">{{ stats.scheduleCount }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">今日活跃</div>
        <div class="stat-value">{{ stats.activeUserCount }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <div class="page-card">
        <h3 class="page-title">AI 识别成功率</h3>
        <p class="page-desc">高置信待办占比</p>
        <div ref="pieRef" class="chart"></div>
      </div>
      <div class="page-card">
        <h3 class="page-title">业务数据概览</h3>
        <p class="page-desc">用户 / 待办 / 行程 / 访问日志</p>
        <div ref="barRef" class="chart"></div>
      </div>
    </div>

    <div class="page-card">
      <h3 class="page-title">授权与审计</h3>
      <p class="page-desc">
        所有好友查看、跨应用读取、链接复制均留痕，可在访问日志中追溯
      </p>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="访问日志总量">{{
          stats.accessLogCount
        }}</el-descriptions-item>
        <el-descriptions-item label="AI 识别成功率"
          >{{ stats.aiSuccessRate }}%</el-descriptions-item
        >
        <el-descriptions-item label="今日活跃用户">{{
          stats.activeUserCount
        }}</el-descriptions-item>
      </el-descriptions>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import * as echarts from 'echarts';
import http from '@/utils/request';

const stats = reactive({
  userCount: 0,
  todoCount: 0,
  scheduleCount: 0,
  aiSuccessRate: 0,
  activeUserCount: 0,
  accessLogCount: 0
});

const pieRef = ref(null);
const barRef = ref(null);
let pieChart = null;
let barChart = null;

function renderCharts() {
  pieChart = echarts.init(pieRef.value);
  pieChart.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [
      {
        type: 'pie',
        radius: ['45%', '68%'],
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        data: [
          {
            name: '高置信识别',
            value: stats.aiSuccessRate,
            itemStyle: { color: '#2f6bff' }
          },
          {
            name: '需人工确认',
            value: Math.max(0, 100 - stats.aiSuccessRate),
            itemStyle: { color: '#cdd8f7' }
          }
        ]
      }
    ]
  });

  barChart = echarts.init(barRef.value);
  barChart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 40, right: 20, top: 20, bottom: 30 },
    xAxis: {
      type: 'category',
      data: ['用户', '待办', '行程', '日志'],
      axisLine: { lineStyle: { color: '#cdd5e3' } }
    },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef1f7' } } },
    series: [
      {
        type: 'bar',
        barWidth: 34,
        itemStyle: { color: '#2f6bff', borderRadius: [6, 6, 0, 0] },
        data: [
          stats.userCount,
          stats.todoCount,
          stats.scheduleCount,
          stats.accessLogCount
        ]
      }
    ]
  });
}

function resize() {
  pieChart && pieChart.resize();
  barChart && barChart.resize();
}

async function loadStats() {
  const data = await http.get('/admin/stats');
  Object.assign(stats, data);
  renderCharts();
}

onMounted(async () => {
  await loadStats();
  window.addEventListener('resize', resize);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize);
  pieChart && pieChart.dispose();
  barChart && barChart.dispose();
});
</script>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.chart {
  height: 280px;
}
</style>

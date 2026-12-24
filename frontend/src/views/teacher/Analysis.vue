<template>
  <div class="analysis">
    <div class="soft-card">
      <div class="card-head">
        <div>
          <h3 class="section-title" style="margin:0">班级概念掌握度热力图</h3>
          <p class="ph-desc" style="margin:6px 0 0">颜色越蓝表示掌握越牢，越橙表示越薄弱，点击色块查看详情；空白表示暂无数据</p>
        </div>
      </div>
      <div ref="heatRef" class="chart heat"></div>
    </div>

    <div v-if="selected" class="soft-card heat-detail" aria-live="polite">
      <div class="detail-heading">
        <div><span class="detail-label">掌握度详情</span><h3>{{ selected.concept }}</h3></div>
        <el-button text @click="selected = null">关闭</el-button>
      </div>
      <div class="detail-grid">
        <div><span>学生</span><strong>{{ selected.student }}</strong></div>
        <div><span>综合掌握度</span><strong :class="selected.mastery < 0.6 ? 'weak-text' : 'good-text'">{{ selected.hasData ? `${Math.round(selected.mastery * 100)}%` : '暂无数据' }}</strong></div>
        <div><span>练习作答</span><strong>{{ selected.attempts }} 次</strong></div>
        <div><span>答对</span><strong>{{ selected.correct }} 次</strong></div>
      </div>
      <p v-if="selected.attempts" class="detail-tip">掌握度综合全部正确率（40%）与最近 5 次表现（60%），练习后会自动更新。</p>
      <p v-else-if="selected.hasData" class="detail-tip">该知识点目前来自智能追问足迹，还没有练习作答数据。</p>
      <p v-else class="detail-tip">该学生暂时没有此知识点的练习或对话足迹。</p>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import api from '../../api'

const heatRef = ref(null)
const selected = ref(null)
let heatChart = null

function formatCell(value, names, concepts) {
  const attempts = Number(value?.[3] || 0)
  const correct = Number(value?.[4] || 0)
  const mastery = value?.[2] == null ? '暂无数据' : `${(Number(value[2]) * 100).toFixed(0)}%`
  return `${names[value[1]]}<br/>${concepts[value[0]]}：${mastery}<br/>练习 ${attempts} 次 · 答对 ${correct} 次`
}

async function loadHeat() {
  const res = await api.get('/analysis/class/heatmap')
  const { students: names, concepts, studentIds, data } = res.data
  heatChart.setOption({
    tooltip: { formatter: p => formatCell(p.value, names, concepts) },
    grid: { height: '62%', top: '10%' },
    xAxis: { type: 'category', data: concepts, splitArea: { show: true } },
    yAxis: { type: 'category', data: names, splitArea: { show: true } },
    visualMap: {
      min: 0, max: 1, calculable: true, orient: 'horizontal', left: 'center', bottom: '2%',
      inRange: { color: ['#ffd9ad', '#ff9a4d', '#4a7dff'] }, text: ['掌握', '薄弱'],
      textStyle: { color: '#6b7386' }
    },
    series: [{
      type: 'heatmap', data,
      label: { show: true, formatter: p => p.value[2] == null ? '' : (p.value[2] * 100).toFixed(0) },
      itemStyle: { borderColor: '#fff', borderWidth: 2 }
    }]
  })
  heatChart.off('click')
  heatChart.on('click', p => {
    if (!p.value) return
    const hasData = p.value[2] != null
    selected.value = {
      student: names[p.value[1]], studentId: studentIds[p.value[1]], concept: concepts[p.value[0]],
      hasData, mastery: hasData ? Number(p.value[2]) : 0,
      attempts: Number(p.value[3] || 0), correct: Number(p.value[4] || 0)
    }
  })
}

function resize() { heatChart?.resize() }
onMounted(async () => {
  heatChart = echarts.init(heatRef.value)
  await loadHeat()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  heatChart?.dispose()
})
</script>

<style scoped>
.analysis { display: flex; flex-direction: column; gap: 20px; }
.chart.heat { height: 340px; }
.heat-detail { border-left: 4px solid #4a7dff; }
.detail-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.detail-heading h3 { margin: 5px 0 0; color: var(--ink); font-size: 18px; }
.detail-label { color: var(--ink-3); font-size: 12px; }
.detail-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-top: 18px; }
.detail-grid > div { display: flex; flex-direction: column; gap: 6px; padding: 14px; border-radius: 12px; background: #f6f8fd; }
.detail-grid span { color: var(--ink-3); font-size: 12px; }
.detail-grid strong { color: var(--ink); font-size: 16px; }
.detail-grid .weak-text { color: #d9793d; }
.detail-grid .good-text { color: #27856c; }
.detail-tip { margin: 14px 0 0; color: var(--ink-3); font-size: 12px; line-height: 1.7; }
@media (max-width: 700px) { .detail-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>

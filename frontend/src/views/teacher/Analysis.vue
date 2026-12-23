<template>
  <div class="analysis">
    <div class="soft-card">
      <div class="card-head">
        <div>
          <h3 class="section-title" style="margin:0">班级概念掌握度热力图</h3>
          <p class="ph-desc" style="margin:6px 0 0">颜色越蓝表示掌握越牢，越橙表示越薄弱，点击色块查看详情</p>
        </div>
      </div>
      <div ref="heatRef" class="chart heat"></div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import api from '../../api'

const heatRef = ref(null)
let heatChart = null

async function loadHeat() {
  const res = await api.get('/analysis/class/heatmap')
  const { students: names, concepts, data } = res.data
  heatChart.setOption({
    tooltip: { formatter: p => `${names[p.value[1]]}<br/>${concepts[p.value[0]]}：${(p.value[2] * 100).toFixed(0)}%` },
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
      label: { show: true, formatter: p => (p.value[2] * 100).toFixed(0) },
      itemStyle: { borderColor: '#fff', borderWidth: 2 }
    }]
  })
}

onMounted(async () => {
  heatChart = echarts.init(heatRef.value)
  await loadHeat()
  window.addEventListener('resize', () => { heatChart.resize() })
})

onBeforeUnmount(() => { heatChart?.dispose() })
</script>

<style scoped>
.analysis { display: flex; flex-direction: column; gap: 20px; }
.chart.heat { height: 340px; }
</style>

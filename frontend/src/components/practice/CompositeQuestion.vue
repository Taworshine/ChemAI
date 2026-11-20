<template>
  <div class="composite-collection">
    <div class="collection-toolbar">
      <div><strong>教师发布的综合大题</strong><span>选择学科，分步完成整套题目</span></div>
      <div class="subject-actions">
        <el-select v-model="subject" aria-label="综合题学科" style="width: 120px" @change="load">
          <el-option v-for="item in subjects" :key="item" :label="item" :value="item" />
        </el-select>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <el-skeleton v-if="loading" :rows="5" animated class="soft-card loading-card" />
    <el-result v-else-if="loadError" icon="error" title="综合题加载失败" :sub-title="loadError">
      <template #extra><el-button type="primary" @click="load">重新加载</el-button></template>
    </el-result>
    <el-empty v-else-if="!demos.length" :description="`${subject}暂未发布综合大题，可切换学科或稍后再来`" />
    <template v-else>
      <div class="demo-picker" role="tablist" aria-label="选择综合大题">
        <button v-for="item in demos" :key="item.id" role="tab" :aria-selected="activeId === item.id" :class="{ active: activeId === item.id }" @click="activeId = item.id">
          <span>{{ item.id === activeId ? '正在练习' : `${item.questions.length} 个小问 · 约 ${item.estimatedMinutes || 10} 分钟` }}</span>
          <strong>{{ item.title }}</strong>
          <small>{{ item.concept }}</small>
        </button>
      </div>
      <CompositeQuestionSession v-if="activeDemo" :key="activeDemo.id" :demo="activeDemo" @back="$emit('back')" />
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import api from '../../api'
import CompositeQuestionSession from './CompositeQuestionSession.vue'

defineEmits(['back'])
const route = useRoute()
const subjects = ['语文', '数学', '英语', '物理', '化学', '生物', '政治', '历史', '地理']
const requestedSubject = String(route.query.subject || '')
const subject = ref(subjects.includes(requestedSubject) ? requestedSubject : '化学')
const demos = ref([])
const activeId = ref('')
const loading = ref(false)
const loadError = ref('')
const activeDemo = computed(() => demos.value.find(item => item.id === activeId.value) || demos.value[0] || null)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await api.get('/composite/published', { params: { subject: subject.value } })
    demos.value = res.data || []
    const requestedId = String(route.query.questionId || '')
    const target = demos.value.find(item => String(item.id) === requestedId)
    if (target) activeId.value = target.id
    else if (!demos.value.some(item => item.id === activeId.value)) activeId.value = demos.value[0]?.id || ''
  } catch (error) {
    demos.value = []
    activeId.value = ''
    loadError.value = error.response?.data?.msg || error.message || '请检查网络后重试'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.collection-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 14px; padding: 14px 16px; border: 1px solid #e3e9f2; border-radius: 12px; background: rgba(255,255,255,.82); }
.collection-toolbar > div:first-child { display: flex; flex-direction: column; gap: 5px; }
.collection-toolbar strong { font-size: 15px; }
.collection-toolbar span { color: var(--ink-3); font-size: 12px; }
.subject-actions { display: flex; align-items: center; gap: 8px; }
.subject-actions :deep(.el-button) { margin-left: 0; }
.loading-card { padding: 24px; }
.demo-picker { width: 100%; margin: 0 0 14px; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.demo-picker button { min-width: 0; min-height: 96px; padding: 15px 18px; text-align: left; border: 1px solid #e3e9f2; border-radius: 12px; background: rgba(255,255,255,.82); color: var(--ink); cursor: pointer; transition: border-color .2s, transform .2s; }
.demo-picker button:hover { transform: translateY(-2px); border-color: #9db7ec; }
.demo-picker button:focus-visible { outline: 3px solid rgba(74,125,255,.28); outline-offset: 2px; }
.demo-picker button.active { border-color: #65ad96; background: #f2faf6; box-shadow: 0 0 0 2px rgba(56,184,160,.08); }
.demo-picker span, .demo-picker strong, .demo-picker small { display: block; }
.demo-picker span { margin-bottom: 6px; color: #34816d; font-size: 11px; }
.demo-picker strong { font-size: 15px; line-height: 1.5; }
.demo-picker small { margin-top: 5px; color: var(--ink-3); line-height: 1.5; }
@media (max-width: 600px) {
  .collection-toolbar { align-items: stretch; flex-direction: column; }
  .subject-actions { justify-content: space-between; }
  .demo-picker { grid-template-columns: 1fr; gap: 9px; }
  .demo-picker button { min-height: 88px; padding: 13px 15px; }
}
</style>

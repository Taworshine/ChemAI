<template>
  <section class="linked-collection">
    <div class="demo-toolbar">
      <el-button text @click="$emit('back')">← 返回练习模式</el-button>
      <span class="local-badge">本机保存进度 · 检查结果自动归入学情</span>
    </div>
    <div class="collection-toolbar soft-card">
      <el-select v-model="subject" aria-label="关联填空学科" style="width:130px" @change="load"><el-option v-for="item in subjects" :key="item" :label="item" :value="item" /></el-select>
      <el-select v-model="activeId" aria-label="选择关联填空" style="width:min(360px,100%)" placeholder="选择题组"><el-option v-for="item in demos" :key="item.id" :label="item.title" :value="item.id" /></el-select>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>
    <el-skeleton v-if="loading" :rows="5" animated class="soft-card loading-card" />
    <el-result v-else-if="loadError" icon="error" title="关联填空加载失败" :sub-title="loadError"><template #extra><el-button type="primary" @click="load">重新加载</el-button></template></el-result>
    <el-empty v-else-if="!demos.length" :description="`${subject}暂未发布关联填空，可切换学科或联系老师`" />
    <LinkedFillSession v-else-if="activeDemo" :key="activeDemo.id" :demo="activeDemo" />
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import api from '../../api'
import LinkedFillSession from './LinkedFillSession.vue'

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
    const res = await api.get('/unified-question/published', { params: { mode: 'LINKED', subject: subject.value } })
    demos.value = res.data || []
    const requestedId = String(route.query.questionId || '')
    const target = demos.value.find(item => String(item.id) === requestedId)
    if (target) activeId.value = target.id
    else if (!demos.value.some(item => item.id === activeId.value)) activeId.value = demos.value[0]?.id || ''
  } catch (error) {
    demos.value = []
    activeId.value = ''
    loadError.value = error.response?.data?.msg || error.message || '请检查网络后重试'
  } finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.demo-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.local-badge { color: #52705f; background: #edf8f1; border: 1px solid #dcefe3; padding: 6px 10px; border-radius: 8px; font-size: 12px; line-height: 1.6; }
.collection-toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; }
.loading-card { padding: 24px; }
@media (max-width: 600px) { .collection-toolbar { align-items: stretch; flex-direction: column; } .collection-toolbar .el-select { width: 100% !important; } }
</style>

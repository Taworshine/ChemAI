<template>
  <div class="quick-panel">
    <div class="quick-actions" aria-label="快速解题工具">
      <el-button size="small" @click="showHint">给我提示</el-button>
      <el-button size="small" @click="showSteps">关键步骤</el-button>
      <el-button size="small" type="primary" plain @click="showAnswer">直接看答案</el-button>
      <el-button size="small" type="success" plain :loading="aiLoading" @click="askAi('direct')">AI 讲这一问</el-button>
    </div>

    <transition name="panel-fade">
      <div v-if="visibleHint" class="solve-block hint-block">
        <strong>提示 {{ hintLevel }}/{{ question.hints.length }}</strong>
        <p>{{ visibleHint }}</p>
      </div>
    </transition>

    <transition name="panel-fade">
      <div v-if="stepsVisible || answerVisible" class="solve-block">
        <strong>最快思路</strong>
        <p>{{ question.quickSolution }}</p>
      </div>
    </transition>

    <transition name="panel-fade">
      <div v-if="answerVisible" class="solve-block answer-block">
        <strong>参考答案</strong>
        <p v-if="question.referenceAnswer">{{ question.referenceAnswer }}</p>
        <el-image v-if="question.answerImage" class="answer-image" :src="question.answerImage" :preview-src-list="[question.answerImage]" fit="contain" preview-teleported />
      </div>
    </transition>

    <div v-if="aiText || aiLoading" class="solve-block ai-block" aria-live="polite">
      <strong>{{ aiLoading ? 'AI 正在组织最简解答…' : aiTitle }}</strong>
      <p>{{ aiText }}</p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import api from '../../api'

const props = defineProps({
  question: { type: Object, required: true },
  material: { type: String, default: '' },
  studentAnswer: { type: String, default: '' }
})
const emit = defineEmits(['tool-used'])

const hintLevel = ref(0)
const visibleHint = ref('')
const stepsVisible = ref(false)
const answerVisible = ref(false)
const aiLoading = ref(false)
const aiText = ref('')
const aiTitle = ref('AI 快速解答')

function showHint() {
  hintLevel.value = Math.min(hintLevel.value + 1, props.question.hints.length)
  visibleHint.value = props.question.hints[hintLevel.value - 1]
  if (hintLevel.value === props.question.hints.length) {
    visibleHint.value += ' 如果仍没有思路，可以直接看关键步骤。'
  }
  emit('tool-used', 'hint')
}

function showSteps() {
  stepsVisible.value = true
  answerVisible.value = false
  emit('tool-used', 'steps')
}

function showAnswer() {
  stepsVisible.value = true
  answerVisible.value = true
  emit('tool-used', 'answer')
}

async function askAi(mode) {
  aiLoading.value = true
  aiText.value = ''
  aiTitle.value = 'AI 快速解答'
  // 不让学生盯着空白加载框：等待 AI 时先展示本题已有的最快思路。
  stepsVisible.value = true
  emit('tool-used', 'ai')
  try {
    const res = await api.post('/quick-solve', {
      material: props.material,
      question: props.question.title || props.question.label,
      studentAnswer: props.studentAnswer,
      referenceAnswer: props.question.referenceAnswer,
      quickSolution: props.question.quickSolution,
      mode
    }, { timeout: 60000 })
    aiText.value = res.data.content
    if (res.data.fallback) aiTitle.value = '快速解答（内置解析兜底）'
  } catch (error) {
    // 超时、服务未启动或网络中断时仍给学生一条可完成的解题路径。
    stepsVisible.value = true
    answerVisible.value = true
    aiTitle.value = error.code === 'ECONNABORTED'
      ? 'AI 响应超时，已切换内置解析'
      : 'AI 暂未连接，已切换内置解析'
    aiText.value = `${props.question.quickSolution}\n参考答案：${props.question.referenceAnswer}`
  } finally {
    aiLoading.value = false
  }
}
</script>

<style scoped>
.quick-panel { margin-top: 12px; }
.quick-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.quick-actions :deep(.el-button) { margin-left: 0; min-height: 36px; }
.solve-block { margin-top: 12px; padding: 14px 16px; border-radius: 10px; background: #f3f6fb; color: #27364d; }
.solve-block strong { font-size: 14px; }
.solve-block p { margin: 6px 0 0; line-height: 1.75; white-space: pre-wrap; }
.hint-block { background: #fff7e8; color: #754b12; }
.answer-block { background: #edf9f3; color: #175d3c; }
.ai-block { background: #eef4ff; color: #233e70; }
.panel-fade-enter-active, .panel-fade-leave-active { transition: opacity .18s ease-out, transform .18s ease-out; }
.panel-fade-enter-from, .panel-fade-leave-to { opacity: 0; transform: translateY(-4px); }
@media (prefers-reduced-motion: reduce) {
  .panel-fade-enter-active, .panel-fade-leave-active { transition: none; }
}
@media (max-width: 600px) {
  .quick-actions { display: grid; grid-template-columns: 1fr 1fr; }
  .quick-actions :deep(.el-button) { width: 100%; margin: 0; min-height: 44px; }
}
</style>

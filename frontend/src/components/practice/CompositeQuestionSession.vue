<template>
  <section class="demo-wrap">
    <div class="demo-toolbar">
      <el-button text @click="$emit('back')">← 返回练习模式</el-button>
      <span class="local-badge">本机保存进度 · 检查结果自动归入学情</span>
    </div>

    <div class="soft-card demo-hero">
      <div>
        <div class="demo-tags">
          <el-tag type="success" effect="light">{{ compositeDemo.subject }}</el-tag>
          <el-tag effect="plain">{{ compositeDemo.difficulty }}</el-tag>
          <span>{{ compositeDemo.concept }}</span>
        </div>
        <h2>{{ compositeDemo.title }}</h2>
        <p class="material">{{ compositeDemo.material }}</p>
      </div>
      <div class="hero-stats">
        <div><strong>{{ correctCount }}/{{ compositeDemo.questions.length }}</strong><span>答对小问</span></div>
        <div><strong>{{ formattedTime }}</strong><span>本次用时</span></div>
      </div>
    </div>

    <div class="soft-card progress-card">
      <div class="progress-copy">
        <span>整题进度</span>
        <strong>已完成 {{ checkedCount }} 问，答对 {{ correctCount }} 问</strong>
      </div>
      <el-progress :percentage="progress" :stroke-width="10" :show-text="false" />
      <div class="progress-actions">
        <el-button v-if="wrongCount && !wrongOnly" size="small" type="warning" plain @click="wrongOnly = true">只重练错的小问（{{ wrongCount }}）</el-button>
        <el-button v-if="wrongOnly" size="small" @click="wrongOnly = false">显示全部小问</el-button>
        <el-button size="small" text @click="resetDemo">清空本机进度</el-button>
      </div>
    </div>

    <article v-for="(question, index) in visibleQuestions" :key="question.id" class="soft-card question-card" :class="statusClass(question.id)">
      <div class="question-heading">
        <span class="question-number">{{ originalIndex(question.id) + 1 }}</span>
        <div>
          <h3>{{ question.title }}</h3>
          <p>第 {{ originalIndex(question.id) + 1 }} 问 · 可独立检查，不影响其他小问</p>
          <p v-if="question.relation" class="question-relation">关联提示：{{ question.relation }}</p>
        </div>
        <el-tag v-if="checks[question.id] === true" type="success">回答正确</el-tag>
        <el-tag v-else-if="checks[question.id] === false" type="danger">需要修改</el-tag>
      </div>
      <el-input
        v-model="answers[question.id]"
        type="textarea"
        :rows="2"
        :placeholder="index === 0 ? '输入这一问的答案，化学式可直接输入 H2、FeCl2…' : '输入这一问的答案…'"
        @input="!wrongOnly && (checks[question.id] = undefined)"
      />
      <div class="question-actions">
        <el-button type="primary" :loading="checking[question.id]" :disabled="!answers[question.id]?.trim() || checking[question.id]" @click="checkQuestion(question)">检查本问</el-button>
        <span v-if="checks[question.id] === true" class="feedback correct">掌握得不错，可以继续下一问。</span>
        <span v-else-if="checks[question.id] === false" class="feedback wrong">还差一步，先点“给我提示”，不必整题重做。</span>
      </div>
      <QuickSolvePanel :question="question" :material="compositeDemo.material" :student-answer="answers[question.id] || ''" />
    </article>

    <el-empty v-if="wrongOnly && !visibleQuestions.length" description="错误小问已修正，可以显示全部小问">
      <el-button @click="wrongOnly = false">显示全部小问</el-button>
    </el-empty>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { isAnswerCorrect } from '../../data/quickPracticeDemo'
import QuickSolvePanel from './QuickSolvePanel.vue'
import api from '../../api'

const props = defineProps({
  demo: { type: Object, required: true }
})
const compositeDemo = props.demo
defineEmits(['back'])
const STORAGE_KEY = `chemAI-demo:${localStorage.getItem('userId') || 'guest'}:${compositeDemo.id}`

function loadProgress() {
  try { return JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}') } catch { return {} }
}
const saved = loadProgress()
const answers = reactive(saved.answers || {})
const checks = reactive(saved.checks || {})
const checking = reactive({})
const startedAt = ref(Number(saved.startedAt) || Date.now())
const elapsedSeconds = ref(Math.max(0, Math.floor((Date.now() - startedAt.value) / 1000)))
const wrongOnly = ref(false)

const checkedCount = computed(() => compositeDemo.questions.filter(q => typeof checks[q.id] === 'boolean').length)
const correctCount = computed(() => compositeDemo.questions.filter(q => checks[q.id] === true).length)
const wrongCount = computed(() => compositeDemo.questions.filter(q => checks[q.id] === false).length)
const progress = computed(() => Math.round(correctCount.value / compositeDemo.questions.length * 100))
const visibleQuestions = computed(() => wrongOnly.value
  ? compositeDemo.questions.filter(q => checks[q.id] === false)
  : compositeDemo.questions)
const formattedTime = computed(() => {
  const minutes = Math.floor(elapsedSeconds.value / 60).toString().padStart(2, '0')
  const seconds = (elapsedSeconds.value % 60).toString().padStart(2, '0')
  return `${minutes}:${seconds}`
})

function originalIndex(id) { return compositeDemo.questions.findIndex(q => q.id === id) }
function statusClass(id) {
  if (checks[id] === true) return 'is-correct'
  if (checks[id] === false) return 'is-wrong'
  return ''
}
async function checkQuestion(question) {
  if (!answers[question.id]?.trim() || checking[question.id]) { if (!answers[question.id]?.trim()) ElMessage.warning('先写下这一问的答案再检查'); return }
  checking[question.id] = true
  const submittedAnswer = answers[question.id]
  try {
    const res = await api.post('/practice/submit-unified', {
      mode: 'COMPOSITE', subject: compositeDemo.subject, questionId: compositeDemo.id,
      answers: [{ itemId: question.id, userAnswer: submittedAnswer }]
    })
    checks[question.id] = Boolean(res.data.details?.[0]?.correct)
    ElMessage.success(checks[question.id] ? `第 ${originalIndex(question.id) + 1} 问回答正确，结果已归档` : '本问结果已归入学情')
  } catch {
    checks[question.id] = isAnswerCorrect(submittedAnswer, question.accepted, question.required)
    ElMessage.warning('当前为本地判分，本次结果尚未归档，请稍后重试')
  } finally { checking[question.id] = false }
}
function saveProgress() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ answers, checks, startedAt: startedAt.value }))
  } catch { /* 浏览器禁用存储时仍可正常练习 */ }
}
async function resetDemo() {
  try { await ElMessageBox.confirm('只会清除这道综合大题的本机作答进度，不会影响数据库。确定继续吗？', '清空本机进度', { type: 'warning' }) } catch { return }
  Object.keys(answers).forEach(key => delete answers[key])
  Object.keys(checks).forEach(key => delete checks[key])
  startedAt.value = Date.now()
  elapsedSeconds.value = 0
  wrongOnly.value = false
  try { localStorage.removeItem(STORAGE_KEY) } catch { /* 无需阻断 */ }
}

watch([answers, checks], saveProgress, { deep: true })
const timer = window.setInterval(() => {
  elapsedSeconds.value = Math.max(0, Math.floor((Date.now() - startedAt.value) / 1000))
  saveProgress()
}, 1000)
onBeforeUnmount(() => { window.clearInterval(timer); saveProgress() })
</script>

<style scoped>
.demo-wrap { width: 100%; margin: 0; }
.demo-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.local-badge { color: #52705f; background: #edf8f1; border: 1px solid #dcefe3; padding: 6px 10px; border-radius: 8px; font-size: 12px; }
.demo-hero { display: flex; justify-content: space-between; gap: 28px; background: linear-gradient(135deg, #fff 45%, #f0f8f5); }
.demo-tags { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; color: var(--ink-2); font-size: 13px; }
.demo-hero h2 { margin: 14px 0 10px; font-size: 23px; }
.material { margin: 0; max-width: 680px; color: #46546a; line-height: 1.9; }
.hero-stats { display: flex; align-items: center; gap: 24px; flex-shrink: 0; }
.hero-stats div { display: flex; flex-direction: column; align-items: center; gap: 6px; }
.hero-stats strong { font-size: 25px; color: #24866b; font-variant-numeric: tabular-nums; }
.hero-stats span { font-size: 12px; color: var(--ink-3); white-space: nowrap; }
.progress-card { margin: 16px 0; padding-top: 16px; padding-bottom: 16px; }
.progress-copy { display: flex; justify-content: space-between; gap: 12px; font-size: 13px; margin-bottom: 10px; }
.progress-copy strong { color: var(--ink-2); font-weight: 500; }
.progress-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
.question-card { margin-bottom: 16px; border-left: 4px solid transparent; }
.question-card.is-correct { border-left-color: #42b883; }
.question-card.is-wrong { border-left-color: #ef8b8b; }
.question-heading { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 15px; }
.question-heading > div { flex: 1; }
.question-heading h3 { margin: 0; font-size: 16px; line-height: 1.65; }
.question-heading p { margin: 4px 0 0; color: var(--ink-3); font-size: 12px; }
.question-number { flex-shrink: 0; display: grid; place-items: center; width: 30px; height: 30px; border-radius: 9px; background: #e9f3ff; color: #3b72ce; font-weight: 700; }
.question-actions { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-top: 12px; }
.feedback { font-size: 13px; }
.feedback.correct { color: #24866b; }
.feedback.wrong { color: #b65e5e; }
@media (max-width: 700px) {
  .demo-hero { flex-direction: column; gap: 18px; }
  .hero-stats { justify-content: flex-start; }
  .hero-stats div { align-items: flex-start; }
  .progress-copy { flex-direction: column; }
  .local-badge { line-height: 1.6; }
  .question-heading { flex-wrap: wrap; }
}
</style>

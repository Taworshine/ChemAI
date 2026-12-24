<template>
  <section class="quick-wrap">
    <div class="demo-toolbar">
      <el-button text @click="$emit('back')">← 返回练习模式</el-button>
      <span class="local-badge">题库练习 · 每次检查自动归入学情</span>
    </div>
    <div class="collection-toolbar soft-card">
      <el-select v-model="subject" aria-label="快速练习学科" style="width:130px" @change="load"><el-option v-for="item in subjects" :key="item" :label="item" :value="item" /></el-select>
      <span>已发布 {{ quickQuestions.length }} 题</span>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>
    <div class="soft-card quick-hero">
      <div><span class="eyebrow">快速练习</span><h2>一题一屏，卡住立即解决</h2><p>先独立作答；没有思路时按“提示 → 关键步骤 → 完整答案”逐级获取帮助。</p></div>
      <div class="session-stats"><div><strong>{{ formattedTime }}</strong><span>本次用时</span></div><div><strong>{{ completed }}</strong><span>已检查题数</span></div></div>
    </div>
    <el-skeleton v-if="loading" :rows="5" animated class="soft-card loading-card" />
    <el-result v-else-if="loadError" icon="error" title="快速练习加载失败" :sub-title="loadError"><template #extra><el-button type="primary" @click="load">重新加载</el-button></template></el-result>
    <el-empty v-else-if="!quickQuestions.length" :description="`${subject}暂未发布快速练习，可切换学科或联系老师`" />
    <div v-else-if="current" class="soft-card question-stage">
      <div class="stage-head">
        <div class="question-meta"><el-tag :color="subjectColor" effect="dark">{{ current.subject }}</el-tag><span>第 {{ currentIndex + 1 }} / {{ quickQuestions.length }} 题</span></div>
        <div class="stage-dots" aria-label="题目进度"><button v-for="(q, i) in quickQuestions" :key="q.id" :class="{ active: i === currentIndex, done: results[q.id] === true }" :aria-label="`切换到第 ${i + 1} 题`" @click="goTo(i)">{{ i + 1 }}</button></div>
      </div>
      <p class="quick-material">{{ current.material }}</p><h3>{{ current.title }}</h3>
      <el-input v-model="answer" type="textarea" :rows="3" placeholder="输入简短答案，按 Ctrl + Enter 立即检查" @keydown.ctrl.enter="checkAnswer" @input="resetFeedback" />
      <div class="primary-actions"><el-button type="primary" size="large" :loading="checking" :disabled="!answer.trim() || checking" @click="checkAnswer">立即检查</el-button><span v-if="checked" :class="['instant-feedback', correct ? 'good' : 'bad']">{{ correct ? '回答正确，可以进入下一题。' : '答案还不完整，先看一个提示再试。' }}</span></div>
      <QuickSolvePanel :key="current.id" :question="current" :material="current.material" :student-answer="answer" @tool-used="recordTool" />
      <div class="stage-footer"><div class="tool-usage"><span>本题已用帮助：</span><template v-if="toolsUsed.length">{{ toolsUsed.join('、') }}</template><span v-else>尚未使用</span></div><el-button type="success" plain @click="nextQuestion">{{ currentIndex === quickQuestions.length - 1 ? '回到第 1 题' : '下一题 →' }}</el-button></div>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { isAnswerCorrect } from '../../data/quickPracticeDemo'
import QuickSolvePanel from './QuickSolvePanel.vue'
import api from '../../api'

defineEmits(['back'])
const route = useRoute()
const subjects = ['语文', '数学', '英语', '物理', '化学', '生物', '政治', '历史', '地理']
const requestedSubject = String(route.query.subject || '')
const subject = ref(subjects.includes(requestedSubject) ? requestedSubject : '化学')
const quickQuestions = ref([])
const loading = ref(false)
const loadError = ref('')
const currentIndex = ref(0)
const answer = ref('')
const checked = ref(false)
const correct = ref(false)
const checking = ref(false)
const results = ref({})
const toolsUsed = ref([])
const startedAt = Date.now()
const elapsedSeconds = ref(0)
const current = computed(() => quickQuestions.value[currentIndex.value] || null)
const completed = computed(() => Object.keys(results.value).length)
const formattedTime = computed(() => `${Math.floor(elapsedSeconds.value / 60).toString().padStart(2, '0')}:${(elapsedSeconds.value % 60).toString().padStart(2, '0')}`)
const subjectColor = computed(() => ({ 化学: '#38a991', 物理: '#e68a45', 数学: '#5b7ee4' }[current.value?.subject] || '#4a7dff'))
const toolNames = { hint: '提示', steps: '关键步骤', answer: '完整答案', ai: 'AI 答疑' }
async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await api.get('/unified-question/published', { params: { mode: 'QUICK', subject: subject.value } })
    quickQuestions.value = res.data || []
    const requestedId = String(route.query.questionId || '')
    const targetIndex = quickQuestions.value.findIndex(item => String(item.id) === requestedId)
    loadQuestion(targetIndex >= 0 ? targetIndex : 0)
    results.value = {}
  } catch (error) {
    quickQuestions.value = []
    loadError.value = error.response?.data?.msg || error.message || '请检查网络后重试'
  } finally { loading.value = false }
}
async function checkAnswer() {
  if (!answer.value.trim() || checking.value || !current.value) { if (!answer.value.trim()) ElMessage.warning('先输入一个简短答案'); return }
  checking.value = true
  const question = current.value
  const submittedAnswer = answer.value
  try {
    const res = await api.post('/practice/submit-unified', {
      mode: 'QUICK', subject: question.subject, questionId: question.id,
      answers: [{ itemId: 'main', userAnswer: submittedAnswer }]
    })
    correct.value = Boolean(res.data.details?.[0]?.correct)
    ElMessage.success(correct.value ? '回答正确，结果已归入学情' : '本次作答已归入学情')
  } catch {
    // 接口异常时仍提供即时反馈，但明确说明这次结果没有归档。
    correct.value = isAnswerCorrect(submittedAnswer, question.accepted, question.required)
    ElMessage.warning('当前为本地判分，本次结果尚未归档，请稍后重试')
  } finally {
    checked.value = true
    results.value = { ...results.value, [question.id]: correct.value }
    checking.value = false
  }
}
function resetFeedback() { checked.value = false; correct.value = false }
function recordTool(type) { if (!toolsUsed.value.includes(toolNames[type])) toolsUsed.value.push(toolNames[type]) }
function loadQuestion(index) { currentIndex.value = index; answer.value = ''; checked.value = false; correct.value = false; toolsUsed.value = [] }
function nextQuestion() { if (quickQuestions.value.length) loadQuestion((currentIndex.value + 1) % quickQuestions.value.length) }
function goTo(index) { loadQuestion(index) }
const timer = window.setInterval(() => { elapsedSeconds.value = Math.floor((Date.now() - startedAt) / 1000) }, 1000)
onMounted(load)
onBeforeUnmount(() => window.clearInterval(timer))
</script>

<style scoped>
.quick-wrap { width: 100%; margin: 0; }
.demo-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.local-badge { color: #52705f; background: #edf8f1; border: 1px solid #dcefe3; padding: 6px 10px; border-radius: 8px; font-size: 12px; line-height: 1.6; }
.collection-toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.collection-toolbar span { color: var(--ink-3); font-size: 13px; }
.loading-card { padding: 24px; }
.quick-hero { display: flex; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 16px; background: linear-gradient(135deg, #fff 35%, #fff5e9); }
.eyebrow { color: #d47b32; font-size: 12px; font-weight: 700; letter-spacing: 2px; }
.quick-hero h2 { margin: 8px 0; font-size: 23px; }
.quick-hero p { margin: 0; color: var(--ink-2); line-height: 1.7; }
.session-stats { display: flex; gap: 22px; flex-shrink: 0; }
.session-stats div { display: flex; flex-direction: column; align-items: center; gap: 5px; }
.session-stats strong { color: #cb7838; font-size: 24px; font-variant-numeric: tabular-nums; }
.session-stats span { font-size: 12px; color: var(--ink-3); white-space: nowrap; }
.question-stage { padding: 26px; }
.stage-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.question-meta { display: flex; align-items: center; gap: 10px; color: var(--ink-3); font-size: 13px; }
.stage-dots { display: flex; flex-wrap: wrap; gap: 7px; }
.stage-dots button { width: 30px; height: 30px; border: 1px solid #e2e7f0; border-radius: 8px; background: #f7f9fc; color: var(--ink-2); cursor: pointer; }
.stage-dots button.active { border-color: #4a7dff; background: #edf3ff; color: #3769d5; }
.stage-dots button.done { border-color: #9dd9c5; color: #24866b; }
.quick-material { margin: 24px 0 8px; color: var(--ink-3); font-size: 13px; }
.question-stage h3 { margin: 0 0 18px; font-size: 20px; line-height: 1.65; }
.primary-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 14px; margin-top: 14px; }
.instant-feedback { font-size: 14px; }
.instant-feedback.good { color: #24866b; }
.instant-feedback.bad { color: #b65e5e; }
.stage-footer { display: flex; justify-content: space-between; align-items: center; gap: 16px; border-top: 1px solid var(--line); margin-top: 20px; padding-top: 18px; }
.tool-usage { color: var(--ink-2); font-size: 12px; line-height: 1.7; }
.tool-usage > span:first-child { color: var(--ink-3); }
@media (max-width: 650px) { .quick-hero { align-items: flex-start; flex-direction: column; } .session-stats { width: 100%; justify-content: flex-start; } .session-stats div { align-items: flex-start; } .question-stage { padding: 20px; } .stage-footer { align-items: flex-start; flex-direction: column; } .stage-footer .el-button { width: 100%; } }
</style>

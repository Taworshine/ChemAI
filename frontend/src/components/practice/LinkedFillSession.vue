<template>
  <section class="demo-wrap">
    <div class="soft-card linked-hero">
      <div class="demo-tags"><el-tag type="success">{{ demo.subject }}</el-tag><span>{{ demo.concept }}</span></div>
      <h2>{{ demo.title }}</h2>
      <p class="material">{{ demo.material }}</p>
      <div class="relation-flow" aria-label="填空关联顺序">
        <template v-for="(blank, index) in demo.blanks" :key="blank.id"><b v-if="index">→</b><span>第 {{ index + 1 }} 空</span></template>
      </div>
    </div>

    <div class="soft-card summary-bar">
      <div><strong>{{ correctCount }}/{{ demo.blanks.length }}</strong><span>关联空已答对</span></div>
      <el-progress :percentage="progress" :stroke-width="10" :show-text="false" />
      <div class="summary-actions">
        <el-button type="primary" :loading="checking.all" :disabled="checking.all" @click="checkAll">检查整题</el-button>
        <el-button v-if="wrongCount && !wrongOnly" type="warning" plain @click="wrongOnly = true">只重练错误空（{{ wrongCount }}）</el-button>
        <el-button v-if="wrongOnly" @click="wrongOnly = false">显示全部空</el-button>
        <el-button text @click="resetDemo">清空本机进度</el-button>
      </div>
    </div>

    <article v-for="(blank, index) in visibleBlanks" :key="blank.id" class="soft-card blank-card" :class="statusClass(blank.id)">
      <div class="blank-head"><span class="step">{{ originalIndex(blank.id) + 1 }}</span><label :for="blank.id">{{ blank.label }}</label><el-tag v-if="checks[blank.id] === true" type="success">正确</el-tag><el-tag v-else-if="checks[blank.id] === false" type="danger">再想想</el-tag></div>
      <div class="answer-line"><el-input :id="blank.id" v-model="answers[blank.id]" placeholder="输入答案" @input="!wrongOnly && (checks[blank.id] = undefined)" @keyup.enter="checkBlank(blank)" /><el-button type="primary" plain :loading="checking[blank.id]" :disabled="!answers[blank.id]?.trim() || checking[blank.id]" @click="checkBlank(blank)">检查本空</el-button></div>
      <div class="relation-note"><span>前后联系</span>{{ blank.relation || '结合前面已经确定的结论完成本空。' }}</div>
      <p v-if="checks[blank.id] === true" class="feedback correct">这一空已掌握，可以把结论带入下一空。</p>
      <p v-else-if="checks[blank.id] === false" class="feedback wrong">先回顾上一空的结论，再使用提示，不用从头重做。</p>
      <QuickSolvePanel :question="blank" :material="demo.material" :student-answer="answers[blank.id] || ''" />
    </article>
    <el-empty v-if="wrongOnly && !visibleBlanks.length" description="错误空已修正，可以显示全部空"><el-button @click="wrongOnly = false">显示全部空</el-button></el-empty>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { isAnswerCorrect } from '../../data/quickPracticeDemo'
import QuickSolvePanel from './QuickSolvePanel.vue'
import api from '../../api'

const props = defineProps({ demo: { type: Object, required: true } })
const answers = reactive({})
const checks = reactive({})
const checking = reactive({ all: false })
const startedAt = ref(Date.now())
const wrongOnly = ref(false)
const storageKey = computed(() => `chemAI-demo:${localStorage.getItem('userId') || 'guest'}:${props.demo.id}`)
const correctCount = computed(() => props.demo.blanks.filter(b => checks[b.id] === true).length)
const wrongCount = computed(() => props.demo.blanks.filter(b => checks[b.id] === false).length)
const progress = computed(() => Math.round(correctCount.value / props.demo.blanks.length * 100))
const visibleBlanks = computed(() => wrongOnly.value ? props.demo.blanks.filter(b => checks[b.id] === false) : props.demo.blanks)
function originalIndex(id) { return props.demo.blanks.findIndex(b => b.id === id) }
function statusClass(id) { return checks[id] === true ? 'is-correct' : checks[id] === false ? 'is-wrong' : '' }
async function submitBlanks(blanks) {
  const res = await api.post('/practice/submit-unified', {
    mode: 'LINKED', subject: props.demo.subject, questionId: props.demo.id,
    answers: blanks.map(blank => ({ itemId: blank.id, userAnswer: answers[blank.id] || '' }))
  })
  for (const detail of res.data.details || []) checks[detail.itemId] = Boolean(detail.correct)
}
async function checkBlank(blank) {
  if (!answers[blank.id]?.trim() || checking[blank.id]) { if (!answers[blank.id]?.trim()) ElMessage.warning('先填写这一空再检查'); return }
  checking[blank.id] = true
  try {
    await submitBlanks([blank])
    ElMessage.success('本空结果已归入学情')
  } catch {
    checks[blank.id] = isAnswerCorrect(answers[blank.id], blank.accepted, blank.required)
    ElMessage.warning('当前为本地判分，本次结果尚未归档，请稍后重试')
  } finally { checking[blank.id] = false }
}
async function checkAll() {
  if (!props.demo.blanks.some(b => answers[b.id]?.trim()) || checking.all) { if (!props.demo.blanks.some(b => answers[b.id]?.trim())) ElMessage.warning('至少填写一个空，再检查整题'); return }
  checking.all = true
  try {
    await submitBlanks(props.demo.blanks)
    ElMessage.success(`整题检查完成：答对 ${correctCount.value} 空，结果已归入学情`)
  } catch {
    props.demo.blanks.forEach(blank => { checks[blank.id] = Boolean(answers[blank.id]?.trim()) && isAnswerCorrect(answers[blank.id], blank.accepted, blank.required) })
    ElMessage.warning('当前为本地判分，本次结果尚未归档，请稍后重试')
  } finally { checking.all = false }
}
function saveProgress() { try { localStorage.setItem(storageKey.value, JSON.stringify({ answers, checks, startedAt: startedAt.value })) } catch { /* 存储不可用时仍可练习 */ } }
function restoreProgress() {
  let saved = {}
  try { saved = JSON.parse(localStorage.getItem(storageKey.value) || '{}') } catch { /* 使用空进度 */ }
  Object.keys(answers).forEach(key => delete answers[key])
  Object.keys(checks).forEach(key => delete checks[key])
  Object.assign(answers, saved.answers || {})
  Object.assign(checks, saved.checks || {})
  startedAt.value = Number(saved.startedAt) || Date.now()
  wrongOnly.value = false
}
async function resetDemo() {
  try { await ElMessageBox.confirm('只会清除这道关联填空的本机进度，不会影响数据库。确定继续吗？', '清空本机进度', { type: 'warning' }) } catch { return }
  Object.keys(answers).forEach(key => delete answers[key])
  Object.keys(checks).forEach(key => delete checks[key])
  startedAt.value = Date.now()
  wrongOnly.value = false
  try { localStorage.removeItem(storageKey.value) } catch { /* 无需阻断 */ }
}
watch(() => props.demo.id, restoreProgress, { immediate: true })
watch([answers, checks], saveProgress, { deep: true })
onBeforeUnmount(saveProgress)
</script>

<style scoped>
.demo-wrap { width: 100%; margin: 0; }
.linked-hero { background: linear-gradient(135deg, #fff 40%, #f2f0ff); }
.demo-tags { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; color: var(--ink-2); font-size: 13px; }
.linked-hero h2 { margin: 14px 0 10px; font-size: 23px; }
.material { margin: 0; color: #46546a; line-height: 1.9; }
.relation-flow { display: flex; align-items: center; flex-wrap: wrap; gap: 9px; margin-top: 18px; }
.relation-flow span { padding: 7px 12px; border-radius: 9px; background: #eeebff; color: #6552a4; font-size: 13px; }
.relation-flow b { color: #a396c7; }
.summary-bar { display: grid; grid-template-columns: auto 1fr; align-items: center; gap: 12px 20px; margin: 16px 0; }
.summary-bar > div:first-child { display: flex; flex-direction: column; gap: 4px; }
.summary-bar strong { font-size: 22px; color: #6c57ad; }
.summary-bar span { font-size: 12px; color: var(--ink-3); }
.summary-actions { grid-column: 1 / -1; display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; }
.blank-card { margin-bottom: 16px; border-left: 4px solid transparent; }
.blank-card.is-correct { border-left-color: #42b883; }
.blank-card.is-wrong { border-left-color: #ef8b8b; }
.blank-head { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.blank-head label { flex: 1; font-weight: 600; line-height: 1.6; }
.step { display: grid; place-items: center; width: 28px; height: 28px; border-radius: 50%; background: #eeebff; color: #6552a4; font-size: 13px; font-weight: 700; }
.answer-line { display: flex; align-items: center; gap: 10px; }
.relation-note { margin-top: 12px; padding: 10px 12px; background: #f8f7fd; border-radius: 8px; color: #625b77; font-size: 13px; line-height: 1.65; }
.relation-note span { color: #6c57ad; font-weight: 600; margin-right: 8px; }
.feedback { margin: 10px 0 0; font-size: 13px; }
.correct { color: #24866b; }
.wrong { color: #b65e5e; }
@media (max-width: 600px) { .answer-line { align-items: stretch; flex-direction: column; } .summary-bar { grid-template-columns: 90px 1fr; } .summary-actions { justify-content: flex-start; } }
</style>

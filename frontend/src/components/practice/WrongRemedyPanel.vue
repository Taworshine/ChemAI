<template>
  <div class="remedy">
    <button class="remedy-entry" type="button" :aria-expanded="expanded" @click="expanded = !expanded">
      <span><el-icon><FirstAidKit /></el-icon>错题一键补救</span>
      <small>约 2 分钟 · 不改写练习记录</small>
      <el-icon><ArrowDown v-if="!expanded" /><ArrowUp v-else /></el-icon>
    </button>

    <transition name="remedy-fade">
      <div v-if="expanded" class="remedy-body">
        <div class="remedy-path" aria-label="错题补救步骤">
          <button type="button" :class="{ active: active === 'retry', done: retryState === 'correct' }" @click="startRetry">
            <b>1</b><span>再试一次<small>重练当前错题</small></span>
          </button>
          <button type="button" :class="{ active: active === 'hint', done: Boolean(hint) }" :disabled="hintLoading" @click="showHint">
            <b>2</b><span>{{ hintLoading ? '正在定位…' : '只讲卡点' }}<small>不展开整题答案</small></span>
          </button>
          <button type="button" :class="{ active: active === 'similar', done: similarCheck?.correct }" :disabled="similarLoading" @click="makeSimilar">
            <b>3</b><span>{{ similarLoading ? '正在生成…' : '来一道同类小题' }}<small>立即检验理解</small></span>
          </button>
        </div>

        <section v-if="active === 'retry'" class="remedy-stage" aria-live="polite">
          <h4>不看原答案，再作答一次</h4>
          <p class="question-copy">{{ detail.content }}</p>
          <el-input ref="retryInput" v-model="retryAnswer" type="textarea" :rows="2" resize="none" placeholder="重新写下答案，按 Ctrl + Enter 检查" @keydown.ctrl.enter="checkRetry" />
          <div class="stage-actions">
            <el-button type="primary" :disabled="!retryAnswer.trim()" @click="checkRetry">检查重试答案</el-button>
            <span v-if="retryState === 'correct'" class="feedback correct">这次答对了，继续做一道同类题巩固。</span>
            <span v-else-if="retryState === 'wrong'" class="feedback wrong">还差一点，进入“只讲卡点”定位问题。</span>
          </div>
        </section>

        <section v-else-if="active === 'hint'" class="remedy-stage" aria-live="polite">
          <h4>只定位这一步的卡点</h4>
          <div class="compare-line"><span>你的上次答案</span><p>{{ detail.userAnswer || '（未作答）' }}</p></div>
          <el-skeleton v-if="hintLoading" :rows="2" animated />
          <div v-else-if="hint" class="hint-content">{{ hint }}</div>
          <el-alert v-else-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />
        </section>

        <section v-else-if="active === 'similar'" class="remedy-stage" aria-live="polite">
          <div class="similar-heading"><div><h4>同类题即时验收</h4><p>{{ similarFallback ? '内置巩固题兜底' : 'AI 临时生成' }} · 不进入教师题库</p></div><el-button v-if="similar" text :loading="similarLoading" @click="regenerateSimilar">换一道</el-button></div>
          <el-skeleton v-if="similarLoading" :rows="3" animated />
          <template v-else-if="similar">
            <p class="similar-question">{{ similar.question }}</p>
            <el-input v-model="similarAnswer" type="textarea" :rows="2" resize="none" placeholder="写下同类题答案" @input="similarCheck = null" />
            <div class="stage-actions">
              <el-button type="primary" :loading="checkLoading" :disabled="!similarAnswer.trim()" @click="checkSimilar">检查同类题</el-button>
              <el-button text @click="analysisVisible = !analysisVisible">{{ analysisVisible ? '收起答案与解析' : '查看答案与解析' }}</el-button>
            </div>
            <el-alert v-if="similarCheck" class="check-result" :title="similarCheck.feedback" :type="similarCheck.correct ? 'success' : 'warning'" :closable="false" show-icon />
            <div v-if="analysisVisible" class="similar-analysis"><strong>参考答案</strong><p>{{ similar.answer }}</p><strong>解析</strong><p>{{ similar.analysis }}</p></div>
          </template>
          <el-alert v-else-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />
        </section>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowDown, ArrowUp, FirstAidKit } from '@element-plus/icons-vue'
import api from '../../api'

const props = defineProps({
  detail: { type: Object, required: true },
  subject: { type: String, default: '' }
})
const expanded = ref(false)
const active = ref('retry')
const retryInput = ref(null)
const retryAnswer = ref('')
const retryState = ref('')
const hint = ref('')
const hintLoading = ref(false)
const similar = ref(null)
const similarLoading = ref(false)
const similarFallback = ref(false)
const similarAnswer = ref('')
const similarCheck = ref(null)
const checkLoading = ref(false)
const analysisVisible = ref(false)
const errorMessage = ref('')

function normalize(value) {
  return String(value || '').toLowerCase().replace(/\s+/g, '')
    .replace(/[（）]/g, char => char === '（' ? '(' : ')')
    .replace(/[，。]/g, char => char === '，' ? ',' : '.').replace(/↑/g, '')
}
function startRetry() {
  active.value = 'retry'
  errorMessage.value = ''
  nextTick(() => retryInput.value?.focus())
}
async function checkRetry() {
  if (!retryAnswer.value.trim()) return
  try {
    const res = await request({
      question: props.detail.content, studentAnswer: retryAnswer.value,
      referenceAnswer: props.detail.rightAnswer, quickSolution: '', mode: 'check'
    })
    retryState.value = /判定[：:]\s*回答正确/.test(res.content) ? 'correct' : 'wrong'
  } catch {
    retryState.value = normalize(retryAnswer.value) === normalize(props.detail.rightAnswer) ? 'correct' : 'wrong'
  }
  if (retryState.value === 'correct') ElMessage.success('原题重练正确')
}

async function request(payload) {
  const res = await api.post('/quick-solve', payload, { timeout: 40000 })
  return res.data
}
async function showHint() {
  active.value = 'hint'
  if (hint.value || hintLoading.value) return
  hintLoading.value = true
  errorMessage.value = ''
  try {
    const res = await request({
      question: props.detail.content, studentAnswer: props.detail.userAnswer,
      referenceAnswer: props.detail.rightAnswer, quickSolution: '', mode: 'hint'
    })
    hint.value = res.content
  } catch (error) {
    errorMessage.value = error.response?.data?.detail || '卡点分析暂时不可用，请稍后重试。'
  } finally { hintLoading.value = false }
}

function extractSection(text, label, following) {
  const tail = following.length ? `(?=\\n(?:${following.join('|')})[：:]|$)` : '$'
  return String(text || '').match(new RegExp(`(?:^|\\n)\\s*${label}[：:]\\s*([\\s\\S]*?)${tail}`))?.[1]?.trim() || ''
}
function parseSimilar(text) {
  const question = extractSection(text, '题目', ['参考答案', '解析'])
  const answer = extractSection(text, '参考答案', ['解析'])
  const analysis = extractSection(text, '解析', [])
  if (!question || !answer) throw new Error('同类题格式不完整，请点击“换一道”重新生成')
  return { question, answer, analysis: analysis || '对照参考答案，检查核心概念和关键条件是否一致。' }
}
async function makeSimilar() {
  active.value = 'similar'
  if (similar.value || similarLoading.value) return
  similarLoading.value = true
  errorMessage.value = ''
  similarCheck.value = null
  analysisVisible.value = false
  similarFallback.value = false
  try {
    const res = await request({
      material: `学科：${props.subject}`, question: props.detail.content,
      studentAnswer: props.detail.userAnswer, referenceAnswer: props.detail.rightAnswer,
      quickSolution: '', mode: 'similar'
    })
    similar.value = parseSimilar(res.content)
    similarFallback.value = Boolean(res.fallback)
    similarAnswer.value = ''
  } catch {
    // 即使网络或模型服务异常，也保留一个围绕原题的可作答巩固任务。
    similar.value = {
      question: `不看原题答案，请说明这道题的核心判断依据，并举出一个运用相同规律的新例子。原题：${props.detail.content}`,
      answer: '能正确说明原题的核心规律，并举出条件、规律和结论相符的新例子。',
      analysis: '重点检查新例子是否与原题使用同一概念、公式或反应规律。'
    }
    similarFallback.value = true
    similarAnswer.value = ''
  } finally { similarLoading.value = false }
}
function regenerateSimilar() {
  similar.value = null
  makeSimilar()
}
async function checkSimilar() {
  if (!similarAnswer.value.trim() || !similar.value || checkLoading.value) return
  checkLoading.value = true
  errorMessage.value = ''
  try {
    const res = await request({
      question: similar.value.question, studentAnswer: similarAnswer.value,
      referenceAnswer: similar.value.answer, quickSolution: similar.value.analysis, mode: 'check'
    })
    const correct = /判定[：:]\s*回答正确/.test(res.content)
    const feedback = extractSection(res.content, '反馈', []) || res.content
    similarCheck.value = { correct, feedback }
    if (correct) ElMessage.success('同类题已通过，补救完成')
  } catch {
    // AI 不可用时不把开放题参考答案当作唯一字符串强制判分。
    analysisVisible.value = true
    similarCheck.value = {
      correct: false,
      feedback: 'AI 判分暂时不可用，请对照参考答案与解析自评；本次不计为自动通过。'
    }
  } finally { checkLoading.value = false }
}
</script>

<style scoped>
.remedy { margin-top: 12px; }
.remedy-entry { display: flex; align-items: center; gap: 12px; width: 100%; min-height: 44px; padding: 8px 12px; border: 1px solid #f1ccd5; border-radius: 9px; background: #fff8fa; color: #a34d69; cursor: pointer; transition: border-color .2s, background .2s; }
.remedy-entry:hover { border-color: #df9fb2; background: #fff3f6; }
.remedy-entry:focus-visible { outline: 3px solid rgba(197,95,128,.2); outline-offset: 2px; }
.remedy-entry > span { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 700; }
.remedy-entry > small { flex: 1; color: #8b6c78; text-align: left; font-size: 11px; }
.remedy-body { padding-top: 12px; }
.remedy-path { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
.remedy-path button { display: flex; align-items: center; gap: 8px; min-height: 58px; padding: 9px 10px; border: 1px solid #e3e8f1; border-radius: 10px; background: #fff; color: #3d4d64; text-align: left; cursor: pointer; transition: border-color .18s, transform .18s; }
.remedy-path button:hover { transform: translateY(-1px); border-color: #a9bce5; }
.remedy-path button:focus-visible { outline: 3px solid rgba(74,125,255,.25); outline-offset: 2px; }
.remedy-path button.active { border-color: #7d9fe1; background: #f2f6ff; }
.remedy-path button.done { border-color: #91cdb7; background: #f1faf5; }
.remedy-path button:disabled { cursor: wait; opacity: .7; }
.remedy-path b { display: grid; place-items: center; width: 24px; height: 24px; flex-shrink: 0; border-radius: 50%; background: #edf2fa; color: #4c6797; font-size: 12px; }
.remedy-path span { display: flex; flex-direction: column; gap: 3px; font-size: 13px; font-weight: 600; }
.remedy-path small { color: #748299; font-size: 10px; font-weight: 400; }
.remedy-stage { margin-top: 10px; padding: 15px; border-radius: 10px; background: #fff; }
.remedy-stage h4 { margin: 0 0 10px; color: #33445d; font-size: 14px; }
.question-copy, .similar-question { margin: 0 0 12px; color: #3b4c63; font-size: 14px; line-height: 1.7; }
.stage-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; margin-top: 10px; }
.feedback { font-size: 12px; line-height: 1.6; }
.feedback.correct { color: #24866b; }
.feedback.wrong { color: #b65e5e; }
.compare-line { display: flex; gap: 12px; margin-bottom: 10px; color: #748299; font-size: 12px; }
.compare-line p { margin: 0; color: #9b5268; }
.hint-content { padding: 12px 14px; border-radius: 8px; background: #fff7e9; color: #735124; font-size: 14px; line-height: 1.75; white-space: pre-wrap; }
.similar-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.similar-heading p { margin: -5px 0 10px; color: #7a889c; font-size: 11px; }
.check-result { margin-top: 12px; }
.similar-analysis { margin-top: 12px; padding: 12px 14px; border-radius: 8px; background: #f4f7fb; color: #42526a; font-size: 13px; }
.similar-analysis p { margin: 5px 0 12px; line-height: 1.7; white-space: pre-wrap; }
.similar-analysis p:last-child { margin-bottom: 0; }
.remedy-fade-enter-active, .remedy-fade-leave-active { transition: opacity .18s ease-out, transform .18s ease-out; }
.remedy-fade-enter-from, .remedy-fade-leave-to { opacity: 0; transform: translateY(-4px); }
@media (max-width: 600px) {
  .remedy-entry > small { display: none; }
  .remedy-entry > span { flex: 1; }
  .remedy-path { grid-template-columns: 1fr; }
  .remedy-path button { min-height: 52px; }
  .stage-actions { align-items: stretch; flex-direction: column; }
  .stage-actions .el-button { width: 100%; margin: 0; min-height: 44px; }
}
@media (prefers-reduced-motion: reduce) {
  .remedy-entry, .remedy-path button, .remedy-fade-enter-active, .remedy-fade-leave-active { transition: none; }
}
</style>

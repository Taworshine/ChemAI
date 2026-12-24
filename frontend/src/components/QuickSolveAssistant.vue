<template>
  <button class="assistant-fab" type="button" aria-label="打开 30 秒解题助手" @click="open()">
    <el-icon :size="21"><MagicStick /></el-icon>
    <span><strong>30 秒解题助手</strong><small>先给思路，再看解析</small></span>
  </button>

  <el-dialog v-model="visible" width="680px" class="quick-solve-dialog" destroy-on-close @opened="focusInput">
    <template #header>
      <div class="assistant-title">
        <span class="title-icon"><el-icon><MagicStick /></el-icon></span>
        <div><h2>30 秒解题助手</h2><p>先看三行关键思路，完整解析按需展开</p></div>
      </div>
    </template>

    <div class="ask-area">
      <label for="quick-question">把题目粘贴到这里</label>
      <el-input ref="questionInput" id="quick-question" v-model="question" type="textarea" :rows="4" maxlength="2000" show-word-limit resize="none" placeholder="例如：铁与足量稀盐酸反应，产生的气体是什么？" @keydown.ctrl.enter="solve" />
      <div class="ask-footer">
        <span>Ctrl + Enter 快速提问</span>
        <el-button type="primary" :loading="loading" :disabled="question.trim().length < 2" @click="solve">
          {{ loading ? '正在提炼思路…' : '立即获取思路' }}
        </el-button>
      </div>
    </div>

    <el-alert v-if="errorMessage" class="assistant-alert" :title="errorMessage" type="error" :closable="false" show-icon />

    <section v-if="hasResult" class="solve-result" aria-live="polite">
      <div class="result-meta">
        <span>{{ fallback ? '内置思路兜底' : 'AI 快速解答' }}</span>
        <span>本次用时约 {{ elapsed }} 秒</span>
      </div>
      <div class="insight primary">
        <span>核心结论</span><strong>{{ result.core }}</strong>
      </div>
      <div class="insight-grid">
        <div class="insight"><span>关键一步</span><p>{{ result.keyStep }}</p></div>
        <div class="insight"><span>下一步提示</span><p>{{ result.nextStep }}</p></div>
      </div>
      <button class="analysis-toggle" type="button" :aria-expanded="analysisVisible" @click="analysisVisible = !analysisVisible">
        {{ analysisVisible ? '收起完整解析' : '展开完整解析' }}
        <el-icon><ArrowDown v-if="!analysisVisible" /><ArrowUp v-else /></el-icon>
      </button>
      <transition name="analysis-fade">
        <div v-if="analysisVisible" class="full-analysis">{{ result.full }}</div>
      </transition>
      <div class="result-actions">
        <el-button text @click="reset">换一道题</el-button>
        <el-button plain @click="solve" :loading="loading">重新生成</el-button>
      </div>
    </section>
    <div v-else-if="!loading" class="assistant-example">
      <span>返回结构</span>
      <div><b>01</b>核心结论<b>02</b>关键一步<b>03</b>下一步提示</div>
    </div>
  </el-dialog>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ArrowDown, ArrowUp, MagicStick } from '@element-plus/icons-vue'
import api from '../api'

const visible = ref(false)
const question = ref('')
const material = ref('')
const studentAnswer = ref('')
const referenceAnswer = ref('')
const quickSolution = ref('')
const loading = ref(false)
const fallback = ref(false)
const elapsed = ref(0)
const errorMessage = ref('')
const analysisVisible = ref(false)
const questionInput = ref(null)
const result = reactive({ core: '', keyStep: '', nextStep: '', full: '' })
const hasResult = computed(() => Boolean(result.core || result.keyStep || result.nextStep || result.full))

function clearResult() {
  Object.assign(result, { core: '', keyStep: '', nextStep: '', full: '' })
  errorMessage.value = ''
  analysisVisible.value = false
}

function open(prefill = {}) {
  const nextQuestion = String(prefill.question || '')
  if (nextQuestion && nextQuestion !== question.value) clearResult()
  if (nextQuestion) question.value = nextQuestion
  material.value = String(prefill.material || '')
  studentAnswer.value = String(prefill.studentAnswer || '')
  referenceAnswer.value = String(prefill.referenceAnswer || '')
  quickSolution.value = String(prefill.quickSolution || '')
  visible.value = true
}

function onOpenEvent(event) { open(event.detail || {}) }
function focusInput() { nextTick(() => questionInput.value?.focus()) }
function reset() {
  question.value = ''
  material.value = ''
  studentAnswer.value = ''
  referenceAnswer.value = ''
  quickSolution.value = ''
  clearResult()
  focusInput()
}

function parseSolution(text) {
  const labels = [
    ['core', ['核心结论', '结论']],
    ['keyStep', ['关键一步', '关键步骤']],
    ['nextStep', ['下一步提示', '下一步']],
    ['full', ['完整解析', '详细解析']]
  ]
  const parsed = { core: '', keyStep: '', nextStep: '', full: '' }
  let current = null
  for (const line of String(text || '').split('\n')) {
    const matched = labels.find(([, names]) => names.some(name => new RegExp(`^\\s*${name}[：:]`).test(line)))
    if (matched) {
      current = matched[0]
      const value = line.replace(/^\s*[^：:]+[：:]\s*/, '').trim()
      parsed[current] += `${parsed[current] ? '\n' : ''}${value}`
    } else if (current) {
      parsed[current] += `\n${line}`
    } else if (line.trim()) {
      parsed.full += `${parsed.full ? '\n' : ''}${line.trim()}`
    }
  }
  Object.keys(parsed).forEach(key => { parsed[key] = parsed[key].trim() })
  if (!parsed.core && !parsed.keyStep && !parsed.nextStep && parsed.full) {
    const lines = parsed.full.split('\n').filter(Boolean)
    parsed.core = lines[0] || parsed.full
    parsed.keyStep = lines[1] || '根据结论检查题目条件，找到最关键的对应关系。'
    parsed.nextStep = lines[2] || '先独立写出答案，再展开解析逐项核对。'
  }
  parsed.full ||= [parsed.core, parsed.keyStep, parsed.nextStep].filter(Boolean).join('\n')
  return parsed
}

async function solve() {
  if (question.value.trim().length < 2 || loading.value) return
  loading.value = true
  clearResult()
  const startedAt = Date.now()
  try {
    const res = await api.post('/quick-solve', {
      question: question.value.trim(), material: material.value,
      studentAnswer: studentAnswer.value, referenceAnswer: referenceAnswer.value,
      quickSolution: quickSolution.value, mode: 'overview'
    }, { timeout: 60000 })
    Object.assign(result, parseSolution(res.data.content))
    fallback.value = Boolean(res.data.fallback)
    elapsed.value = Math.max(1, Math.round((Date.now() - startedAt) / 1000))
  } catch (error) {
    errorMessage.value = error.response?.data?.detail || '暂时没有获取到解答，请检查 AI 服务后重试。'
  } finally {
    loading.value = false
  }
}

onMounted(() => window.addEventListener('open-quick-solve', onOpenEvent))
onBeforeUnmount(() => window.removeEventListener('open-quick-solve', onOpenEvent))
</script>

<style scoped>
.assistant-fab { position: fixed; right: 24px; bottom: calc(92px + env(safe-area-inset-bottom, 0px)); z-index: 20; display: flex; align-items: center; gap: 10px; min-height: 54px; padding: 9px 16px; border: 1px solid #dce6fb; border-radius: 16px; background: #f8fbff; color: #315fbf; box-shadow: 0 10px 30px rgba(40,72,130,.16); cursor: pointer; transition: transform .2s ease-out, box-shadow .2s ease-out; }
.assistant-fab:hover { transform: translateY(-2px); box-shadow: 0 14px 34px rgba(40,72,130,.22); }
.assistant-fab:focus-visible { outline: 3px solid rgba(74,125,255,.3); outline-offset: 3px; }
.assistant-fab span { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; }
.assistant-fab strong { font-size: 14px; }
.assistant-fab small { color: #657795; font-size: 11px; }
.assistant-title { display: flex; align-items: center; gap: 12px; padding-right: 28px; }
.title-icon { display: grid; place-items: center; width: 40px; height: 40px; flex-shrink: 0; border-radius: 12px; background: #eaf1ff; color: #3d6fd6; font-size: 20px; }
.assistant-title h2 { margin: 0 0 4px; color: #24344d; font-size: 20px; }
.assistant-title p { margin: 0; color: #687992; font-size: 12px; }
.ask-area > label { display: block; margin-bottom: 8px; color: #34445d; font-size: 14px; font-weight: 600; }
.ask-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 12px; }
.ask-footer > span { color: #75839a; font-size: 12px; }
.ask-footer .el-button { min-width: 136px; min-height: 40px; }
.assistant-alert { margin-top: 16px; }
.solve-result { margin-top: 20px; }
.result-meta { display: flex; justify-content: space-between; gap: 12px; margin-bottom: 10px; color: #697b94; font-size: 12px; }
.insight { padding: 14px 16px; border-radius: 12px; background: #f4f7fc; }
.insight > span { display: block; margin-bottom: 6px; color: #637590; font-size: 12px; font-weight: 600; }
.insight p, .insight strong { margin: 0; color: #293a54; font-size: 14px; line-height: 1.7; white-space: pre-wrap; }
.insight.primary { border: 1px solid #dfe8fa; background: #f0f5ff; }
.insight.primary strong { color: #2858ad; font-size: 16px; }
.insight-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-top: 10px; }
.analysis-toggle { display: flex; align-items: center; justify-content: space-between; width: 100%; min-height: 44px; margin-top: 10px; padding: 0 4px; border: 0; background: transparent; color: #3d68b3; font: inherit; font-size: 13px; cursor: pointer; }
.analysis-toggle:focus-visible { outline: 2px solid #7ea4f4; outline-offset: 2px; }
.full-analysis { padding: 15px 17px; border-radius: 10px; background: #f7f9fc; color: #3b4a61; font-size: 14px; line-height: 1.8; white-space: pre-wrap; }
.result-actions { display: flex; justify-content: flex-end; margin-top: 8px; }
.assistant-example { margin-top: 18px; padding-top: 16px; border-top: 1px solid #e8edf5; color: #718198; font-size: 12px; }
.assistant-example > div { display: flex; align-items: center; gap: 9px; margin-top: 10px; color: #42536d; }
.assistant-example b { color: #4a73bf; font-size: 11px; }
.analysis-fade-enter-active, .analysis-fade-leave-active { transition: opacity .18s ease-out, transform .18s ease-out; }
.analysis-fade-enter-from, .analysis-fade-leave-to { opacity: 0; transform: translateY(-4px); }
@media (max-width: 600px) {
  .assistant-fab { right: 12px; bottom: calc(84px + env(safe-area-inset-bottom, 0px)); min-height: 48px; padding: 8px 12px; border-radius: 14px; }
  .assistant-fab small { display: none; }
  .insight-grid { grid-template-columns: 1fr; }
  .ask-footer { align-items: stretch; flex-direction: column; }
  .ask-footer .el-button { width: 100%; min-height: 44px; }
  .assistant-example > div { align-items: flex-start; flex-wrap: wrap; }
}
@media (prefers-reduced-motion: reduce) {
  .assistant-fab, .analysis-fade-enter-active, .analysis-fade-leave-active { transition: none; }
}
:global(.quick-solve-dialog) { border-radius: 18px; }
@media (max-width: 720px) { :global(.quick-solve-dialog) { width: calc(100vw - 24px) !important; margin-top: 4vh !important; } }
</style>

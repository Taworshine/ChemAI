<template>
  <div class="practice">
    <header class="page-header practice-header">
      <div>
        <h1 class="ph-title">在线练习</h1>
        <p class="ph-desc">大题分步突破，关联空连续推理，遇到问题立即获得帮助</p>
      </div>
      <el-button class="header-assist" type="primary" plain @click="openQuickAssistant()">30 秒解题助手</el-button>
    </header>

    <nav class="mode-grid" aria-label="练习模式">
      <button v-for="mode in modes" :key="mode.id" class="mode-card" :class="[`mode-${mode.id}`, { active: activeMode === mode.id }]" :aria-pressed="activeMode === mode.id" @click="changeMode(mode.id)">
        <span class="mode-icon">{{ mode.icon }}</span>
        <span class="mode-copy"><strong>{{ mode.name }}</strong><small>{{ mode.desc }}</small></span>
        <span class="mode-tag">{{ mode.tag }}</span>
      </button>
    </nav>

    <div v-if="activeMode === 'composite'" class="mode-content">
      <CompositeQuestion @back="activeMode = 'normal'" />
    </div>
    <div v-else-if="activeMode === 'linked'" class="mode-content">
      <LinkedFillQuestion @back="activeMode = 'normal'" />
    </div>
    <div v-else-if="activeMode === 'quick'" class="mode-content">
      <QuickPractice @back="activeMode = 'normal'" />
    </div>

    <template v-else>
      <!-- 原有普通练习：从数据库抽题，提交后归档到学情报告 -->
      <div v-if="!started" class="soft-card pick">
        <div class="normal-heading">
          <div>
            <h3 class="section-title">选择学科开始普通练习</h3>
            <p class="faint">从题库随机抽题，提交后自动判分并归档到学情报告</p>
          </div>
          <span class="db-badge">原题库模式 · 练习记录入库</span>
        </div>
        <div class="subj-grid">
          <button v-for="s in subjects" :key="s.name" class="subj-card" :disabled="Boolean(loadingSubject)" @click="start(s.name)">
            <span class="subj-icon" :style="{ background: s.color }">{{ s.name.charAt(0) }}</span>
            <span>{{ loadingSubject === s.name ? '正在抽题…' : s.name }}</span>
          </button>
        </div>
      </div>

      <div v-else-if="!result" class="soft-card quiz">
        <div class="quiz-head">
          <el-button size="small" text @click="reset">← 返回选学科</el-button>
          <span class="muted">{{ currentSubject }} · 共 {{ questions.length }} 题</span>
        </div>
        <div class="q-list">
          <div v-for="(q, i) in questions" :key="q.id" class="q-item">
            <div class="q-title">
              <el-tag size="small" effect="plain" style="margin-right:8px">{{ q.difficulty }}</el-tag>
              <span>{{ i + 1 }}. {{ q.content }}</span>
            </div>
            <el-input v-model="answers[q.id]" type="textarea" :rows="2" placeholder="写下你的答案…" />
            <div class="q-assist"><el-button text type="primary" @click="openQuickAssistant(q)">卡住？30 秒获取思路</el-button></div>
          </div>
        </div>
        <div class="submit-bar">
          <el-progress :percentage="donePercent" :stroke-width="8" style="flex:1" />
          <el-button type="primary" size="large" :disabled="!allAnswered" :loading="submitting" @click="submit">提交判分</el-button>
        </div>
      </div>

      <div v-else class="soft-card result">
        <div class="score-hero">
          <div class="ring">
            <svg viewBox="0 0 120 120" width="150" height="150">
              <circle cx="60" cy="60" r="52" fill="none" stroke="#eef1f8" stroke-width="10"/>
              <circle cx="60" cy="60" r="52" fill="none" stroke="url(#g)" stroke-width="10" stroke-linecap="round" :stroke-dasharray="`${pct * 3.27} 327`" transform="rotate(-90 60 60)"/>
              <defs><linearGradient id="g"><stop offset="0%" stop-color="#6a94ff"/><stop offset="100%" stop-color="#38b8a0"/></linearGradient></defs>
            </svg>
            <div class="num">{{ result.score }}<small>/{{ result.total }}</small></div>
          </div>
          <div>
            <h3>{{ pct >= 80 ? '非常棒！' : pct >= 60 ? '不错，继续加油！' : '别灰心，再看看解析～' }}</h3>
            <p class="muted">正确率 {{ pct }}%，本次练习已记录到学情报告</p>
            <el-button type="primary" plain @click="reset">再练一次</el-button>
          </div>
        </div>
        <el-divider />
        <div v-for="d in result.details" :key="d.questionId" class="review" :class="{ wrong: !d.correct }">
          <div class="r-title">
            <el-icon v-if="d.correct" color="#38b8a0"><CircleCheckFilled /></el-icon>
            <el-icon v-else color="#f5679a"><CircleCloseFilled /></el-icon>
            <span>{{ d.content }}</span>
          </div>
          <div class="r-row"><span class="k">你的答案</span><span :class="{ bad: !d.correct }">{{ d.userAnswer || '（未作答）' }}</span></div>
          <div class="r-row" v-if="!d.correct"><span class="k">参考答案</span><span class="good">{{ d.rightAnswer || (d.answerImage ? '请查看下方图片' : '') }}</span></div>
          <el-image v-if="!d.correct && d.answerImage" class="answer-image" :src="d.answerImage" :preview-src-list="[d.answerImage]" fit="contain" preview-teleported />
          <WrongRemedyPanel v-if="!d.correct" :detail="d" :subject="currentSubject" />
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { CircleCheckFilled, CircleCloseFilled } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import api from '../../api'
import CompositeQuestion from '../../components/practice/CompositeQuestion.vue'
import LinkedFillQuestion from '../../components/practice/LinkedFillQuestion.vue'
import QuickPractice from '../../components/practice/QuickPractice.vue'
import WrongRemedyPanel from '../../components/practice/WrongRemedyPanel.vue'

const route = useRoute()
const modes = [
  { id: 'normal', name: '普通练习', desc: '原题库随机抽题', tag: '记录学情', icon: '练' },
  { id: 'composite', name: '综合大题', desc: '共题干，多小问突破', tag: '分步判分', icon: '综' },
  { id: 'linked', name: '关联填空', desc: '前后结论连续应用', tag: '逐空反馈', icon: '联' },
  { id: 'quick', name: '快速练习', desc: '一题一屏，即时帮助', tag: '快速解决', icon: '快' }
]
const requestedMode = String(route.query.mode || '')
const activeMode = ref(modes.some(m => m.id === requestedMode) ? requestedMode : 'normal')
const SUBJECT_COLORS = {
  '语文': 'linear-gradient(135deg,#c39bff,#9a6fff)', '数学': 'linear-gradient(135deg,#6a94ff,#4a7dff)',
  '英语': 'linear-gradient(135deg,#ff9fb8,#f5679a)', '物理': 'linear-gradient(135deg,#ffb27a,#ff8a3d)',
  '化学': 'linear-gradient(135deg,#6fd6c0,#38b8a0)', '生物': 'linear-gradient(135deg,#8ee08a,#4fbf6a)',
  '政治': 'linear-gradient(135deg,#ff9a9a,#e86060)', '历史': 'linear-gradient(135deg,#ffd27a,#e8a83d)',
  '地理': 'linear-gradient(135deg,#7ac8ff,#3d9de8)'
}
const subjects = Object.keys(SUBJECT_COLORS).map(name => ({ name, color: SUBJECT_COLORS[name] }))
const started = ref(false)
const loadingSubject = ref('')
const currentSubject = ref('')
const questions = ref([])
const answers = ref({})
const submitting = ref(false)
const result = ref(null)

const donePercent = computed(() => questions.value.length
  ? Math.round(Object.keys(answers.value).filter(k => answers.value[k]?.trim()).length / questions.value.length * 100) : 0)
const allAnswered = computed(() => questions.value.every(q => answers.value[q.id]?.trim()))
const pct = computed(() => result.value ? Math.round(result.value.score * 100 / result.value.total) : 0)

function openQuickAssistant(question = null) {
  window.dispatchEvent(new CustomEvent('open-quick-solve', {
    detail: question ? { question: question.content, studentAnswer: answers.value[question.id] || '' } : {}
  }))
}

function changeMode(mode) {
  if (activeMode.value === mode) return
  reset()
  activeMode.value = mode
}
async function start(subject, questionId = null) {
  loadingSubject.value = subject
  currentSubject.value = subject
  try {
    const params = { subject, count: questionId ? 1 : 5 }
    if (questionId) params.questionId = questionId
    const res = await api.get('/practice/questions', { params })
    if (!res.data.length) {
      ElMessage.info(questionId ? '这道错题已停用或不存在，请进入普通练习选择其他题目' : `${subject}题库暂时没有题目，请先通知老师录入`)
      return
    }
    questions.value = res.data
    answers.value = {}
    result.value = null
    started.value = true
  } finally {
    loadingSubject.value = ''
  }
}
async function submit() {
  submitting.value = true
  try {
    const payload = {
      subject: currentSubject.value,
      answers: Object.keys(answers.value).map(qid => ({ questionId: qid, userAnswer: answers.value[qid] }))
    }
    const res = await api.post('/practice/submit', payload)
    result.value = res.data
  } finally {
    submitting.value = false
  }
}
function reset() {
  started.value = false
  result.value = null
}

onMounted(() => {
  const subject = String(route.query.subject || '')
  if (activeMode.value === 'normal' && subjects.some(s => s.name === subject)) {
    start(subject, route.query.questionId || null)
  }
})
</script>

<style scoped>
.practice-header { margin-bottom: 18px; }
.mode-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 18px; }
.mode-card { position: relative; min-width: 0; display: grid; grid-template-columns: auto 1fr; align-items: center; gap: 12px; padding: 17px 15px; text-align: left; border: 1px solid #e5eaf3; border-radius: 14px; background: rgba(255,255,255,.86); color: var(--ink); cursor: pointer; box-shadow: var(--shadow); transition: transform .2s, border-color .2s, box-shadow .2s; }
.mode-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-hover); }
.mode-card.active { border-color: #8daeff; box-shadow: 0 0 0 2px rgba(74,125,255,.09), var(--shadow); }
.mode-icon { display: grid; place-items: center; width: 42px; height: 42px; border-radius: 12px; background: #eaf1ff; color: #4875da; font-size: 17px; font-weight: 700; }
.mode-composite .mode-icon { background: #e7f6f0; color: #27856c; }
.mode-linked .mode-icon { background: #efebff; color: #6b57aa; }
.mode-quick .mode-icon { background: #fff0e2; color: #c97636; }
.mode-copy { min-width: 0; display: flex; flex-direction: column; gap: 5px; }
.mode-copy strong { font-size: 15px; }
.mode-copy small { color: var(--ink-3); white-space: normal; line-height: 1.45; }
.mode-tag { position: absolute; top: 8px; right: 9px; color: var(--ink-3); font-size: 10px; }
.mode-content { min-height: 300px; }
.pick, .quiz, .result { width: 100%; margin: 0; }
.normal-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 20px; }
.normal-heading .section-title { margin-bottom: 6px; }
.normal-heading p { margin: 0; font-size: 13px; }
.db-badge { flex-shrink: 0; color: #4e6d9c; background: #eff5ff; border-radius: 8px; padding: 6px 10px; font-size: 12px; }
.subj-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(130px, 1fr)); gap: 14px; }
.subj-card { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 22px 10px; border: 1px solid transparent; border-radius: 14px; background: #f6f8fd; cursor: pointer; transition: all .22s; color: var(--ink); font: inherit; }
.subj-card:hover { transform: translateY(-4px); box-shadow: var(--shadow-hover); background: #fff; }
.subj-card:disabled { cursor: wait; opacity: .75; }
.subj-icon { width: 48px; height: 48px; border-radius: 14px; color: #fff; font-size: 20px; font-weight: 600; display: flex; align-items: center; justify-content: center; }
.quiz-head { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.q-list { display: flex; flex-direction: column; gap: 18px; }
.q-item { background: #f8fafd; border-radius: 12px; padding: 16px 18px; }
.q-title { margin-bottom: 10px; font-size: 14.5px; line-height: 1.7; }
.q-assist { display: flex; justify-content: flex-end; }
.q-assist .el-button { min-height: 36px; padding-right: 0; }
.submit-bar { display: flex; align-items: center; gap: 16px; margin-top: 20px; }
.score-hero { display: flex; align-items: center; gap: 30px; }
.ring { position: relative; flex-shrink: 0; }
.ring .num { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; font-size: 30px; font-weight: 700; color: var(--ink); }
.ring .num small { font-size: 15px; color: var(--ink-3); }
.score-hero h3 { margin: 0 0 6px; }
.review { background: #f6fbf8; border-radius: 10px; padding: 12px 16px; margin-bottom: 10px; }
.review.wrong { background: #fdf3f5; }
.r-title { display: flex; align-items: center; gap: 8px; font-weight: 600; margin-bottom: 6px; }
.r-row { display: flex; gap: 12px; font-size: 13px; margin: 3px 0; }
.r-row .k { width: 64px; color: var(--ink-3); flex-shrink: 0; }
.r-row .good { color: #38b8a0; }
.r-row .bad { color: #f5679a; }
@media (max-width: 900px) { .mode-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 600px) {
  .mode-grid { gap: 9px; }
  .mode-card { grid-template-columns: auto 1fr; gap: 9px; padding: 16px 10px 13px; }
  .mode-icon { width: 36px; height: 36px; }
  .mode-copy strong { font-size: 14px; }
  .mode-copy small { font-size: 11px; }
  .mode-tag { display: none; }
  .normal-heading { flex-direction: column; }
  .score-hero { align-items: flex-start; flex-direction: column; }
  .submit-bar { align-items: stretch; flex-direction: column; }
}
</style>

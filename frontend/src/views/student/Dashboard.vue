<template>
  <!-- 个人面板：独立的 Bento 风格，与工作台/报告等标准页明显区分 -->
  <div class="me">
    <!-- 顶部欢迎横幅 -->
    <section class="me-hero">
      <div class="hero-glow g1"></div>
      <div class="hero-glow g2"></div>
      <div class="hero-main">
        <div class="hero-avatar">{{ (realName || '同').charAt(0) }}</div>
        <div class="hero-text">
          <h2>{{ greeting }}，{{ realName }}</h2>
          <p>{{ today }} · {{ motto }}</p>
        </div>
      </div>
      <div class="hero-actions">
        <button class="h-btn primary" @click="$router.push('/student/practice')">开始今日练习</button>
        <button class="h-btn ghost" @click="openQuickAssistant">30 秒解题</button>
      </div>
      <!-- 横幅内嵌数据带 -->
      <div class="hero-band">
        <div class="hb-item"><strong>{{ stats.practices }}</strong><span>练习次数</span></div>
        <i class="hb-sep"></i>
        <div class="hb-item"><strong>{{ stats.avg }}%</strong><span>平均正确率</span></div>
        <i class="hb-sep"></i>
        <div class="hb-item"><strong>{{ stats.sessions }}</strong><span>AI 追问会话</span></div>
        <i class="hb-sep"></i>
        <div class="hb-item"><strong>{{ weakConcepts.length }}</strong><span>待巩固概念</span></div>
      </div>
    </section>

    <!-- 今日快速任务：从真实练习记录和已发布题库生成，一键直达对应内容 -->
    <section class="today-tasks" aria-labelledby="today-task-title">
      <header class="task-header">
        <div>
          <h3 id="today-task-title">今日快速任务</h3>
          <p>从最短任务开始，约 10 分钟完成一轮巩固</p>
        </div>
        <span class="task-summary">4 项小任务 · 即点即练</span>
      </header>
      <div v-if="tasksLoading" class="task-grid" aria-label="正在生成今日任务">
        <el-skeleton v-for="i in 4" :key="i" animated class="task-skeleton">
          <template #template><el-skeleton-item variant="rect" style="height:168px;border-radius:16px" /></template>
        </el-skeleton>
      </div>
      <template v-else>
        <div v-if="tasksError" class="task-error">
          <span>{{ tasksError }}</span><el-button size="small" text type="primary" @click="loadTodayTasks">重新加载</el-button>
        </div>
        <div class="task-grid">
          <button v-for="task in todayTasks" :key="task.id" type="button" class="task-card" :class="`task-${task.id}`" @click="openTask(task)">
            <span class="task-top">
              <span class="task-icon"><el-icon :size="20"><component :is="task.icon" /></el-icon></span>
              <span class="task-time">{{ task.time }}</span>
            </span>
            <span class="task-label">{{ task.label }}</span>
            <strong class="task-title">{{ task.title }}</strong>
            <span class="task-desc">{{ task.desc }}</span>
            <span class="task-action">{{ task.action }}<el-icon><ArrowRight /></el-icon></span>
          </button>
        </div>
      </template>
    </section>

    <!-- Bento 网格 -->
    <div class="bento">
      <!-- 待巩固概念 -->
      <section class="tile weak span7">
        <header class="t-head">
          <h3>待巩固概念</h3>
          <span class="t-tag warn" v-if="weakConcepts.length">TOP {{ weakConcepts.length }}</span>
          <span class="t-tag" v-else>状态良好</span>
        </header>
        <div v-if="weakConcepts.length" class="weak-list">
          <div v-for="w in weakConcepts" :key="w.name" class="weak-item" @click="$router.push({ path: '/student/graph', query: { concept: w.name } })">
            <span class="w-rank">{{ weakConcepts.indexOf(w) + 1 }}</span>
            <span class="w-name">{{ w.name }}</span>
            <div class="w-bar"><i :style="{ width: Math.round(w.value * 100) + '%', background: barColor(w.value) }"></i></div>
            <span class="w-val" :style="{ color: barColor(w.value) }">{{ Math.round(w.value * 100) }}%</span>
          </div>
        </div>
        <div v-else class="tile-empty">太棒了，暂时没有明显薄弱概念 🎉</div>
        <p class="t-foot">点击概念可跳转到知识图谱查看它的上下游关系</p>
      </section>

      <!-- 学科平均分 -->
      <section class="tile chart span5">
        <header class="t-head"><h3>各学科平均分</h3><span class="t-tag">练习数据</span></header>
        <div ref="barRef" class="bar"></div>
        <div v-if="!bySubject.length" class="tile-empty">还没有练习记录，先来一场练习吧</div>
      </section>

      <!-- 快捷入口 -->
      <section class="tile span5">
        <header class="t-head"><h3>快捷入口</h3></header>
        <div class="apps">
          <div v-for="a in apps" :key="a.to" class="app" :style="{ '--c': a.c }" @click="$router.push(a.to)">
            <span class="app-icon"><el-icon :size="20"><component :is="a.icon" /></el-icon></span>
            <span class="app-name">{{ a.name }}</span>
            <span class="app-desc">{{ a.desc }}</span>
          </div>
        </div>
      </section>

      <!-- 最近动态 -->
      <section class="tile span7">
        <header class="t-head"><h3>最近练习动态</h3></header>
        <div v-if="recent.length" class="feed">
          <div v-for="r in recent" :key="r.id" class="feed-item">
            <span class="f-dot" :style="{ background: r.score * 100 / r.total >= 80 ? '#4a7dff' : '#ff9a4d' }"></span>
            <span class="f-text">完成 <b>{{ r.subject }}</b> 练习，得分 {{ r.score }}/{{ r.total }}</span>
            <span class="f-time">{{ fmtTime(r.createTime) }}</span>
          </div>
        </div>
        <div v-else class="tile-empty">暂无动态，去练习或提问都会产生记录</div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ChatDotRound, Share, EditPen, User, Timer, RefreshLeft, Aim, Reading, ArrowRight } from '@element-plus/icons-vue'
import api from '../../api'

const router = useRouter()
const realName = ref(localStorage.getItem('realName') || '')
const barRef = ref(null)
const records = ref([])
const bySubject = ref([])
const recent = ref([])
const sessionCount = ref(0)
const mastery = ref({})
const quickQuestions = ref([])
const compositeQuestions = ref([])
const tasksLoading = ref(true)
const tasksError = ref('')
let bar = null

const hour = new Date().getHours()
const greeting = hour < 6 ? '夜深了' : hour < 12 ? '早上好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'
const today = new Date().toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' })
const motto = '启发思考，而非给出答案'

const apps = [
  { to: '/student/chat', name: '智能追问', desc: 'AI 循循善诱', icon: ChatDotRound, c: '#4a7dff' },
  { to: '/student/graph', name: '知识图谱', desc: '探索全学科', icon: Share, c: '#38b8a0' },
  { to: '/student/practice', name: '在线练习', desc: '刷题巩固', icon: EditPen, c: '#ff9a4d' },
  { to: '/student/profile', name: '学情报告', desc: '学情足迹', icon: User, c: '#8b5cf6' }
]

const stats = computed(() => {
  const total = records.value.reduce((s, r) => s + Number(r.total || 0), 0)
  const score = records.value.reduce((s, r) => s + Number(r.score || 0), 0)
  return {
    practices: records.value.length,
    avg: total ? Math.round(score * 100 / total) : 0,
    sessions: sessionCount.value
  }
})

const weakConcepts = computed(() => Object.entries(mastery.value)
  .map(([name, value]) => ({ name, value: Number(value) }))
  .filter(c => c.value < 0.6)
  .sort((a, b) => a.value - b.value)
  .slice(0, 5))

function isYesterday(value) {
  const date = new Date(String(value || '').replace(' ', 'T'))
  if (isNaN(date)) return false
  const yesterday = new Date()
  yesterday.setDate(yesterday.getDate() - 1)
  const key = d => `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`
  return key(date) === key(yesterday)
}

const wrongEntries = computed(() => records.value.flatMap(record => {
  try {
    const details = typeof record.detail === 'string' ? JSON.parse(record.detail || '[]') : record.detail
    if (!Array.isArray(details)) return []
    return details.filter(item => !item.correct && item.questionId).map(item => ({
      ...item,
      subject: record.subject,
      createTime: record.createTime,
      yesterday: isYesterday(record.createTime)
    }))
  } catch { return [] }
}))
const wrongTask = computed(() => wrongEntries.value.find(item => item.yesterday) || wrongEntries.value[0] || null)
const preferredSubject = computed(() => wrongTask.value?.subject || recent.value[0]?.subject || '化学')

const todayTasks = computed(() => {
  const quick = quickQuestions.value[0]
  const composite = compositeQuestions.value[0]
  const subQuestion = composite?.questions?.[0]
  const wrong = wrongTask.value
  const weak = weakConcepts.value[0]
  return [
    {
      id: 'quick', icon: Timer, label: '3 分钟快速练习', time: '约 3 分钟',
      title: quick?.title || '快速练习待发布',
      desc: quick ? `${quick.subject} · ${quick.concept}` : '进入后可切换学科查看已发布题目',
      action: quick ? '立即开始' : '查看练习',
      to: { path: '/student/practice', query: { mode: 'quick', subject: quick?.subject || preferredSubject.value, ...(quick ? { questionId: quick.id } : {}) } }
    },
    {
      id: 'wrong', icon: RefreshLeft, label: wrong?.yesterday ? '昨日错题' : '最近错题', time: '约 2 分钟',
      title: wrong?.content || '当前没有待重练错题',
      desc: wrong ? `${wrong.subject} · ${wrong.conceptName || '知识点待巩固'} · 上次答案：${wrong.userAnswer || '未作答'}` : '完成任意练习后，系统会自动归集错题',
      action: wrong ? '重练这一题' : '去完成练习',
      to: { path: '/student/practice', query: { mode: String(wrong?.mode || 'NORMAL').toLowerCase(), subject: wrong?.subject || preferredSubject.value, ...(wrong ? { questionId: wrong.questionId, ...(wrong.itemId ? { itemId: wrong.itemId } : {}) } : {}) } }
    },
    {
      id: 'weak', icon: Aim, label: '待巩固知识点', time: '约 2 分钟',
      title: weak?.name || '暂未发现明显薄弱点',
      desc: weak ? `当前掌握度 ${Math.round(weak.value * 100)}% · 查看上下游关联` : '保持良好状态，可以继续探索知识图谱',
      action: '查看知识图谱',
      to: { path: '/student/graph', query: weak ? { concept: weak.name } : {} }
    },
    {
      id: 'composite', icon: Reading, label: '综合大题小问', time: '约 3 分钟',
      title: subQuestion?.title || '综合大题待发布',
      desc: composite ? `${composite.title} · 第 1 问` : '进入后可切换学科查看已发布题组',
      action: subQuestion ? '开始这一问' : '查看题组',
      to: { path: '/student/practice', query: { mode: 'composite', subject: composite?.subject || preferredSubject.value, ...(composite ? { questionId: composite.id } : {}) } }
    }
  ]
})

function openTask(task) { router.push(task.to) }
function openQuickAssistant() { window.dispatchEvent(new CustomEvent('open-quick-solve')) }

async function loadTodayTasks() {
  tasksLoading.value = true
  tasksError.value = ''
  const candidates = [...new Set([
    preferredSubject.value,
    '化学',
    ...recent.value.map(item => item.subject),
    ...['语文', '数学', '英语', '物理', '生物', '政治', '历史', '地理']
  ].filter(Boolean))]

  async function firstAvailable(kind) {
    let failed = false
    for (const subject of candidates) {
      try {
        const res = kind === 'quick'
          ? await api.get('/unified-question/published', { params: { mode: 'QUICK', subject } })
          : await api.get('/composite/published', { params: { subject } })
        if (res.data?.length) return { rows: res.data, failed }
      } catch { failed = true }
    }
    return { rows: [], failed }
  }

  const [quick, composite] = await Promise.all([firstAvailable('quick'), firstAvailable('composite')])
  quickQuestions.value = quick.rows
  compositeQuestions.value = composite.rows
  if (quick.failed || composite.failed) {
    tasksError.value = '部分题库任务暂时未加载，可重新加载或直接进入练习。'
  }
  tasksLoading.value = false
}

const barColor = v => v >= 0.5 ? '#ff9a4d' : '#f5679a'

function fmtTime(t) {
  if (!t) return ''
  const d = new Date(String(t).replace(' ', 'T'))
  return isNaN(d) ? String(t).slice(5, 16) : `${d.getMonth() + 1}月${d.getDate()}日`
}

function renderBar() {
  if (!bySubject.value.length || !barRef.value) return
  bar = echarts.init(barRef.value)
  bar.setOption({
    grid: { left: 34, right: 10, top: 20, bottom: 26 },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: bySubject.value.map(s => s.subject),
             axisLine: { lineStyle: { color: '#d8dfee' } }, axisLabel: { color: '#6b7386', fontSize: 11 } },
    yAxis: { type: 'value', max: 100, splitLine: { lineStyle: { color: '#eef1f8' } }, axisLabel: { color: '#9aa1b5' } },
    series: [{
      type: 'bar', data: bySubject.value.map(s => s.avg), barWidth: 22,
      itemStyle: { borderRadius: [6, 6, 0, 0], color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
        { offset: 0, color: '#6a94ff' }, { offset: 1, color: '#c9d8ff' }]) },
      label: { show: true, position: 'top', color: '#6b7386', fontSize: 11 }
    }]
  })
}

onMounted(async () => {
  const userId = localStorage.getItem('userId')
  const [prac, sess, profile] = await Promise.all([
    api.get('/practice/records'),
    api.get('/agent/sessions'),
    api.get(`/analysis/student/${userId}/profile`)
  ])
  records.value = prac.data
  bySubject.value = Object.entries(
    prac.data.reduce((acc, r) => {
      (acc[r.subject] = acc[r.subject] || { s: 0, t: 0 })
      acc[r.subject].s += Number(r.score); acc[r.subject].t += Number(r.total)
      return acc
    }, {})
  ).map(([subject, v]) => ({ subject, avg: v.t ? Math.round(v.s * 100 / v.t) : 0 }))
  recent.value = prac.data.slice(0, 6)
  sessionCount.value = sess.data.length
  try { mastery.value = JSON.parse(profile.data.conceptMastery || '{}') } catch { mastery.value = {} }
  renderBar()
  await loadTodayTasks()
  window.addEventListener('resize', () => bar && bar.resize())
})

onBeforeUnmount(() => bar && bar.dispose())
</script>

<style scoped>
/* ============ 个人面板：独立 Bento 风格 ============ */
.me { display: flex; flex-direction: column; gap: 18px; }

/* 欢迎横幅：深色渐变 + 漂浮光斑，与其他页面的白底卡片完全不同 */
.me-hero {
  position: relative; overflow: hidden; border-radius: 22px;
  background: linear-gradient(120deg, #2b3a8f 0%, #3f5bd0 55%, #5a7bf5 100%);
  color: #fff; padding: 30px 34px 0;
  box-shadow: 0 18px 44px rgba(59, 82, 200, .32);
}
.hero-glow { position: absolute; border-radius: 50%; filter: blur(70px); opacity: .5; pointer-events: none; }
.hero-glow.g1 { width: 300px; height: 300px; background: #8fb0ff; top: -140px; right: 8%; }
.hero-glow.g2 { width: 220px; height: 220px; background: #ff9a4d; bottom: -130px; left: 26%; opacity: .3; }

.hero-main { display: flex; align-items: center; gap: 18px; position: relative; }
.hero-avatar {
  width: 62px; height: 62px; border-radius: 20px; font-size: 26px; font-weight: 700;
  background: rgba(255,255,255,.18); border: 1px solid rgba(255,255,255,.35);
  backdrop-filter: blur(6px);
  display: flex; align-items: center; justify-content: center;
}
.hero-text h2 { margin: 0; font-size: 23px; letter-spacing: .5px; }
.hero-text p { margin: 5px 0 0; font-size: 13px; opacity: .78; }

.hero-actions { position: absolute; right: 34px; top: 38px; display: flex; gap: 10px; }
.h-btn {
  border: none; cursor: pointer; font-size: 13.5px; padding: 10px 20px; border-radius: 999px;
  transition: all .2s; font-family: inherit;
}
.h-btn.primary { background: #fff; color: #3f5bd0; font-weight: 600; box-shadow: 0 6px 16px rgba(0,0,0,.18); }
.h-btn.primary:hover { transform: translateY(-2px); }
.h-btn.ghost { background: rgba(255,255,255,.14); color: #fff; border: 1px solid rgba(255,255,255,.35); }
.h-btn.ghost:hover { background: rgba(255,255,255,.24); }

.hero-band {
  position: relative; display: flex; align-items: center; gap: 26px;
  margin: 26px -34px 0; padding: 16px 34px;
  background: rgba(10, 18, 60, .28); backdrop-filter: blur(6px);
  border-top: 1px solid rgba(255,255,255,.14);
}
.hb-item { display: flex; flex-direction: column; }
.hb-item strong { font-size: 21px; }
.hb-item span { font-size: 11.5px; opacity: .72; margin-top: 2px; }
.hb-sep { width: 1px; height: 26px; background: rgba(255,255,255,.18); }

/* 今日快速任务 */
.today-tasks { padding: 4px 0; }
.task-header { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 14px; }
.task-header h3 { margin: 0; color: var(--ink); font-size: 19px; letter-spacing: .3px; }
.task-header p { margin: 5px 0 0; color: var(--ink-3); font-size: 13px; }
.task-summary { flex-shrink: 0; padding: 6px 12px; border-radius: 999px; background: #eaf1ff; color: #416dcc; font-size: 12px; font-weight: 600; }
.task-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.task-skeleton { min-width: 0; }
.task-card {
  min-width: 0; min-height: 184px; display: flex; flex-direction: column; align-items: stretch;
  padding: 17px 18px 15px; border: 1px solid #e3e9f3; border-radius: 16px;
  background: #fff; color: var(--ink); font: inherit; text-align: left; cursor: pointer;
  box-shadow: 0 3px 14px rgba(65,85,140,.06); transition: transform .2s, box-shadow .2s, border-color .2s;
}
.task-card:hover { transform: translateY(-3px); border-color: #a9bdf0; box-shadow: 0 10px 26px rgba(65,85,140,.12); }
.task-card:focus-visible { outline: 3px solid rgba(74,125,255,.3); outline-offset: 3px; }
.task-card:active { transform: translateY(-1px); }
.task-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 12px; }
.task-icon { width: 36px; height: 36px; display: grid; place-items: center; border-radius: 11px; background: #edf3ff; color: #4a73cf; }
.task-wrong .task-icon { background: #fff1f1; color: #c76670; }
.task-weak .task-icon { background: #fff5e9; color: #bd773d; }
.task-composite .task-icon { background: #eaf7f2; color: #34836c; }
.task-time { color: var(--ink-3); font-size: 11px; }
.task-label { margin-bottom: 5px; color: var(--ink-3); font-size: 11.5px; }
.task-title { display: -webkit-box; overflow: hidden; -webkit-box-orient: vertical; -webkit-line-clamp: 2; color: var(--ink); font-size: 14.5px; line-height: 1.6; }
.task-desc { overflow: hidden; margin-top: 5px; color: var(--ink-3); font-size: 11.5px; line-height: 1.55; text-overflow: ellipsis; white-space: nowrap; }
.task-action { display: flex; align-items: center; justify-content: space-between; gap: 6px; margin-top: auto; padding-top: 12px; color: #416dcc; font-size: 12.5px; font-weight: 600; }
.task-error { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 10px; color: #a56837; font-size: 12px; }

/* Bento 网格 */
.bento { display: grid; grid-template-columns: repeat(12, 1fr); gap: 16px; }
.tile {
  background: #fff; border-radius: 20px; padding: 20px 22px;
  border: 1px solid var(--line);
  box-shadow: 0 2px 12px rgba(76, 96, 160, 0.06);
  transition: box-shadow .25s, transform .25s;
}
.tile:hover { box-shadow: 0 10px 30px rgba(76, 96, 160, .12); transform: translateY(-2px); }
.span7 { grid-column: span 7; }
.span5 { grid-column: span 5; }

.t-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.t-head h3 { margin: 0; font-size: 15.5px; color: var(--ink); letter-spacing: .5px; }
.t-tag {
  font-size: 11px; color: var(--ink-3); background: #f2f5fc; padding: 3px 10px; border-radius: 999px;
}
.t-tag.warn { color: #e8843d; background: rgba(255,154,77,.12); }
.t-foot { font-size: 11.5px; color: var(--ink-3); margin: 12px 0 0; }
.tile-empty { color: var(--ink-3); font-size: 13px; padding: 18px 0; text-align: center; }

/* 待巩固概念排行 */
.weak-list { display: flex; flex-direction: column; gap: 12px; }
.weak-item { display: flex; align-items: center; gap: 12px; cursor: pointer; padding: 4px 2px; border-radius: 8px; }
.weak-item:hover { background: #f8fafe; }
.w-rank {
  width: 22px; height: 22px; border-radius: 7px; font-size: 12px; font-weight: 700; color: #fff;
  background: linear-gradient(135deg, #ffb27a, #ff8a3d);
  display: flex; align-items: center; justify-content: center; flex-shrink: 0;
}
.w-name { width: 92px; font-size: 13.5px; color: var(--ink); flex-shrink: 0;
          overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.w-bar { flex: 1; height: 8px; border-radius: 4px; background: #eef1f8; overflow: hidden; }
.w-bar i { display: block; height: 100%; border-radius: 4px; transition: width .6s ease; }
.w-val { width: 42px; text-align: right; font-size: 12.5px; font-weight: 700; }

.bar { height: 240px; }

/* 快捷入口 */
.apps { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.app {
  --c: #4a7dff;
  display: flex; flex-direction: column; align-items: flex-start; gap: 4px;
  padding: 14px; border-radius: 14px; cursor: pointer;
  background: #f8fafe; transition: all .2s; border: 1px solid transparent;
}
.app:hover { transform: translateY(-3px); box-shadow: 0 8px 20px rgba(76,96,160,.14); border-color: var(--c); }
.app-icon {
  width: 38px; height: 38px; border-radius: 12px; color: #fff;
  background: var(--c); display: flex; align-items: center; justify-content: center;
  box-shadow: 0 4px 10px color-mix(in srgb, var(--c) 40%, transparent);
  margin-bottom: 4px;
}
.app-name { font-size: 13.5px; font-weight: 600; color: var(--ink); }
.app-desc { font-size: 11.5px; color: var(--ink-3); }

/* 动态 Feed */
.feed { display: flex; flex-direction: column; }
.feed-item { display: flex; align-items: center; gap: 10px; padding: 10px 2px; border-bottom: 1px dashed var(--line); }
.feed-item:last-child { border-bottom: none; }
.f-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.f-text { flex: 1; font-size: 13px; color: var(--ink-2); }
.f-text b { color: var(--ink); }
.f-time { font-size: 12px; color: var(--ink-3); }

@media (max-width: 1200px) {
  .task-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 1100px) {
  .span7, .span5 { grid-column: span 12; }
  .hero-actions { position: static; margin-top: 16px; }
  .me-hero { padding-bottom: 20px; }
  .hero-band { margin: 22px -34px -20px; }
}
@media (max-width: 600px) {
  .task-header { align-items: flex-start; flex-direction: column; gap: 10px; }
  .task-grid { grid-template-columns: 1fr; }
  .task-card { min-height: 176px; }
  .hero-band { gap: 14px; flex-wrap: wrap; }
}
</style>

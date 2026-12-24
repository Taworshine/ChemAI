<template>
  <div class="soft-card question-bank-page">
    <div class="page-header" style="margin-bottom:18px">
      <div>
        <h2 class="ph-title">统一题库管理</h2>
        <p class="ph-desc">四种练习支持手动录入、文件提取和 AI 生成；所有新题先存草稿，审核后再发布</p>
      </div>
      <div class="ph-extra header-actions">
        <el-button :loading="importing" @click="importDemos">导入内置演示题</el-button>
        <el-button type="primary" plain @click="importVisible = true">上传文件提取题目</el-button>
        <el-button type="success" plain @click="aiVisible = true">AI 批量生成草稿</el-button>
        <el-button type="primary" @click="openCreate">+ 录入题目</el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-select v-model="filters.mode" clearable placeholder="全部练习模式" style="width:150px" @change="load">
        <el-option v-for="(label, key) in MODE_LABELS" :key="key" :label="label" :value="key" />
      </el-select>
      <el-select v-model="filters.status" clearable placeholder="全部状态" style="width:130px" @change="load">
        <el-option label="草稿" value="DRAFT" /><el-option label="已发布" value="PUBLISHED" /><el-option label="已停用" value="DISABLED" />
      </el-select>
      <el-input v-model="filters.keyword" placeholder="搜索题干或知识点" clearable :prefix-icon="Search" style="width:230px" @input="onKeyword" @clear="load" />
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column label="练习模式" width="110"><template #default="{ row }"><el-tag size="small" effect="plain">{{ MODE_LABELS[row.mode] }}</el-tag></template></el-table-column>
      <el-table-column prop="title" label="题目 / 题组" min-width="260" show-overflow-tooltip />
      <el-table-column prop="conceptName" label="知识点" min-width="140" show-overflow-tooltip />
      <el-table-column prop="difficulty" label="难度" width="70" />
      <el-table-column label="内容" width="90"><template #default="{ row }">{{ row.questionCount || 1 }}{{ row.mode === 'NORMAL' || row.mode === 'QUICK' ? ' 题' : ' 项' }}</template></el-table-column>
      <el-table-column label="状态" width="90"><template #default="{ row }"><el-tag size="small" :type="STATUS_TYPES[row.status]">{{ STATUS_LABELS[row.status] }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="245" fixed="right">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="openEdit(row)">审核/编辑</el-button>
          <el-button v-if="row.status !== 'PUBLISHED'" size="small" link type="success" @click="changeStatus(row, 'PUBLISHED')">发布</el-button>
          <el-button v-else size="small" link type="warning" @click="changeStatus(row, 'DISABLED')">停用</el-button>
          <el-popconfirm v-if="row.status === 'DRAFT'" title="确定删除这份草稿？" @confirm="remove(row)"><template #reference><el-button size="small" link type="danger">删除</el-button></template></el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dlgVisible" :title="editing ? '审核 / 编辑题目' : '录入题目（保存为草稿）'" width="920px" top="4vh" destroy-on-close>
      <el-form label-width="105px" class="editor-form">
        <div class="form-grid">
          <el-form-item label="练习模式" required><el-select v-model="form.mode" :disabled="Boolean(editing)" style="width:100%"><el-option v-for="(label, key) in MODE_LABELS" :key="key" :label="label" :value="key" /></el-select></el-form-item>
          <el-form-item label="知识点" required><el-input v-model="form.conceptName" maxlength="200" /></el-form-item>
          <el-form-item label="难度"><el-radio-group v-model="form.difficulty"><el-radio-button value="易">易</el-radio-button><el-radio-button value="中">中</el-radio-button><el-radio-button value="难">难</el-radio-button></el-radio-group></el-form-item>
          <el-form-item v-if="form.mode === 'COMPOSITE' || form.mode === 'LINKED'" label="预计用时"><el-input-number v-model="form.estimatedMinutes" :min="1" :max="180" /> 分钟</el-form-item>
        </div>
        <template v-if="form.mode === 'NORMAL'">
          <el-form-item label="题目" required><el-input v-model="form.content" type="textarea" :rows="4" maxlength="12000" /></el-form-item>
          <QuestionAnswerFields :answer="form" />
        </template>
        <template v-else>
          <el-form-item :label="form.mode === 'QUICK' ? '问题' : '题组标题'" required><el-input v-model="form.title" maxlength="200" /></el-form-item>
          <el-form-item :label="form.mode === 'QUICK' ? '已知条件' : '共用题干'" :required="form.mode !== 'QUICK'"><el-input v-model="form.material" type="textarea" :rows="4" maxlength="12000" /></el-form-item>
        </template>
        <template v-if="form.mode === 'COMPOSITE' || form.mode === 'LINKED'">
          <div class="items-heading"><strong>{{ form.mode === 'LINKED' ? '关联空' : '小问' }}设置</strong><el-button size="small" @click="addItem">+ 添加一项</el-button></div>
          <el-card v-for="(item, index) in form.items" :key="item.key" class="item-card" shadow="never">
            <div class="item-title"><strong>第 {{ index + 1 }} 项</strong><el-button v-if="form.items.length > 1" size="small" link type="danger" @click="form.items.splice(index, 1)">移除</el-button></div>
            <el-form-item :label="form.mode === 'LINKED' ? '填空内容' : '小问内容'" required><el-input v-model="item.title" type="textarea" :rows="2" maxlength="4000" /></el-form-item>
            <el-form-item label="前后联系"><el-input v-model="item.relation" maxlength="1000" placeholder="说明本项与前后项的推理关系" /></el-form-item>
            <QuestionAnswerFields :answer="item" />
          </el-card>
        </template>
        <QuestionAnswerFields v-if="form.mode === 'QUICK'" :answer="form" />
      </el-form>
      <template #footer><el-button @click="dlgVisible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存并保留当前状态</el-button></template>
    </el-dialog>

    <el-dialog v-model="aiVisible" title="AI 批量生成草稿" width="540px">
      <el-alert type="info" :closable="false" show-icon title="生成后仅保存为草稿，不会直接出现在学生端；请逐题审核答案与解析。" />
      <el-form label-width="90px" style="margin-top:18px">
        <el-form-item label="练习模式"><el-select v-model="aiForm.mode" style="width:100%"><el-option v-for="(label, key) in MODE_LABELS" :key="key" :label="label" :value="key" /></el-select></el-form-item>
        <el-form-item label="知识点" required><el-input v-model="aiForm.conceptName" placeholder="例如：铁及其化合物" /></el-form-item>
        <el-form-item label="难度"><el-radio-group v-model="aiForm.difficulty"><el-radio-button value="易">易</el-radio-button><el-radio-button value="中">中</el-radio-button><el-radio-button value="难">难</el-radio-button></el-radio-group></el-form-item>
        <el-form-item label="生成数量"><el-input-number v-model="aiForm.count" :min="1" :max="['COMPOSITE','LINKED'].includes(aiForm.mode) ? 2 : 5" /> 道/套</el-form-item>
        <el-form-item label="补充要求"><el-input v-model="aiForm.requirement" type="textarea" :rows="3" maxlength="1000" placeholder="可选，例如：结合实验情境，避免复杂计算" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="aiVisible = false">取消</el-button><el-button type="success" :loading="aiLoading" @click="generate">生成并保存草稿</el-button></template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="从文件提取题目" width="580px" @closed="clearImportFile">
      <el-alert type="info" :closable="false" show-icon title="AI 提取题干、答案、解析和知识点，结果只保存为草稿；扫描件和图片型 PDF 暂不支持 OCR。" />
      <el-form label-width="95px" style="margin-top:18px">
        <el-form-item label="题目文件" required>
          <input ref="importInput" type="file" accept=".docx,.pdf,.txt" class="import-file" @change="onImportFile" />
          <p class="file-name">{{ importFile ? `${importFile.name}（${formatSize(importFile.size)}）` : '支持 Word DOCX、PDF、TXT，最大 20 MB' }}</p>
        </el-form-item>
        <el-form-item label="练习模式"><el-select v-model="importForm.mode" style="width:100%" @change="importForm.count = 1"><el-option v-for="(label, key) in MODE_LABELS" :key="key" :label="label" :value="key" /></el-select></el-form-item>
        <el-form-item label="知识点" required><el-input v-model="importForm.conceptName" maxlength="200" placeholder="文件涉及的主要知识点" /></el-form-item>
        <el-form-item label="难度"><el-radio-group v-model="importForm.difficulty"><el-radio-button value="易">易</el-radio-button><el-radio-button value="中">中</el-radio-button><el-radio-button value="难">难</el-radio-button></el-radio-group></el-form-item>
        <el-form-item label="提取数量"><el-input-number v-model="importForm.count" :min="1" :max="['COMPOSITE','LINKED'].includes(importForm.mode) ? 2 : 5" /> 道/套</el-form-item>
        <el-form-item label="补充要求"><el-input v-model="importForm.requirement" type="textarea" :rows="3" maxlength="1000" placeholder="可选，例如：只提取选择题后的计算题" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="importVisible = false">取消</el-button><el-button type="primary" :loading="importLoading" :disabled="!importFile" @click="extractFile">提取并保存草稿</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../../api'
import QuestionAnswerFields from '../../components/teacher/QuestionAnswerFields.vue'
import { compositeDemos, linkedFillDemo, quickQuestions } from '../../data/quickPracticeDemo'

const route = useRoute()
const MODE_LABELS = { NORMAL: '普通练习', COMPOSITE: '综合大题', LINKED: '关联填空', QUICK: '快速练习' }
const STATUS_LABELS = { DRAFT: '草稿', PUBLISHED: '已发布', DISABLED: '已停用' }
const STATUS_TYPES = { DRAFT: 'info', PUBLISHED: 'success', DISABLED: 'warning' }
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const importing = ref(false)
const aiLoading = ref(false)
const importLoading = ref(false)
const dlgVisible = ref(false)
const aiVisible = ref(false)
const importVisible = ref(false)
const importInput = ref(null)
const importFile = ref(null)
const editing = ref(null)
const requestedMode = String(route.query.mode || '')
const filters = reactive({ mode: MODE_LABELS[requestedMode] ? requestedMode : '', status: '', keyword: '' })
const form = ref({})
const aiForm = reactive({ mode: 'NORMAL', conceptName: '', difficulty: '中', count: 3, requirement: '' })
const importForm = reactive({ mode: 'NORMAL', conceptName: '', difficulty: '中', count: 3, requirement: '' })
let itemKey = 0
let kwTimer = null

async function load() {
  loading.value = true
  try {
    const res = await api.get('/unified-question/manage', { params: { mode: filters.mode || undefined, status: filters.status || undefined, keyword: filters.keyword || undefined } })
    rows.value = res.data || []
  } finally { loading.value = false }
}
function onKeyword() { clearTimeout(kwTimer); kwTimer = setTimeout(load, 350) }
function blankAnswer() { return { referenceAnswer: '', answerImage: '', acceptedText: '', requiredText: '', hintsText: '', quickSolution: '' } }
function blankItem() { return { key: ++itemKey, id: '', title: '', relation: '', ...blankAnswer() } }
function baseForm(mode = 'NORMAL') { return { mode, conceptName: '', difficulty: '中', content: '', answer: '', title: '', material: '', estimatedMinutes: 10, items: [blankItem()], ...blankAnswer() } }
function openCreate() { editing.value = null; form.value = baseForm(filters.mode || 'NORMAL'); dlgVisible.value = true }
function addItem() { form.value.items.push(blankItem()) }
function lines(value) { return String(value || '').split('\n').map(x => x.trim()).filter(Boolean) }
function hasAnswer(value) { return Boolean(value.referenceAnswer?.trim() || value.answerImage) }
function answerPayload(value) {
  return { referenceAnswer: value.referenceAnswer || '', answerImage: value.answerImage || '', accepted: lines(value.acceptedText), required: lines(value.requiredText).map(x => x.split('|').map(y => y.trim()).filter(Boolean)), hints: lines(value.hintsText), quickSolution: value.quickSolution || '' }
}
function answerForm(value = {}) {
  return { referenceAnswer: value.referenceAnswer || '', answerImage: value.answerImage || '', acceptedText: (value.accepted || []).join('\n'), requiredText: (value.required || []).map(x => Array.isArray(x) ? x.join(' | ') : x).join('\n'), hintsText: (value.hints || []).join('\n'), quickSolution: value.quickSolution || '' }
}
function toForm(data) {
  const result = { ...baseForm(data.mode), conceptName: data.conceptName, difficulty: data.difficulty }
  if (data.mode === 'NORMAL') {
    const answer = typeof data.answer === 'string' ? { referenceAnswer: data.answer } : (data.answer || {})
    return { ...result, content: data.content, ...answerForm(answer) }
  }
  result.title = data.content.title || ''
  result.material = data.content.material || ''
  result.estimatedMinutes = data.content.estimatedMinutes || 10
  if (data.mode === 'QUICK') return { ...result, ...answerForm(data.answer) }
  const collection = data.mode === 'LINKED' ? 'blanks' : 'questions'
  result.items = (data.content[collection] || []).map(item => ({ key: ++itemKey, id: item.id, title: item.title || item.label, relation: item.relation || '', ...answerForm(data.answer[item.id]) }))
  return result
}
async function openEdit(row) {
  editing.value = row
  const res = await api.get(`/unified-question/manage/${row.id}`)
  form.value = toForm(res.data)
  dlgVisible.value = true
}
function buildPayload(value) {
  const base = { mode: value.mode, conceptName: value.conceptName, difficulty: value.difficulty }
  if (value.mode === 'NORMAL') return { ...base, content: value.content, answer: answerPayload(value) }
  const content = { title: value.title, material: value.material, estimatedMinutes: value.estimatedMinutes || 10 }
  if (value.mode === 'QUICK') return { ...base, content, answer: answerPayload(value) }
  const collection = value.mode === 'LINKED' ? 'blanks' : 'questions'
  const answer = {}
  content[collection] = value.items.map((item, index) => {
    const id = item.id || `q${index + 1}`
    answer[id] = answerPayload(item)
    return { id, [value.mode === 'LINKED' ? 'label' : 'title']: item.title, relation: item.relation || '' }
  })
  return { ...base, content, answer }
}
async function save() {
  if (!form.value.conceptName?.trim()) { ElMessage.warning('请填写知识点'); return }
  if (form.value.mode === 'NORMAL' && (!form.value.content?.trim() || !hasAnswer(form.value))) { ElMessage.warning('请填写题目，并提供文字或图片参考答案'); return }
  if (form.value.mode !== 'NORMAL' && !form.value.title?.trim()) { ElMessage.warning('请填写标题或问题'); return }
  if (form.value.mode === 'QUICK' && !hasAnswer(form.value)) { ElMessage.warning('请提供文字或图片参考答案'); return }
  if (['COMPOSITE', 'LINKED'].includes(form.value.mode) && form.value.items.some(x => !x.title?.trim() || !hasAnswer(x))) { ElMessage.warning('请补全每一项内容和文字或图片参考答案'); return }
  saving.value = true
  try {
    const payload = buildPayload(form.value)
    if (editing.value) await api.put(`/unified-question/manage/${editing.value.id}`, payload)
    else await api.post('/unified-question/manage', payload)
    ElMessage.success(editing.value ? '修改已保存' : '已保存为草稿，请审核后发布')
    dlgVisible.value = false
    await load()
  } finally { saving.value = false }
}
async function changeStatus(row, status) {
  const action = status === 'PUBLISHED' ? '发布到学生端' : '停用'
  try { await ElMessageBox.confirm(`确认${action}“${row.title}”？`, '状态确认', { type: 'warning' }) } catch { return }
  await api.put(`/unified-question/manage/${row.id}/status`, { status })
  ElMessage.success(status === 'PUBLISHED' ? '已发布到学生端' : '已停用')
  await load()
}
async function remove(row) { await api.delete(`/unified-question/manage/${row.id}`); ElMessage.success('草稿已删除'); await load() }
async function generate() {
  if (!aiForm.conceptName.trim()) { ElMessage.warning('请填写知识点'); return }
  aiLoading.value = true
  try {
    const res = await api.post('/unified-question/ai-generate', { ...aiForm }, { timeout: 180000 })
    ElMessage.success(`已生成并保存 ${res.data.length} 份草稿，请逐题审核`)
    aiVisible.value = false
    filters.mode = aiForm.mode
    filters.status = 'DRAFT'
    await load()
  } finally { aiLoading.value = false }
}
function formatSize(size) { return size > 1024 * 1024 ? `${(size / 1024 / 1024).toFixed(1)} MB` : `${Math.ceil(size / 1024)} KB` }
function onImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) { importFile.value = null; return }
  const ext = file.name.slice(file.name.lastIndexOf('.')).toLowerCase()
  if (!['.docx', '.pdf', '.txt'].includes(ext)) { clearImportFile(); return ElMessage.warning('仅支持 DOCX、PDF、TXT 文件') }
  if (file.size > 20 * 1024 * 1024) { clearImportFile(); return ElMessage.warning('文件不能超过 20 MB') }
  importFile.value = file
}
function clearImportFile() { importFile.value = null; if (importInput.value) importInput.value.value = '' }
async function extractFile() {
  if (!importFile.value) return ElMessage.warning('请选择题目文件')
  if (!importForm.conceptName.trim()) return ElMessage.warning('请填写知识点')
  importLoading.value = true
  try {
    const data = new FormData()
    data.append('file', importFile.value)
    Object.entries(importForm).forEach(([key, value]) => data.append(key, value))
    const res = await api.post('/unified-question/import-file', data, { timeout: 180000 })
    ElMessage.success(`已提取并保存 ${res.data.length} 份草稿，请逐题审核`)
    importVisible.value = false
    filters.mode = importForm.mode
    filters.status = 'DRAFT'
    await load()
  } finally { importLoading.value = false }
}
function demoPayload(demo, mode) {
  if (mode === 'QUICK') return buildPayload({ ...baseForm('QUICK'), conceptName: demo.concept || demo.subject, difficulty: '中', title: demo.title, material: demo.material, ...answerForm(demo) })
  const value = { ...baseForm(mode), conceptName: demo.concept, difficulty: '中', title: demo.title, material: demo.material, estimatedMinutes: demo.estimatedMinutes || 10 }
  const source = mode === 'LINKED' ? demo.blanks : demo.questions
  value.items = source.map(item => ({ ...blankItem(), id: item.id, title: item.title || item.label, relation: item.relation || '', ...answerForm(item) }))
  return buildPayload(value)
}
async function importDemos() {
  importing.value = true
  try {
    const [all, info] = await Promise.all([api.get('/unified-question/manage'), api.get('/auth/info')])
    const teacherSubject = info.data.subject
    const titles = new Set((all.data || []).map(x => x.title))
    const jobs = [
      ...compositeDemos.filter(x => x.subject === teacherSubject).map(x => ({ title: x.title, payload: demoPayload(x, 'COMPOSITE') })),
      ...(linkedFillDemo.subject === teacherSubject ? [{ title: linkedFillDemo.title, payload: demoPayload(linkedFillDemo, 'LINKED') }] : []),
      ...quickQuestions.filter(x => x.subject === teacherSubject).map(x => ({ title: x.title, payload: demoPayload(x, 'QUICK') }))
    ]
    let count = 0
    for (const job of jobs) {
      if (titles.has(job.title)) continue
      await api.post('/unified-question/manage', job.payload)
      titles.add(job.title)
      count++
    }
    ElMessage.success(count ? `已导入 ${count} 道/套演示草稿，请审核后发布` : '内置演示题均已存在，无需重复导入')
    await load()
  } finally { importing.value = false }
}
onMounted(load)
</script>

<style scoped>
.header-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.header-actions .el-button { margin-left: 0; }
.filter-bar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; column-gap: 12px; }
.items-heading { display: flex; align-items: center; justify-content: space-between; margin: 10px 0 12px; padding-left: 8px; }
.item-card { margin-bottom: 14px; background: #fafbfe; }
.item-title { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.editor-form { max-height: 72vh; overflow-y: auto; padding-right: 8px; }
.import-file { display: block; max-width: 100%; line-height: 32px; }
.file-name { margin: 4px 0 0; color: #86909c; font-size: 12px; }
@media (max-width: 700px) { .form-grid { grid-template-columns: 1fr; } .filter-bar > * { width: 100% !important; } }
</style>

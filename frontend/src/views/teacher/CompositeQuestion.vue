<template>
  <div class="composite-manage">
    <div class="soft-card list-card">
      <div class="page-header manage-header">
        <div>
          <h2 class="ph-title">综合题管理</h2>
          <p class="ph-desc">一套题干关联多个小问；先保存草稿并预览，确认后发布到学生端</p>
        </div>
        <div class="ph-extra header-actions">
          <el-button :loading="importing" @click="importDemos">导入两套内置演示题</el-button>
          <el-button type="primary" @click="openCreate">+ 新建综合题</el-button>
        </div>
      </div>

      <el-alert type="info" :closable="false" show-icon class="storage-note">
        <template #title>复用现有题库保存，不新增表、不修改字段；学生练习进度仅保存在其浏览器。</template>
      </el-alert>

      <el-table :data="rows" v-loading="loading" stripe empty-text="暂无综合题，可新建或导入内置演示题">
        <el-table-column label="题组" min-width="260">
          <template #default="{ row }">
            <div class="title-cell"><strong>{{ row.title }}</strong><span>{{ row.subject }} · {{ row.questionCount }} 个小问 · 约 {{ row.estimatedMinutes }} 分钟</span></div>
          </template>
        </el-table-column>
        <el-table-column prop="conceptName" label="知识点" min-width="160" show-overflow-tooltip />
        <el-table-column label="难度" width="76">
          <template #default="{ row }"><el-tag size="small" :type="difficultyType(row.difficulty)">{{ row.difficulty }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="94">
          <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)" effect="light">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="290" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="previewRow(row)">学生预览</el-button>
            <el-button v-if="row.status !== 'PUBLISHED'" link type="success" @click="publish(row)">发布</el-button>
            <el-button v-else link type="warning" @click="disable(row)">停用</el-button>
            <el-popconfirm v-if="row.status === 'DRAFT'" title="确定删除这份草稿？此操作不可恢复" @confirm="remove(row)">
              <template #reference><el-button link type="danger">删除</el-button></template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="editorVisible" :title="editingId ? '编辑综合题' : '新建综合题'" width="1080px" top="4vh" class="composite-editor" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="base-grid">
          <el-form-item label="题组标题" required class="span-2"><el-input v-model="form.title" maxlength="200" show-word-limit placeholder="例如：铁及其化合物综合探究" /></el-form-item>
          <el-form-item label="知识点" required><el-input v-model="form.conceptName" maxlength="200" placeholder="本题关联的核心知识点" /></el-form-item>
          <el-form-item label="难度" required>
            <el-radio-group v-model="form.difficulty"><el-radio-button value="易">易</el-radio-button><el-radio-button value="中">中</el-radio-button><el-radio-button value="难">难</el-radio-button></el-radio-group>
          </el-form-item>
          <el-form-item label="预计用时（分钟）"><el-input-number v-model="form.estimatedMinutes" :min="1" :max="180" /></el-form-item>
        </div>
        <el-form-item label="共用题干" required><el-input v-model="form.material" type="textarea" :rows="4" maxlength="12000" show-word-limit placeholder="描述实验材料、已知条件或问题情境，所有小问共用这段内容" /></el-form-item>

        <div class="questions-heading"><div><h3>关联小问</h3><p>按解题顺序排列，每问可独立判分并提供提示。</p></div><el-button @click="addQuestion">+ 添加小问</el-button></div>
        <section v-for="(question, index) in form.questions" :key="question.id" class="question-editor">
          <div class="question-editor-head"><strong>第 {{ index + 1 }} 问</strong><el-button link type="danger" :disabled="form.questions.length === 1" @click="removeQuestion(index)">删除本问</el-button></div>
          <el-form-item label="小问内容" required><el-input v-model="question.title" type="textarea" :rows="2" maxlength="4000" placeholder="输入这一问需要学生完成的任务" /></el-form-item>
          <el-form-item label="与前后小问的联系"><el-input v-model="question.relation" maxlength="1000" placeholder="例如：本问确定产物，下一问将据此书写离子方程式" /></el-form-item>
          <el-form-item label="参考答案" required><el-input v-model="question.referenceAnswer" type="textarea" :rows="2" maxlength="8000" placeholder="完整、规范的参考答案" /></el-form-item>
          <div class="answer-grid">
            <el-form-item label="可接受答案（每行一个）"><el-input v-model="question.acceptedText" type="textarea" :rows="3" placeholder="氢气&#10;H2&#10;H₂" /></el-form-item>
            <el-form-item label="必答关键词（每组一行，同组备选用 | 分隔）"><el-input v-model="question.requiredText" type="textarea" :rows="3" placeholder="氧气 | O2 | O₂&#10;带火星 | 复燃" /></el-form-item>
            <el-form-item label="分级提示（每行一级，最多 6 级）"><el-input v-model="question.hintsText" type="textarea" :rows="3" placeholder="先给思考方向&#10;再给关键线索" /></el-form-item>
            <el-form-item label="快速解析"><el-input v-model="question.quickSolution" type="textarea" :rows="3" maxlength="4000" placeholder="用最短路径说明解题关键" /></el-form-item>
          </div>
        </section>
      </el-form>
      <template #footer>
        <div class="editor-footer"><span>{{ editingStatus === 'PUBLISHED' ? '保存后仍保持发布状态' : '保存后仍保持当前状态，需点击“发布”才会对学生可见' }}</span><div><el-button @click="previewEditor">预览学生效果</el-button><el-button @click="editorVisible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存{{ editingStatus === 'DRAFT' ? '草稿' : '' }}</el-button></div></div>
      </template>
    </el-dialog>

    <el-dialog v-model="previewVisible" title="学生端作答预览" width="1120px" top="3vh" class="preview-dialog" :close-on-click-modal="false" destroy-on-close>
      <el-alert type="success" :closable="false" show-icon title="这里用于检查题干、提示与判分设置；预览答案只保存在本机浏览器，不写数据库。" class="preview-note" />
      <CompositeQuestionSession v-if="previewDemo" :key="previewDemo.id" :demo="previewDemo" @back="previewVisible = false" />
      <template #footer><el-button type="primary" @click="previewVisible = false">关闭预览</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../../api'
import { compositeDemos } from '../../data/quickPracticeDemo'
import CompositeQuestionSession from '../../components/practice/CompositeQuestionSession.vue'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const importing = ref(false)
const editorVisible = ref(false)
const previewVisible = ref(false)
const editingId = ref(null)
const editingStatus = ref('DRAFT')
const form = ref(emptyForm())
const previewDemo = ref(null)

function emptyQuestion(index = 0) {
  return { id: `q${Date.now().toString(36)}${index}`, title: '', relation: '', referenceAnswer: '', acceptedText: '', requiredText: '', hintsText: '', quickSolution: '' }
}
function emptyForm() {
  return { title: '', conceptName: '', difficulty: '中', estimatedMinutes: 10, material: '', questions: [emptyQuestion()] }
}
function statusLabel(status) { return { DRAFT: '草稿', PUBLISHED: '已发布', DISABLED: '已停用' }[status] || status }
function statusType(status) { return { DRAFT: 'info', PUBLISHED: 'success', DISABLED: 'warning' }[status] || 'info' }
function difficultyType(value) { return { 易: 'success', 中: 'warning', 难: 'danger' }[value] || 'info' }
function lines(value) { return String(value || '').split('\n').map(item => item.trim()).filter(Boolean) }
function requiredGroups(value) { return lines(value).map(line => line.split(/[|｜]/).map(item => item.trim()).filter(Boolean)).filter(group => group.length) }

function demoToPayload(demo) {
  const content = {
    schemaVersion: 1,
    title: demo.title.trim(),
    material: demo.material.trim(),
    estimatedMinutes: Number(demo.estimatedMinutes) || 10,
    questions: demo.questions.map(question => ({ id: question.id, title: question.title, relation: question.relation || '' }))
  }
  const answer = {}
  demo.questions.forEach(question => {
    answer[question.id] = {
      referenceAnswer: question.referenceAnswer || question.answer || '',
      accepted: question.accepted || [],
      required: question.required || [],
      hints: question.hints || [],
      quickSolution: question.quickSolution || question.referenceAnswer || ''
    }
  })
  return {
    subject: demo.subject,
    conceptName: demo.concept,
    difficulty: { 中等: '中', 简单: '易', 困难: '难' }[demo.difficulty] || demo.difficulty || '中',
    content,
    answer
  }
}

function payloadToDemo(payload, id) {
  return {
    id,
    subject: payload.subject || '化学',
    title: payload.content.title,
    difficulty: payload.difficulty,
    concept: payload.conceptName,
    material: payload.content.material,
    estimatedMinutes: payload.content.estimatedMinutes,
    questions: payload.content.questions.map(question => ({
      ...question,
      ...(payload.answer[question.id] || {})
    }))
  }
}

function formToPayload() {
  const payload = {
    conceptName: form.value.conceptName.trim(),
    difficulty: form.value.difficulty,
    content: {
      schemaVersion: 1,
      title: form.value.title.trim(),
      material: form.value.material.trim(),
      estimatedMinutes: form.value.estimatedMinutes,
      questions: form.value.questions.map(question => ({ id: question.id, title: question.title.trim(), relation: question.relation.trim() }))
    },
    answer: {}
  }
  form.value.questions.forEach(question => {
    payload.answer[question.id] = {
      referenceAnswer: question.referenceAnswer.trim(),
      accepted: lines(question.acceptedText),
      required: requiredGroups(question.requiredText),
      hints: lines(question.hintsText),
      quickSolution: question.quickSolution.trim()
    }
  })
  return payload
}

function validatePayload(payload) {
  if (!payload.content.title || !payload.content.material || !payload.conceptName) return '请完整填写题组标题、知识点和共用题干'
  for (let i = 0; i < payload.content.questions.length; i++) {
    const question = payload.content.questions[i]
    const answer = payload.answer[question.id]
    if (!question.title || !answer.referenceAnswer) return `请完整填写第 ${i + 1} 问的题目和参考答案`
    if (!answer.accepted.length && !answer.required.length) return `第 ${i + 1} 问至少设置一个可接受答案或必答关键词`
  }
  return ''
}

async function load() {
  loading.value = true
  try { rows.value = (await api.get('/composite/manage')).data || [] } finally { loading.value = false }
}
function openCreate() {
  editingId.value = null
  editingStatus.value = 'DRAFT'
  form.value = emptyForm()
  editorVisible.value = true
}
async function openEdit(row) {
  const detail = (await api.get(`/composite/manage/${row.id}`)).data
  editingId.value = row.id
  editingStatus.value = detail.status
  form.value = {
    title: detail.content.title,
    conceptName: detail.conceptName,
    difficulty: detail.difficulty,
    estimatedMinutes: detail.content.estimatedMinutes || 10,
    material: detail.content.material,
    questions: detail.content.questions.map(question => {
      const answer = detail.answer[question.id] || {}
      return {
        id: question.id,
        title: question.title,
        relation: question.relation || '',
        referenceAnswer: answer.referenceAnswer || '',
        acceptedText: (answer.accepted || []).join('\n'),
        requiredText: (answer.required || []).map(group => (Array.isArray(group) ? group : [group]).join(' | ')).join('\n'),
        hintsText: (answer.hints || []).join('\n'),
        quickSolution: answer.quickSolution || ''
      }
    })
  }
  editorVisible.value = true
}
function addQuestion() { form.value.questions.push(emptyQuestion(form.value.questions.length)) }
function removeQuestion(index) { if (form.value.questions.length > 1) form.value.questions.splice(index, 1) }

async function save() {
  const payload = formToPayload()
  const validation = validatePayload(payload)
  if (validation) { ElMessage.warning(validation); return null }
  saving.value = true
  try {
    const res = editingId.value
      ? await api.put(`/composite/manage/${editingId.value}`, payload)
      : await api.post('/composite/manage', payload)
    ElMessage.success(editingStatus.value === 'DRAFT' ? '草稿已保存' : '综合题已保存')
    editorVisible.value = false
    await load()
    return res.data
  } finally { saving.value = false }
}

async function publish(row) {
  try { await ElMessageBox.confirm(`发布后，学生即可在“在线练习 → 综合大题”中看到《${row.title}》。`, '发布综合题', { type: 'success', confirmButtonText: '确认发布' }) } catch { return }
  await api.put(`/composite/manage/${row.id}/status`, { status: 'PUBLISHED' })
  ElMessage.success('已发布到学生端')
  await load()
}
async function disable(row) {
  try { await ElMessageBox.confirm(`停用后，学生端将不再显示《${row.title}》，教师端仍保留题目。`, '停用综合题', { type: 'warning', confirmButtonText: '确认停用' }) } catch { return }
  await api.put(`/composite/manage/${row.id}/status`, { status: 'DISABLED' })
  ElMessage.success('已停用，学生端不再显示')
  await load()
}
async function remove(row) {
  await api.delete(`/composite/manage/${row.id}`)
  ElMessage.success('草稿已删除')
  await load()
}
async function previewRow(row) {
  const detail = (await api.get(`/composite/manage/${row.id}`)).data
  previewDemo.value = payloadToDemo({ conceptName: detail.conceptName, difficulty: detail.difficulty, content: detail.content, answer: detail.answer, subject: detail.subject }, `teacher-preview-${detail.id}`)
  previewVisible.value = true
}
function previewEditor() {
  const payload = formToPayload()
  const validation = validatePayload(payload)
  if (validation) { ElMessage.warning(validation); return }
  previewDemo.value = payloadToDemo({ ...payload, subject: '化学' }, `teacher-preview-${editingId.value || 'new'}`)
  previewVisible.value = true
}
async function importDemos() {
  importing.value = true
  try {
    const existingTitles = new Set(rows.value.map(row => row.title))
    let imported = 0
    let skipped = 0
    for (const demo of compositeDemos) {
      if (existingTitles.has(demo.title)) { skipped++; continue }
      await api.post('/composite/manage', demoToPayload(demo))
      imported++
    }
    ElMessage.success(imported ? `已导入 ${imported} 套演示题为草稿，请在列表中逐套发布` : '两套演示题均已存在，无需重复导入')
    if (skipped && imported) ElMessage.info(`已跳过 ${skipped} 套同标题题目`)
    await load()
  } finally { importing.value = false }
}

onMounted(load)
</script>

<style scoped>
.manage-header { margin-bottom: 16px; }
.header-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.header-actions :deep(.el-button) { margin-left: 0; }
.storage-note { margin-bottom: 18px; }
.title-cell { display: flex; flex-direction: column; gap: 6px; padding: 5px 0; }
.title-cell strong { line-height: 1.55; }
.title-cell span { color: var(--ink-3); font-size: 12px; }
.base-grid { display: grid; grid-template-columns: 1fr 1fr 220px; gap: 0 18px; }
.base-grid .span-2 { grid-column: span 2; }
.questions-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin: 8px 0 14px; padding-top: 16px; border-top: 1px solid var(--line); }
.questions-heading h3 { margin: 0 0 5px; font-size: 17px; }
.questions-heading p { margin: 0; color: var(--ink-3); font-size: 13px; }
.question-editor { margin-bottom: 14px; padding: 16px 18px 4px; border: 1px solid #e2e9f2; border-radius: 12px; background: #f8fafd; }
.question-editor-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; color: #315b91; }
.answer-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.editor-footer { width: 100%; display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.editor-footer > span { color: var(--ink-3); font-size: 12px; text-align: left; }
.preview-note { margin-bottom: 16px; }
:deep(.composite-editor .el-dialog__body), :deep(.preview-dialog .el-dialog__body) { max-height: 76vh; overflow-y: auto; }
:deep(.preview-dialog .demo-toolbar) { display: none; }
@media (max-width: 900px) {
  .manage-header { flex-direction: column; align-items: stretch; }
  .base-grid { grid-template-columns: 1fr 1fr; }
  .base-grid .span-2 { grid-column: span 2; }
  .answer-grid { grid-template-columns: 1fr; }
  .editor-footer { align-items: flex-start; flex-direction: column; }
}
@media (max-width: 600px) {
  .base-grid { grid-template-columns: 1fr; }
  .base-grid .span-2 { grid-column: auto; }
  .question-editor { padding: 14px 12px 2px; }
  .questions-heading { align-items: flex-start; }
}
</style>

<template>
  <div class="neo4j-page">
    <div class="overview" v-if="overview">
      <div class="metric"><span>节点总数</span><strong>{{ overview.nodeTotal }}</strong></div>
      <div class="metric"><span>关系总数</span><strong>{{ overview.relationshipTotal }}</strong></div>
      <div class="metric types"><span>节点标签</span><div><el-tag v-for="(count, name) in overview.labelCounts" :key="name" size="small">{{ name }} {{ count }}</el-tag></div></div>
    </div>

    <div class="bar">
      <el-select v-model="filters.label" clearable placeholder="全部标签" style="width:140px" @change="search">
        <el-option v-for="label in labels" :key="label" :label="label" :value="label" />
      </el-select>
      <el-select v-model="filters.subject" clearable filterable placeholder="全部学科" style="width:130px" @change="search">
        <el-option v-for="s in subjects" :key="s" :label="s" :value="s" />
      </el-select>
      <el-input v-model="filters.keyword" clearable placeholder="搜索名称、描述或类型" style="width:250px" @keyup.enter="search" @clear="search" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="loadAll">刷新</el-button>
      <el-button type="success" @click="openNode()">新增节点</el-button>
      <el-button type="warning" @click="openRelation()">新增关系</el-button>
    </div>

    <el-alert title="此页面直接操作 Neo4j。删除节点会同时删除其全部关系，请先确认备份并二次核对。" type="warning" :closable="false" show-icon style="margin-bottom:14px" />

    <el-table :data="nodes" border stripe v-loading="loading" highlight-current-row @current-change="selectNode">
      <el-table-column prop="name" label="名称 / 描述" min-width="200" show-overflow-tooltip />
      <el-table-column label="标签" width="140"><template #default="{ row }">{{ row.labels.join(', ') }}</template></el-table-column>
      <el-table-column label="学科" width="90"><template #default="{ row }">{{ row.props.subject || '化学（旧数据）' }}</template></el-table-column>
      <el-table-column label="属性" min-width="280" show-overflow-tooltip><template #default="{ row }">{{ JSON.stringify(row.props) }}</template></el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="selectNode(row)">关系</el-button>
          <el-button size="small" type="primary" @click="openNode(row)">编辑</el-button>
          <el-popconfirm title="删除节点及其全部关系？此操作不可撤销" width="260" @confirm="removeNode(row)">
            <template #reference><el-button size="small" type="danger">删除</el-button></template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top:14px;justify-content:flex-end" background layout="total, prev, pager, next" :total="total" :page-size="filters.size" :current-page="filters.page" @current-change="p => { filters.page = p; loadNodes() }" />

    <el-card style="margin-top:20px" shadow="never">
      <template #header><div class="relation-head"><span>节点关系{{ selected ? `：${selected.name}` : '（请先在上方选择节点）' }}</span><el-button size="small" :disabled="!selected" @click="loadRelations">刷新关系</el-button></div></template>
      <el-table :data="relations" border stripe max-height="360">
        <el-table-column prop="type" label="关系类型" width="170" />
        <el-table-column prop="sourceName" label="起点" min-width="160" show-overflow-tooltip />
        <el-table-column prop="targetName" label="终点" min-width="160" show-overflow-tooltip />
        <el-table-column label="属性" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ JSON.stringify(row.props) }}</template></el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="openRelation(row)">编辑属性</el-button>
            <el-popconfirm title="确定删除这条关系？" @confirm="removeRelation(row)"><template #reference><el-button size="small" type="danger">删除</el-button></template></el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="nodeDialog" :title="editingNode ? '编辑节点属性' : '新增节点'" width="600px">
      <el-form label-width="90px">
        <el-form-item label="节点标签"><el-select v-model="nodeForm.label" :disabled="!!editingNode" style="width:100%"><el-option v-for="label in labels" :key="label" :label="label" :value="label" /></el-select></el-form-item>
        <el-form-item label="属性 JSON"><el-input v-model="nodeForm.propsText" type="textarea" :rows="10" placeholder='例如：{"name":"氧化反应","subject":"化学","description":"…"}' /></el-form-item>
      </el-form>
      <template #footer><el-button @click="nodeDialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveNode">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="relationDialog" :title="editingRelation ? '编辑关系属性' : '新增关系'" width="600px">
      <el-form label-width="90px">
        <template v-if="!editingRelation">
          <el-form-item label="起点节点"><el-select v-model="relationForm.source" filterable remote :remote-method="searchNodeOptions" style="width:100%" placeholder="输入名称搜索"><el-option v-for="n in nodeOptions" :key="n.id" :label="`${n.name}（${n.labels.join(',')}）`" :value="n.id" /></el-select></el-form-item>
          <el-form-item label="关系类型"><el-select v-model="relationForm.type" filterable style="width:100%"><el-option v-for="type in relationTypes" :key="type" :label="type" :value="type" /></el-select></el-form-item>
          <el-form-item label="终点节点"><el-select v-model="relationForm.target" filterable remote :remote-method="searchNodeOptions" style="width:100%" placeholder="输入名称搜索"><el-option v-for="n in nodeOptions" :key="n.id" :label="`${n.name}（${n.labels.join(',')}）`" :value="n.id" /></el-select></el-form-item>
        </template>
        <el-alert v-else :title="`${editingRelation.sourceName} → ${editingRelation.type} → ${editingRelation.targetName}`" :closable="false" style="margin-bottom:16px" />
        <el-form-item label="属性 JSON"><el-input v-model="relationForm.propsText" type="textarea" :rows="7" placeholder="{}" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="relationDialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveRelation">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'

const subjects = ['语文', '数学', '英语', '物理', '化学', '生物', '历史', '地理', '政治']
const overview = ref(null)
const labels = ref([])
const relationTypes = ref([])
const nodes = ref([])
const total = ref(0)
const loading = ref(false)
const saving = ref(false)
const selected = ref(null)
const relations = ref([])
const filters = reactive({ label: '', subject: '', keyword: '', page: 1, size: 10 })
const nodeDialog = ref(false)
const relationDialog = ref(false)
const editingNode = ref(null)
const editingRelation = ref(null)
const nodeForm = reactive({ label: 'Concept', propsText: '' })
const relationForm = reactive({ source: '', target: '', type: '', propsText: '{}' })
const nodeOptions = ref([])

function parseProps(text) {
  const value = JSON.parse(text || '{}')
  if (!value || Array.isArray(value) || typeof value !== 'object') throw new Error('属性必须是 JSON 对象')
  return value
}
async function loadOverview() {
  const res = await http.get('/dbadmin/neo4j/overview')
  overview.value = res.data
  labels.value = res.data.labels
  relationTypes.value = res.data.relationTypes
}
async function loadNodes() {
  loading.value = true
  try {
    const res = await http.get('/dbadmin/neo4j/nodes', { params: { ...filters, label: filters.label || undefined, subject: filters.subject || undefined, keyword: filters.keyword || undefined } })
    nodes.value = res.data.list
    total.value = res.data.total
  } finally { loading.value = false }
}
async function loadRelations() {
  if (!selected.value) { relations.value = []; return }
  const res = await http.get('/dbadmin/neo4j/relations', { params: { nodeId: selected.value.id } })
  relations.value = res.data
}
function loadAll() { selected.value = null; relations.value = []; return Promise.all([loadOverview(), loadNodes()]) }
function search() { filters.page = 1; selected.value = null; relations.value = []; loadNodes() }
function selectNode(row) { selected.value = row || null; loadRelations() }
function openNode(row) {
  editingNode.value = row || null
  nodeForm.label = row ? row.labels[0] : (filters.label || 'Concept')
  nodeForm.propsText = JSON.stringify(row ? row.props : { name: '', subject: filters.subject || '化学' }, null, 2)
  nodeDialog.value = true
}
async function saveNode() {
  saving.value = true
  try {
    const props = parseProps(nodeForm.propsText)
    if (editingNode.value) await http.put(`/dbadmin/neo4j/nodes/${editingNode.value.id}`, { props })
    else await http.post('/dbadmin/neo4j/nodes', { label: nodeForm.label, props })
    ElMessage.success('节点已保存')
    nodeDialog.value = false
    selected.value = null
    await loadAll()
  } catch (e) {
    if (e instanceof SyntaxError || e.message === '属性必须是 JSON 对象') ElMessage.error('属性 JSON 格式不正确')
  } finally { saving.value = false }
}
async function removeNode(row) {
  await http.delete(`/dbadmin/neo4j/nodes/${row.id}`)
  ElMessage.success('节点及其关系已删除')
  selected.value = null
  await loadAll()
}
async function searchNodeOptions(keyword) {
  const res = await http.get('/dbadmin/neo4j/nodes', { params: { keyword: keyword || undefined, page: 1, size: 100 } })
  nodeOptions.value = res.data.list
}
function openRelation(row) {
  editingRelation.value = row || null
  relationForm.source = selected.value?.id || ''
  relationForm.target = ''
  relationForm.type = relationTypes.value[0] || ''
  relationForm.propsText = JSON.stringify(row ? row.props : {}, null, 2)
  nodeOptions.value = selected.value ? [selected.value] : []
  relationDialog.value = true
}
async function saveRelation() {
  saving.value = true
  try {
    const props = parseProps(relationForm.propsText)
    if (editingRelation.value) await http.put(`/dbadmin/neo4j/relations/${editingRelation.value.id}`, { props })
    else {
      if (!relationForm.source || !relationForm.target) throw new Error('请选择起点和终点节点')
      await http.post('/dbadmin/neo4j/relations', { source: relationForm.source, target: relationForm.target, type: relationForm.type, props })
    }
    ElMessage.success('关系已保存')
    relationDialog.value = false
    await Promise.all([loadOverview(), loadRelations()])
  } catch (e) {
    if (e instanceof SyntaxError || ['属性必须是 JSON 对象', '请选择起点和终点节点'].includes(e.message)) ElMessage.error(e.message || '属性 JSON 格式不正确')
  } finally { saving.value = false }
}
async function removeRelation(row) {
  await http.delete(`/dbadmin/neo4j/relations/${row.id}`)
  ElMessage.success('关系已删除')
  await Promise.all([loadOverview(), loadRelations()])
}
onMounted(loadAll)
</script>

<style scoped>
.neo4j-page { padding-bottom:24px; }
.overview { display:flex; gap:14px; margin-bottom:18px; flex-wrap:wrap; }
.metric { min-width:140px; background:#f5f7fa; border-radius:8px; padding:14px 18px; display:flex; flex-direction:column; gap:6px; }
.metric span { color:#86909c; font-size:13px; }
.metric strong { font-size:25px; color:#1f2d3d; }
.metric.types { flex:1; min-width:320px; }
.metric.types div { display:flex; gap:6px; flex-wrap:wrap; }
.bar { display:flex; gap:10px; margin-bottom:14px; flex-wrap:wrap; }
.relation-head { display:flex; justify-content:space-between; align-items:center; font-weight:600; }
</style>

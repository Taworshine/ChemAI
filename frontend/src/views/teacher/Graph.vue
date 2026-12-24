<template>
  <div class="graph-page">
    <div class="soft-card toolbar">
      <div>
        <h3 class="title">{{ ownSubject || '本学科' }}本体图谱</h3>
        <p class="subtitle">仅展示本人任教学科的 Neo4j 本体，支持查看、搜索和展开，不支持编辑</p>
      </div>
      <div class="tools">
        <el-input v-model="keyword" size="small" placeholder="搜索本学科本体名称或描述" clearable style="width:220px" :prefix-icon="Search" />
        <el-button size="small" :type="focusOn ? 'primary' : 'default'" plain @click="toggleFocus">{{ focusOn ? '退出聚焦' : '聚焦模式' }}</el-button>
        <el-button size="small" plain @click="expandAll">展开全部</el-button>
        <el-button size="small" plain @click="collapseAll">收起全部</el-button>
        <el-button size="small" @click="load">刷新</el-button>
      </div>
    </div>

    <div class="body">
      <div class="soft-card canvas-card">
        <div class="legend">
          <span v-for="t in ontoLegend" :key="t.label"><i class="dot" :style="{ background: THEME_COLORS[t.label] || '#999' }"></i>{{ t.label === 'Section' ? '教材章节' : t.label }}{{ t.count > 1 ? ` ${t.count}` : '' }}</span>
          <span class="stats faint">{{ statText }}</span>
          <span class="zoom-btns">
            <el-button size="small" circle @click="zoom(1.25)"><el-icon><ZoomIn /></el-icon></el-button>
            <el-button size="small" circle @click="zoom(0.8)"><el-icon><ZoomOut /></el-icon></el-button>
            <el-button size="small" circle @click="fit"><el-icon><Aim /></el-icon></el-button>
          </span>
        </div>
        <div ref="container" class="canvas"></div>
        <el-empty v-if="loaded && !allNodes.length" class="empty-graph" description="本学科暂无本体数据" />
      </div>

      <div class="soft-card detail" v-if="current">
        <div class="detail-head">
          <el-tag size="small" effect="dark" :color="colorOf(current.nodeType)" style="border:none">{{ typeName(current.nodeType) }}</el-tag>
          <el-icon class="close" @click="current = null"><Close /></el-icon>
        </div>
        <h4>{{ current.label }}</h4>
        <div class="kv" v-for="(v, k) in displayProps" :key="k"><span class="k">{{ fieldName(k) }}</span><span class="v">{{ v }}</span></div>
        <el-alert title="本体数据为只读，如需调整请联系管理员" type="info" :closable="false" show-icon style="margin-top:16px" />
      </div>
      <div class="soft-card detail empty" v-else><el-empty description="点击节点查看属性，展开 / 收起上下游" :image-size="90" /></div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { Search, Close, ZoomIn, ZoomOut, Aim } from '@element-plus/icons-vue'
import api from '../../api'
import { colorsOf, TYPE_NAMES, FIELD_NAMES, toG6Data, createGraph, computeVisible, FORCE_LAYOUT, ONTO_LEGEND } from '../../utils/graphRender'

const THEME = 'teacher'
const THEME_COLORS = colorsOf(THEME)
const container = ref(null)
const ownSubject = ref('')
const keyword = ref('')
const current = ref(null)
const focusOn = ref(false)
const loaded = ref(false)
const ontoLegend = ref([])
const counts = ref({ nodes: 0, total: 0, edges: 0 })
let graph = null
let allNodes = []
let allEdges = []
let matched = new Set()
let expanded = new Set()
let graphInited = false

const colorOf = t => THEME_COLORS[t] || '#999'
const typeName = t => TYPE_NAMES[t] || t
const fieldName = k => FIELD_NAMES[k] || k
const displayProps = computed(() => current.value ? Object.fromEntries(Object.entries(current.value.props).filter(([k]) => !['x', 'y'].includes(k))) : {})
const statText = computed(() => loaded.value ? `可见 ${counts.value.nodes} / 共 ${counts.value.total} 个节点 · ${counts.value.edges} 条关系` : '加载中…')

function refreshOntoLegend() {
  const countsByType = {}
  allNodes.forEach(n => { countsByType[n.label] = (countsByType[n.label] || 0) + 1 })
  ontoLegend.value = ONTO_LEGEND.filter(t => countsByType[t]).map(t => ({ label: t, count: countsByType[t] }))
}

async function load() {
  loaded.value = false
  const res = await api.get('/graph/ontology')
  ownSubject.value = res.data.subject || ownSubject.value
  allNodes = res.data.nodes || []
  allEdges = res.data.edges || []
  matched = new Set()
  expanded = new Set(allNodes.map(n => n.id))
  current.value = null
  refreshOntoLegend()
  render()
  loaded.value = true
}

let searchTimer = null
watch(keyword, () => { clearTimeout(searchTimer); searchTimer = setTimeout(runSearch, 300) })
async function runSearch() {
  if (!graphInited) return
  const q = keyword.value.trim()
  if (!q) { await load(); return }
  const res = await api.get('/graph/search', { params: { q } })
  allNodes = res.data.nodes || []
  allEdges = res.data.edges || []
  matched = new Set(res.data.matched || [])
  expanded = new Set(allNodes.map(n => n.id))
  current.value = null
  refreshOntoLegend()
  render()
}

function visibleData() {
  return keyword.value ? { nodes: allNodes, edges: allEdges, hiddenCount: new Map() } : computeVisible(allNodes, allEdges, expanded)
}
function render(center) {
  if (!graph) return
  const { nodes, edges, hiddenCount } = visibleData()
  counts.value = { nodes: nodes.length, total: allNodes.length, edges: edges.length }
  const data = toG6Data(nodes, edges, hiddenCount, THEME)
  if (!graphInited) {
    graph.data(data)
    graph.render()
    graph.fitView(30)
    graphInited = true
  } else {
    if (center) graph.updateLayout({ ...FORCE_LAYOUT, center })
    graph.changeData(data)
  }
  if (matched.size) matched.forEach(id => {
    const item = graph.findById(id)
    if (item) graph.setItemState(item, 'matched', true)
  })
}
function openDetail(model) { current.value = model }
function toggleExpand(model) {
  if (keyword.value) return
  expanded.has(model.id) ? expanded.delete(model.id) : expanded.add(model.id)
  render([model.x, model.y])
}
function expandAll() { expanded = new Set(allNodes.map(n => n.id)); render() }
function collapseAll() { expanded.clear(); render(); setTimeout(() => graph && graph.fitView(40), 500) }
function toggleFocus() { focusOn.value = !focusOn.value; if (graph) graph.setFocusMode(focusOn.value) }
function zoom(ratio) { graph && graph.zoom(ratio) }
function fit() { graph && graph.fitView(40) }
function resize() { if (graph && container.value) graph.changeSize(container.value.clientWidth, container.value.clientHeight) }

onMounted(async () => {
  await load()
  graph = createGraph(container.value, {
    theme: THEME,
    onNodeClick: model => { openDetail(model); toggleExpand(model) },
    onEdgeClick: () => {},
    onNodeDragEnd: () => {}
  })
  render()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => {
  clearTimeout(searchTimer)
  window.removeEventListener('resize', resize)
  graph && graph.destroy()
})
</script>

<style scoped>
.graph-page { display:flex; flex-direction:column; gap:16px; height:100%; }
.toolbar { display:flex; justify-content:space-between; align-items:center; padding:14px 20px; flex-wrap:wrap; gap:12px; }
.title { margin:0 0 5px; color:var(--ink); font-size:18px; }
.subtitle { margin:0; color:var(--ink-3); font-size:12px; }
.tools { display:flex; gap:8px; flex-wrap:wrap; }
.body { display:flex; gap:16px; flex:1; min-height:0; }
.canvas-card { flex:1; display:flex; flex-direction:column; padding:14px 16px; min-width:0; position:relative; }
.legend { display:flex; gap:16px; align-items:center; color:var(--ink-2); font-size:13px; padding:2px 4px 10px; flex-wrap:wrap; row-gap:6px; }
.dot { display:inline-block; width:9px; height:9px; border-radius:50%; margin-right:5px; }
.stats { margin-left:auto; font-size:12px; }
.zoom-btns { display:flex; gap:6px; }
.canvas { flex:1; min-height:360px; border-radius:12px; border:1px solid var(--line); position:relative; overflow:hidden; background-color:#fdfdff; background-image:radial-gradient(circle,#e3e8f4 1px,transparent 1px); background-size:22px 22px; }
.canvas :deep(.g6-minimap) { position:absolute; right:12px; top:12px; border-radius:10px; border:1px solid var(--line); box-shadow:0 6px 18px rgba(60,80,150,.14); background:#fff; overflow:hidden; }
.canvas :deep(.g6-tooltip) { pointer-events:none !important; }
.empty-graph { position:absolute; inset:70px 0 0; background:rgba(255,255,255,.9); }
.detail { width:300px; overflow-y:auto; }
.detail.empty { display:flex; align-items:center; justify-content:center; }
.detail-head { display:flex; justify-content:space-between; align-items:center; }
.detail-head .close { cursor:pointer; color:var(--ink-3); }
.detail h4 { margin:12px 0; color:var(--ink); }
.kv { display:flex; gap:10px; font-size:13px; margin:5px 0; }
.kv .k { width:62px; color:var(--ink-3); flex-shrink:0; }
.kv .v { color:var(--ink-2); word-break:break-word; }
@media (max-width:1100px) { .body { flex-direction:column; overflow-y:auto; } .canvas-card { min-height:420px; } .detail { width:100%; flex-shrink:0; } }
</style>

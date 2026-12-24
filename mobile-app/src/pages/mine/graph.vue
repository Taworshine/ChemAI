<template>
  <view>
    <view class="card graph-head">
      <view class="row between">
        <view>
          <text class="g-title">班级知识图谱</text>
          <text class="muted graph-sub">真实 Neo4j 节点 · 点击节点查看一跳关系</text>
        </view>
        <view class="graph-count"><text>{{ nodes.length }}</text><text class="count-label">节点</text></view>
      </view>
      <input v-model="keyword" class="input search" placeholder="搜索知识点、题型或错因" confirm-type="search" />
      <scroll-view scroll-x class="subject-scroll" :show-scrollbar="false">
        <view class="subject-row">
          <text class="subject-chip" :class="{ on: subject === '' }" @click="subject = ''">全部</text>
          <text v-for="s in subjects" :key="s" class="subject-chip" :class="{ on: subject === s }" @click="subject = s">{{ s }}</text>
        </view>
      </scroll-view>
    </view>

    <view v-if="loading" class="skeleton">
      <view class="skeleton-line" style="width:70%"></view>
      <view class="skeleton-line" style="width:45%"></view>
    </view>
    <template v-else>
      <view v-if="selectedNode" class="card detail-card">
        <view class="row between">
          <view class="node-heading">
            <text class="node-type" :class="typeClass(selectedNode.label)">{{ labelName(selectedNode.label) }}</text>
            <text class="detail-title">{{ nodeName(selectedNode) }}</text>
          </view>
          <uni-icons type="close" size="34" color="#86909c" @click="selectedId = ''" />
        </view>
        <text v-if="nodeDescription(selectedNode)" class="detail-desc">{{ nodeDescription(selectedNode) }}</text>
        <view class="relation-title">关联关系（{{ relations.length }}）</view>
        <view v-if="relations.length" class="relation-list">
          <view v-for="rel in relations" :key="rel.id + rel.direction" class="relation-item" @click="selectNode(rel.otherId)">
            <view class="relation-line">
              <text class="relation-direction">{{ rel.direction === 'out' ? '指向' : '来源' }}</text>
              <text class="relation-type">{{ rel.type }}</text>
            </view>
            <text class="relation-name">{{ rel.otherName }}</text>
            <uni-icons type="right" size="28" color="#c4c9d2" />
          </view>
        </view>
        <text v-else class="muted no-relation">该节点暂无一跳关系</text>
      </view>

      <view class="list-heading">
        <text class="list-title">图谱节点</text>
        <text class="muted">{{ filteredNodes.length }} 个结果</text>
      </view>
      <view v-if="!nodes.length" class="empty-state">
        <view class="empty-icon"><uni-icons type="map" size="72" color="#c4c9d2" /></view>
        <text class="empty-text">图谱暂无已发布节点</text>
        <text class="muted">教师完成知识入库并发布后，可在这里查看</text>
      </view>
      <view v-else-if="!filteredNodes.length" class="empty-state small-empty">
        <text class="empty-text">没有匹配的节点</text>
        <text class="muted" @click="resetFilter">清空搜索和学科筛选</text>
      </view>
      <view v-else class="node-list">
        <view v-for="node in filteredNodes" :key="node.id" class="card node-card" :class="{ selected: node.id === selectedId }" @click="selectNode(node.id)">
          <view class="node-card-main">
            <text class="node-type" :class="typeClass(node.label)">{{ labelName(node.label) }}</text>
            <text class="node-name">{{ nodeName(node) }}</text>
            <text v-if="node.props && node.props.subject" class="node-subject">{{ node.props.subject }}</text>
          </view>
          <view class="row node-foot">
            <text class="muted">{{ relationCount(node.id) }} 条关联</text>
            <text class="view-link">查看关系 ›</text>
          </view>
        </view>
      </view>
    </template>
  </view>
</template>

<script>
import { request } from '@/utils/request.js'

const LABELS = {
  Concept: '知识点', QuestionType: '题型', ThinkingPath: '思维路径', Misconception: '常见错因',
  Entity: '实体', Section: '章节'
}

export default {
  data() {
    return { loading: true, nodes: [], edges: [], keyword: '', subject: '', selectedId: '' }
  },
  computed: {
    subjects() {
      return [...new Set(this.nodes.map(node => node.props && node.props.subject).filter(Boolean))]
    },
    filteredNodes() {
      const keyword = this.keyword.trim().toLowerCase()
      return this.nodes.filter(node => {
        if (this.subject && (!node.props || node.props.subject !== this.subject)) return false
        if (!keyword) return true
        const text = `${this.nodeName(node)} ${this.nodeDescription(node)} ${this.labelName(node.label)}`.toLowerCase()
        return text.includes(keyword)
      })
    },
    selectedNode() {
      return this.nodes.find(node => node.id === this.selectedId) || null
    },
    relations() {
      if (!this.selectedId) return []
      const byId = new Map(this.nodes.map(node => [node.id, node]))
      return this.edges.filter(edge => edge.source === this.selectedId || edge.target === this.selectedId).map(edge => {
        const out = edge.source === this.selectedId
        const otherId = out ? edge.target : edge.source
        const other = byId.get(otherId)
        return { ...edge, direction: out ? 'out' : 'in', otherId, otherName: other ? this.nodeName(other) : '未知节点' }
      })
    }
  },
  onShow() { this.load() },
  onPullDownRefresh() { this.load().finally(() => uni.stopPullDownRefresh()) },
  methods: {
    async load() {
      this.loading = true
      try {
        const user = uni.getStorageSync('userInfo') || {}
        const scope = user.role === 'STUDENT' ? '?scope=student' : ''
        const data = await request({ url: '/api/graph/full' + scope })
        this.nodes = Array.isArray(data.nodes) ? data.nodes : []
        this.edges = Array.isArray(data.edges) ? data.edges : []
        if (this.selectedId && !this.nodes.some(node => node.id === this.selectedId)) this.selectedId = ''
      } catch (e) {
        this.nodes = []
        this.edges = []
      } finally {
        this.loading = false
      }
    },
    nodeName(node) {
      const props = node.props || {}
      return props.name || props.title || props.conceptName || props.description || `未命名节点 ${node.id}`
    },
    nodeDescription(node) {
      const props = node.props || {}
      return props.description && props.description !== this.nodeName(node) ? props.description : ''
    },
    labelName(label) { return LABELS[label] || label || '节点' },
    typeClass(label) {
      return { Concept: 'concept', QuestionType: 'question', ThinkingPath: 'path', Misconception: 'wrong' }[label] || 'other'
    },
    relationCount(id) { return this.edges.filter(edge => edge.source === id || edge.target === id).length },
    selectNode(id) {
      if (!this.nodes.some(node => node.id === id)) return
      this.selectedId = id
    },
    resetFilter() { this.keyword = ''; this.subject = '' }
  }
}
</script>

<style scoped>
.graph-head { padding: 30rpx; }
.g-title { display: block; font-size: 34rpx; font-weight: 650; }
.graph-sub { display: block; margin-top: 8rpx; }
.graph-count { display: flex; flex-direction: column; align-items: center; color: #00a86e; font-size: 38rpx; font-weight: 600; }
.count-label { color: #86909c; font-size: 21rpx; font-weight: 400; }
.search { margin-top: 26rpx; font-size: 27rpx; }
.subject-scroll { margin-top: 22rpx; white-space: nowrap; }
.subject-row { display: inline-flex; gap: 14rpx; padding-right: 12rpx; }
.subject-chip { display: inline-block; padding: 10rpx 24rpx; background: #f2f3f5; color: #4e5969; border-radius: 999rpx; font-size: 24rpx; }
.subject-chip.on { background: #e2f7ee; color: #00a86e; }
.detail-card { border: 2rpx solid #cceadd; }
.node-heading { flex: 1; min-width: 0; }
.node-type { display: inline-block; font-size: 20rpx; padding: 4rpx 12rpx; border-radius: 7rpx; flex-shrink: 0; }
.node-type.concept { background: #e2f7ee; color: #00a86e; }
.node-type.question { background: #eef2fa; color: #4a6fa5; }
.node-type.path { background: #f3effa; color: #7b61c9; }
.node-type.wrong { background: #fdeceb; color: #fa5151; }
.node-type.other { background: #f2f3f5; color: #4e5969; }
.detail-title { display: block; margin-top: 14rpx; font-size: 32rpx; font-weight: 600; line-height: 1.45; }
.detail-desc { display: block; margin-top: 14rpx; color: #4e5969; font-size: 25rpx; line-height: 1.65; }
.relation-title { margin: 26rpx 0 8rpx; font-size: 25rpx; color: #4e5969; font-weight: 600; }
.relation-item { display: flex; align-items: center; gap: 16rpx; padding: 20rpx 0; border-bottom: 1rpx solid #f2f3f5; }
.relation-item:last-child { border-bottom: none; }
.relation-line { width: 145rpx; flex-shrink: 0; }
.relation-direction { display: block; color: #86909c; font-size: 20rpx; }
.relation-type { display: block; color: #4a6fa5; font-size: 23rpx; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.relation-name { flex: 1; min-width: 0; color: #191919; font-size: 26rpx; }
.no-relation { display: block; padding: 20rpx 0; }
.list-heading { display: flex; align-items: center; justify-content: space-between; padding: 24rpx 36rpx 4rpx; }
.list-title { font-size: 28rpx; font-weight: 600; }
.node-list { padding-bottom: 20rpx; }
.node-card { padding: 26rpx 28rpx; margin-top: 14rpx; margin-bottom: 14rpx; }
.node-card.selected { border-color: #00b578; }
.node-card-main { display: flex; align-items: center; gap: 14rpx; }
.node-name { flex: 1; min-width: 0; color: #191919; font-size: 28rpx; font-weight: 550; }
.node-subject { color: #86909c; font-size: 22rpx; }
.node-foot { margin-top: 14rpx; }
.view-link { color: #4a6fa5; font-size: 23rpx; }
.small-empty { padding: 80rpx 0; }
</style>

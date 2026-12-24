<template>
  <view>
    <view class="favorite-head">
      <view class="seg">
        <view class="seg-item" :class="{ on: filter === 'all' }" @click="filter = 'all'">全部 {{ items.length }}</view>
        <view class="seg-item" :class="{ on: filter === 'wrong' }" @click="filter = 'wrong'">错题</view>
        <view class="seg-item" :class="{ on: filter === 'exercise' }" @click="filter = 'exercise'">习题</view>
      </view>
      <text v-if="items.length" class="clear" @click="clearAll">清空</text>
    </view>

    <view v-if="!filtered.length" class="empty-state">
      <view class="empty-icon"><uni-icons type="star" size="72" color="#c4c9d2" /></view>
      <text class="empty-text">{{ items.length ? '该分类暂无收藏' : '还没有收藏题目' }}</text>
      <text class="muted">在题库页面的错题或习题卡片上点击星标即可收藏</text>
    </view>
    <view v-else>
      <view v-for="item in filtered" :key="item.key" class="card q-card">
        <view class="row between">
          <view class="row q-meta">
            <text class="q-type" :class="item.type">{{ item.type === 'wrong' ? '错题' : '习题' }}</text>
            <text class="q-concept">{{ item.conceptName || '未标注知识点' }}</text>
          </view>
          <view class="star-btn" @click="remove(item)">
            <uni-icons type="star-filled" size="40" color="#f5a623" />
          </view>
        </view>
        <text class="q-content">{{ displayQuestionContent(item.content) || '题目内容为空' }}</text>
        <view class="row between">
          <text class="muted">{{ item.subject || '未标注学科' }}<text v-if="item.wrongReason"> · {{ item.wrongReason }}</text></text>
          <text class="muted">{{ formatDate(item.savedAt) }}</text>
        </view>
      </view>
    </view>
    <view class="storage-note">收藏快照仅保存在当前设备，并按登录账号隔离；不会上传服务器。原题删除后，收藏快照仍可查看。</view>
  </view>
</template>

<script>
import { listFavorites, removeFavorite, clearFavorites } from '@/utils/favorites.js'
import { displayQuestionContent } from '@/utils/questionContent.js'

export default {
  data() {
    return { items: [], filter: 'all' }
  },
  computed: {
    filtered() {
      return this.filter === 'all' ? this.items : this.items.filter(item => item.type === this.filter)
    }
  },
  onShow() { this.load() },
  methods: {
    displayQuestionContent,
    load() { this.items = listFavorites() },
    remove(item) {
      removeFavorite(item.key)
      this.load()
      uni.showToast({ title: '已取消收藏', icon: 'none' })
    },
    clearAll() {
      uni.showModal({
        title: '清空本机收藏？',
        content: '只清除当前账号在这台设备上的收藏快照',
        success: res => {
          if (res.confirm) {
            clearFavorites()
            this.load()
          }
        }
      })
    },
    formatDate(value) {
      if (!value) return ''
      const date = new Date(value)
      return Number.isNaN(date.getTime()) ? '' : `${date.getMonth() + 1}月${date.getDate()}日收藏`
    }
  }
}
</script>

<style scoped>
.favorite-head { display: flex; align-items: center; gap: 18rpx; padding: 26rpx 24rpx 8rpx; }
.seg { flex: 1; display: flex; background: #eceef1; border-radius: 14rpx; padding: 6rpx; }
.seg-item { flex: 1; text-align: center; padding: 13rpx 0; font-size: 25rpx; color: #4e5969; border-radius: 10rpx; }
.seg-item.on { background: #fff; color: #00b578; font-weight: 600; }
.clear { color: #fa5151; font-size: 25rpx; padding: 14rpx 8rpx; }
.q-card { padding: 28rpx 30rpx; }
.q-meta { flex: 1; min-width: 0; gap: 12rpx; }
.q-type { font-size: 20rpx; padding: 4rpx 14rpx; border-radius: 6rpx; flex-shrink: 0; }
.q-type.wrong { background: #fdeceb; color: #fa5151; }
.q-type.exercise { background: #e2f7ee; color: #00b578; }
.q-concept { font-size: 24rpx; color: #4a6fa5; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.star-btn { padding: 0 0 12rpx 24rpx; }
.q-content { display: block; color: #191919; font-size: 28rpx; line-height: 1.65; margin: 18rpx 0; white-space: pre-wrap; }
.storage-note { color: #86909c; font-size: 23rpx; line-height: 1.65; padding: 16rpx 42rpx 40rpx; text-align: center; }
</style>

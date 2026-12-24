<template>
  <view>
    <view class="notice-head">
      <text class="muted">{{ unread ? `${unread} 条未读消息` : '消息均已读' }}</text>
      <text v-if="items.length && unread" class="read-all" @click="readAll">全部已读</text>
    </view>

    <view v-if="loading" class="skeleton">
      <view class="skeleton-line" style="width:65%"></view>
      <view class="skeleton-line" style="width:85%"></view>
    </view>
    <view v-else-if="!items.length" class="empty-state">
      <view class="empty-icon"><uni-icons type="bell" size="72" color="#c4c9d2" /></view>
      <text class="empty-text">暂无会议或任务通知</text>
      <text class="muted">会议安排和指派给你的任务会在这里提醒</text>
    </view>
    <view v-else>
      <view v-for="item in items" :key="item.id" class="card notice-card" :class="{ unread: !item.read }" @click="open(item)">
        <view class="notice-icon" :class="item.type">
          <uni-icons :type="item.type === 'meeting' ? 'chat' : 'task'" size="38" :color="item.type === 'meeting' ? '#4a6fa5' : '#ed7b2f'" />
        </view>
        <view class="notice-body">
          <view class="row between">
            <text class="notice-title">{{ item.title }}</text>
            <text class="notice-time">{{ formatTime(item.time) }}</text>
          </view>
          <text class="notice-content">{{ item.content }}</text>
          <text v-if="item.type === 'task' && item.deadline" class="muted deadline">截止 {{ formatTime(item.deadline) }}</text>
        </view>
        <view v-if="!item.read" class="unread-dot"></view>
      </view>
      <text class="local-tip">已读状态保存在当前设备，会议状态变化会生成新提醒</text>
    </view>
  </view>
</template>

<script>
import { loadNotifications, markNotificationRead, markAllNotificationsRead } from '@/utils/notifications.js'

export default {
  data() {
    return { loading: true, items: [] }
  },
  computed: {
    unread() { return this.items.filter(item => !item.read).length }
  },
  onShow() { this.load() },
  onPullDownRefresh() { this.load().finally(() => uni.stopPullDownRefresh()) },
  methods: {
    async load() {
      this.loading = true
      try {
        this.items = await loadNotifications()
      } finally {
        this.loading = false
      }
    },
    open(item) {
      markNotificationRead(item.id)
      item.read = true
      const url = item.type === 'meeting'
        ? '/pages/meeting/room?id=' + item.targetId
        : '/pages/mine/tasks'
      uni.navigateTo({ url })
    },
    readAll() {
      markAllNotificationsRead(this.items)
      this.items.forEach(item => { item.read = true })
    },
    formatTime(value) {
      if (!value) return '时间待定'
      const date = new Date(String(value).replace(' ', 'T'))
      if (Number.isNaN(date.getTime())) return String(value)
      const now = new Date()
      const hm = `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
      return date.toDateString() === now.toDateString()
        ? `今天 ${hm}`
        : `${date.getMonth() + 1}月${date.getDate()}日 ${hm}`
    }
  }
}
</script>

<style scoped>
.notice-head { display: flex; align-items: center; justify-content: space-between; padding: 26rpx 36rpx 8rpx; }
.read-all { color: #00a86e; font-size: 26rpx; padding: 10rpx 0 10rpx 20rpx; }
.notice-card { display: flex; align-items: flex-start; position: relative; padding: 28rpx 30rpx; }
.notice-card.unread { border-color: #d8ebe3; background: #fbfffd; }
.notice-icon { width: 76rpx; height: 76rpx; border-radius: 22rpx; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-right: 22rpx; }
.notice-icon.meeting { background: #eef2fa; }
.notice-icon.task { background: #fdf3e7; }
.notice-body { flex: 1; min-width: 0; }
.notice-title { font-size: 30rpx; font-weight: 600; color: #191919; }
.notice-time { color: #a0a6af; font-size: 21rpx; margin-left: 12rpx; flex-shrink: 0; }
.notice-content { display: block; color: #4e5969; font-size: 27rpx; line-height: 1.55; margin-top: 10rpx; }
.deadline { display: block; margin-top: 8rpx; }
.unread-dot { width: 14rpx; height: 14rpx; border-radius: 50%; background: #fa5151; position: absolute; top: 26rpx; right: 16rpx; }
.local-tip { display: block; text-align: center; color: #a0a6af; font-size: 22rpx; padding: 18rpx 40rpx 36rpx; line-height: 1.6; }
</style>

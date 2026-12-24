import { request } from '@/utils/request.js'

function userKey() {
  const user = uni.getStorageSync('userInfo') || {}
  return String(user.id || user.userId || user.username || 'guest')
}

function readKey() {
  return `mobile_notice_read_${userKey()}`
}

function getReadIds() {
  try {
    const value = uni.getStorageSync(readKey())
    return new Set(Array.isArray(value) ? value : [])
  } catch (e) {
    return new Set()
  }
}

function saveReadIds(ids) {
  uni.setStorageSync(readKey(), Array.from(ids))
}

function timeValue(value) {
  if (!value) return 0
  const time = new Date(String(value).replace(' ', 'T')).getTime()
  return Number.isNaN(time) ? 0 : time
}

function listValue(result) {
  return result.status === 'fulfilled' && Array.isArray(result.value) ? result.value : []
}

/** 从现有会议和任务接口生成通知；已读状态只保存在当前设备、当前账号下。 */
export async function loadNotifications() {
  const [taskResult, hostResult, memberResult] = await Promise.allSettled([
    request({ url: '/api/mobile/task/list' }),
    request({ url: '/api/mobile/meeting/list?tab=host' }),
    request({ url: '/api/mobile/meeting/list?tab=member' })
  ])
  const readIds = getReadIds()
  const meetings = []
  const seen = new Set()
  for (const item of [...listValue(hostResult), ...listValue(memberResult)]) {
    const meeting = item && item.meeting
    if (meeting && !seen.has(meeting.id)) {
      seen.add(meeting.id)
      meetings.push(meeting)
    }
  }
  const meetingItems = meetings.map(meeting => {
    const status = Number(meeting.status || 0)
    return {
      id: `meeting:${meeting.id}:${status}`,
      type: 'meeting',
      targetId: meeting.id,
      title: status === 1 ? '会议进行中' : '会议待开始',
      content: `${meeting.title || '未命名会议'}${meeting.subject ? ' · ' + meeting.subject : ''}`,
      time: meeting.createTime || meeting.startTime,
      read: readIds.has(`meeting:${meeting.id}:${status}`)
    }
  })
  const taskItems = listValue(taskResult).filter(item => item && item.task).map(({ task }) => {
    const status = Number(task.status || 0)
    const id = `task:${task.id}:${status}`
    return {
      id,
      type: 'task',
      targetId: task.id,
      title: status === 2 ? '任务已完成' : '会后任务提醒',
      content: task.title || '未命名任务',
      time: task.createTime || task.deadline,
      deadline: task.deadline,
      read: readIds.has(id)
    }
  })
  return [...meetingItems, ...taskItems].sort((a, b) => timeValue(b.time) - timeValue(a.time))
}

export function markNotificationRead(id) {
  const ids = getReadIds()
  ids.add(id)
  saveReadIds(ids)
}

export function markAllNotificationsRead(items) {
  const ids = getReadIds()
  items.forEach(item => ids.add(item.id))
  saveReadIds(ids)
}

export async function getUnreadCount() {
  const items = await loadNotifications()
  return items.filter(item => !item.read).length
}

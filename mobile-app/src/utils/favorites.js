function userKey() {
  const user = uni.getStorageSync('userInfo') || {}
  return String(user.id || user.userId || user.username || 'guest')
}

function storageKey() {
  return `mobile_favorites_${userKey()}`
}

/** 收藏题目快照仅保存在当前设备，不上传服务器，也不新增数据库表。 */
export function listFavorites() {
  try {
    const value = uni.getStorageSync(storageKey())
    return Array.isArray(value) ? value : []
  } catch (e) {
    return []
  }
}

function saveFavorites(items) {
  uni.setStorageSync(storageKey(), items)
}

export function favoriteKey(type, id) {
  return `${type}:${id}`
}

export function isFavorite(type, id) {
  const key = favoriteKey(type, id)
  return listFavorites().some(item => item.key === key)
}

export function toggleFavorite(type, question) {
  const items = listFavorites()
  const key = favoriteKey(type, question.id)
  const index = items.findIndex(item => item.key === key)
  if (index >= 0) {
    items.splice(index, 1)
    saveFavorites(items)
    return false
  }
  items.unshift({
    key,
    type,
    sourceId: question.id,
    content: question.content || '',
    conceptName: question.conceptName || '',
    subject: question.subject || '',
    wrongReason: question.wrongReason || '',
    difficulty: question.difficulty || '',
    savedAt: new Date().toISOString()
  })
  saveFavorites(items)
  return true
}

export function removeFavorite(key) {
  saveFavorites(listFavorites().filter(item => item.key !== key))
}

export function clearFavorites() {
  saveFavorites([])
}

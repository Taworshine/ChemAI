export function displayQuestionContent(value) {
  if (!value) return ''
  if (typeof value === 'object') return value.title || value.content || value.material || ''
  try {
    const parsed = JSON.parse(value)
    if (parsed && typeof parsed === 'object') {
      return parsed.title || parsed.content || parsed.material || value
    }
  } catch (e) {
    // 普通练习的题干不是 JSON，直接展示原文。
  }
  return value
}

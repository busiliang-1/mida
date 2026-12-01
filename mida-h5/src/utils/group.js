/** 建群相关的小规则，抽出来便于单测，也避免页面里散落 magic number。 */
export const GROUP_NAME_MIN = 2
export const GROUP_NAME_MAX = 20
export const GROUP_MEMBER_MAX = 200

/**
 * 默认群名：前三位搭子昵称拼接，超过三人补"等"，最后按 20 字截断。
 * QQ 建群也是自动起名，用户不改也能直接建，不会卡在"必填"上。
 */
export function suggestGroupName(names = []) {
  const list = (names || []).map((name) => String(name || '').trim()).filter(Boolean)
  if (!list.length) return ''
  const head = list.slice(0, 3).join('、')
  return `${head}${list.length > 3 ? '等' : ''}的群`.slice(0, GROUP_NAME_MAX)
}

/** 群名校验：去空格后 2-20 字，和后端 ImSessionServiceImpl.normalizeGroupName 保持一致 */
export function validateGroupName(raw) {
  const value = String(raw || '').trim()
  if (value.length < GROUP_NAME_MIN || value.length > GROUP_NAME_MAX) {
    return { ok: false, value, message: `群名需为 ${GROUP_NAME_MIN}-${GROUP_NAME_MAX} 个字` }
  }
  return { ok: true, value, message: '' }
}

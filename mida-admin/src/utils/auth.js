const TOKEN_KEY = 'mida_admin_token'
const PROFILE_KEY = 'mida_admin_profile'
const PERM_KEY = 'mida_admin_perms'

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function setToken(token) {
  localStorage.setItem(TOKEN_KEY, token)
}

export function getProfile() {
  try {
    return JSON.parse(localStorage.getItem(PROFILE_KEY) || 'null')
  } catch {
    return null
  }
}

export function setProfile(profile) {
  localStorage.setItem(PROFILE_KEY, JSON.stringify(profile || {}))
}

/** 权限标识列表，登录时从 get-permission-info 拿到，用来决定侧边栏显示哪些模块 */
export function getPermissions() {
  try {
    return JSON.parse(localStorage.getItem(PERM_KEY) || '[]')
  } catch {
    return []
  }
}

export function setPermissions(list) {
  localStorage.setItem(PERM_KEY, JSON.stringify(Array.isArray(list) ? list : []))
}

export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(PROFILE_KEY)
  localStorage.removeItem(PERM_KEY)
}

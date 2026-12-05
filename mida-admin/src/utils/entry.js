// 用户端和管理端共用一个登录页：后台不建自己的登录界面，未登录一律送到这里。
// 登录成功后带 token 回到 /auth-callback，再落到工作台。
const USER_LOGIN = import.meta.env.VITE_USER_LOGIN || 'http://127.0.0.1:5173/#/login'

/** 统一登录页地址，带 admin=1 让页面直接展开管理端表单 */
export function buildUserLoginUrl(redirect) {
  const target = redirect && String(redirect).startsWith('/') ? redirect : '/dashboard'
  const sep = USER_LOGIN.includes('?') ? '&' : '?'
  return `${USER_LOGIN}${sep}admin=1&redirect=${encodeURIComponent(target)}`
}

/** @param {string} [redirect] 登录成功后要回到的管理端路径，默认工作台 */
export function goUserLogin(redirect) {
  window.location.replace(buildUserLoginUrl(redirect))
}

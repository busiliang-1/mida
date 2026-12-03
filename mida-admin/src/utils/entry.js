// 管理端不再自建登录页：一律跳到用户端登录页，登录成功后再回跳这里
const USER_LOGIN = import.meta.env.VITE_USER_LOGIN || 'http://127.0.0.1:5174/#/login'

/** @param {string} [redirect] 登录成功后要回到的管理端路径，默认当前地址 */
export function goUserLogin(redirect) {
  const back =
    redirect || `${window.location.origin}${window.location.pathname}${window.location.search}`
  window.location.replace(`${USER_LOGIN}?admin=1&redirect=${encodeURIComponent(back)}`)
}

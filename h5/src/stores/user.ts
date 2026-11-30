// 用户状态（单一数据源：认证等级/会员状态在多个入口保持一致）
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getMyProfile } from '@/api/modules/user'
import { getToken } from '@/api/request'
import type { UserProfile } from '@/api/types'

export const useUserStore = defineStore('user', () => {
  const profile = ref<UserProfile | null>(null)
  const loading = ref(false)
  /**
   * 是否已经真正请求过一次。
   * 作用：无 token / 已 401 时不再每次导航都重复打接口；登录成功后由 resetProfile() 复位。
   */
  const attempted = ref(false)
  /** 并发去重：同一时刻只发一次资料请求 */
  let inflight: Promise<UserProfile | null> | null = null

  const authLevel = () => profile.value?.authLevel ?? 0
  const isL2 = () => authLevel() >= 2
  const isL3 = () => authLevel() >= 3
  const memberStatus = () => profile.value?.memberStatus ?? 0

  async function loadProfile(force = false): Promise<UserProfile | null> {
    if (profile.value && !force) return profile.value
    // 未登录不请求，避免无意义 401（登录后调 resetProfile 即可正常拉取）
    if (!getToken()) return null
    loading.value = true
    attempted.value = true
    try {
      profile.value = await getMyProfile()
      return profile.value
    } catch {
      return null
    } finally {
      loading.value = false
    }
  }

  /**
   * 幂等预热：页面在判断认证等级（L2/L3）前调用，保证 profile 已就绪。
   * - 已有资料直接返回；无 token 直接返回 null；
   * - 已尝试过（失败过）不再重复请求，避免每个页面都白等一次超时。
   */
  async function ensureProfile(): Promise<UserProfile | null> {
    if (profile.value) return profile.value
    if (!getToken()) return null
    // 已有请求在途：直接复用（attempted 此时已为 true，故必须先判 inflight）
    if (inflight) return inflight
    if (attempted.value) return null
    inflight = loadProfile(true).finally(() => {
      inflight = null
    })
    return inflight
  }

  /** 登录 / 退出后调用：清空资料与「已尝试」标记，下次 ensureProfile 重新拉取 */
  function resetProfile(): void {
    profile.value = null
    attempted.value = false
    inflight = null
  }

  return {
    profile,
    loading,
    authLevel,
    isL2,
    isL3,
    memberStatus,
    loadProfile,
    ensureProfile,
    resetProfile,
  }
})

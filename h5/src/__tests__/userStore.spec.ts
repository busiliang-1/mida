import { describe, it, expect, beforeEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useUserStore } from '@/stores/user'
import { getMyProfile } from '@/api/modules/user'
import { getToken } from '@/api/request'
import type { UserProfile } from '@/api/types'

vi.mock('@/api/request', () => ({
  getToken: vi.fn(() => 'token-for-test'),
}))

vi.mock('@/api/modules/user', () => ({
  getMyProfile: vi.fn(async () => ({ userId: '9', nickname: 'L3 同学', authLevel: 3 })),
}))

describe('用户认证等级门槛（卖二手需 L3）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.mocked(getMyProfile).mockClear()
    vi.mocked(getToken).mockReturnValue('token-for-test')
  })

  function seed(authLevel: number) {
    const store = useUserStore()
    store.profile = { userId: '1', nickname: 't', authLevel } as UserProfile
    return store
  }

  it('L2 不能挂售（isL3=false）', () => {
    expect(seed(2).isL3()).toBe(false)
  })

  it('L3 可挂售（isL3=true）', () => {
    expect(seed(3).isL3()).toBe(true)
  })

  it('L1 未实名（isL2=false），不能买二手', () => {
    expect(seed(1).isL2()).toBe(false)
  })

  it('L2 可买二手（isL2=true）', () => {
    expect(seed(2).isL2()).toBe(true)
  })

  // 回归：冷启动时页面只读 isL3() 而不预热 profile，会把 L3 用户误判成 L0
  it('ensureProfile 先拉资料再判等级：L3 用户可挂售', async () => {
    const store = useUserStore()
    expect(store.isL3()).toBe(false) // 未预热时确实是「不知道」，等于 L0

    await store.ensureProfile()

    expect(vi.mocked(getMyProfile)).toHaveBeenCalledTimes(1)
    expect(store.profile?.authLevel).toBe(3)
    expect(store.isL3()).toBe(true)
  })

  it('ensureProfile 并发调用只打一次接口', async () => {
    const store = useUserStore()
    const [a, b] = await Promise.all([store.ensureProfile(), store.ensureProfile()])
    expect(vi.mocked(getMyProfile)).toHaveBeenCalledTimes(1)
    expect(a?.userId).toBe('9')
    expect(b?.userId).toBe('9')
  })

  it('无 token 时不请求资料，也不误判为已尝试', async () => {
    vi.mocked(getToken).mockReturnValue(null)
    const store = useUserStore()

    expect(await store.ensureProfile()).toBeNull()
    expect(vi.mocked(getMyProfile)).not.toHaveBeenCalled()

    // 登录后再预热仍能正常拉取
    vi.mocked(getToken).mockReturnValue('token-after-login')
    const profile = await store.ensureProfile()
    expect(vi.mocked(getMyProfile)).toHaveBeenCalledTimes(1)
    expect(profile?.authLevel).toBe(3)
  })

  it('resetProfile 后可重新拉取（登录/换账号场景）', async () => {
    const store = useUserStore()
    await store.ensureProfile()
    store.resetProfile()
    expect(store.profile).toBeNull()

    await store.ensureProfile()
    expect(vi.mocked(getMyProfile)).toHaveBeenCalledTimes(2)
  })
})

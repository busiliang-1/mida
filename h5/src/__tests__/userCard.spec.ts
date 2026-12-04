import { describe, it, expect } from 'vitest'
import { getUserCard } from '@/api/modules/user'

describe('getUserCard 空 ID 防护（测试端 P1-1）', () => {
  it('空 ID 直接拒绝，不发 /users//card', async () => {
    await expect(getUserCard('')).rejects.toMatchObject({ code: 1001 })
    await expect(getUserCard('   ')).rejects.toMatchObject({ code: 1001 })
  })
})

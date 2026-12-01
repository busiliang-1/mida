import { describe, expect, it } from 'vitest'
import { GROUP_MEMBER_MAX, GROUP_NAME_MAX, suggestGroupName, validateGroupName } from '@/utils/group'

describe('group name suggestion', () => {
  it('joins up to three nicknames', () => {
    expect(suggestGroupName(['林一', '周舟'])).toBe('林一、周舟的群')
    expect(suggestGroupName(['林一', '周舟', '阿甘'])).toBe('林一、周舟、阿甘的群')
  })

  it('appends 等 when more than three people are picked', () => {
    expect(suggestGroupName(['林一', '周舟', '阿甘', '小北'])).toBe('林一、周舟、阿甘等的群')
  })

  it('ignores blank names and caps the length at 20 chars', () => {
    expect(suggestGroupName([])).toBe('')
    expect(suggestGroupName(['', '  '])).toBe('')
    const long = suggestGroupName(['一二三四五六七八九十', '一二三四五六七八九十'])
    expect(long.length).toBeLessThanOrEqual(GROUP_NAME_MAX)
  })
})

describe('group name validation', () => {
  it('trims input and accepts 2-20 chars', () => {
    expect(validateGroupName(' 周五火锅 ')).toEqual({ ok: true, value: '周五火锅', message: '' })
    expect(validateGroupName('群').ok).toBe(false)
    expect(validateGroupName('').ok).toBe(false)
  })

  it('rejects names longer than 20 chars', () => {
    const result = validateGroupName('群'.repeat(21))
    expect(result.ok).toBe(false)
    expect(result.message).toContain('2-20')
  })

  it('keeps the group cap aligned with the backend limit', () => {
    expect(GROUP_MEMBER_MAX).toBe(200)
  })
})

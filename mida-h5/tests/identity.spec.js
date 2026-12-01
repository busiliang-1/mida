import { describe, expect, it } from 'vitest'
import { isValidIdCard, isValidRealName, maskIdCard, maskRealName } from '../src/utils/identity'

describe('identity 校验', () => {
  it('只接受 2-10 个汉字', () => {
    expect(isValidRealName('张三')).toBe(true)
    expect(isValidRealName('欧阳娜娜')).toBe(true)
    expect(isValidRealName(' 张三 ')).toBe(true)
    expect(isValidRealName('张')).toBe(false)
    expect(isValidRealName('张'.repeat(11))).toBe(false)
  })

  it('拒绝字母数字混排的姓名', () => {
    expect(isValidRealName('张三abc')).toBe(false)
    expect(isValidRealName('张三123')).toBe(false)
    expect(isValidRealName('Tom')).toBe(false)
    expect(isValidRealName('')).toBe(false)
  })

  it('身份证 18 位，允许末位 X', () => {
    expect(isValidIdCard('513401199901011234')).toBe(true)
    expect(isValidIdCard('51340119990101123X')).toBe(true)
    expect(isValidIdCard('51340119990101123x')).toBe(true)
    expect(isValidIdCard('51340119990101123')).toBe(false)
    expect(isValidIdCard('5134011999010112345')).toBe(false)
  })
})

describe('identity 脱敏', () => {
  it('姓名保留首字', () => {
    expect(maskRealName('张三')).toBe('张*')
    expect(maskRealName('欧阳娜娜')).toBe('欧***')
    expect(maskRealName('')).toBe('')
  })

  it('证件号保留前 6 后 4', () => {
    expect(maskIdCard('513401199901011234')).toBe('513401********1234')
    expect(maskIdCard('51340119990101123x')).toBe('513401********123X')
  })
})

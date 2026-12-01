import { describe, expect, it } from 'vitest'
import { applyKey, displayChar } from '../src/utils/payKeys'

const digit = (label) => ({ label })

describe('支付密码键盘', () => {
  it('逐位追加数字', () => {
    expect(applyKey('', digit('1'))).toEqual({ value: '1', submitted: false })
    expect(applyKey('12345', digit('6'))).toEqual({ value: '123456', submitted: true })
  })

  it('输满 6 位后不再接受输入', () => {
    expect(applyKey('123456', digit('7'))).toEqual({ value: '123456', submitted: false })
  })

  it('退格删除最后一位', () => {
    expect(applyKey('123', { fn: 'backspace' })).toEqual({ value: '12', submitted: false })
    expect(applyKey('', { fn: 'backspace' })).toEqual({ value: '', submitted: false })
  })

  it('空白键不产生输入', () => {
    expect(applyKey('12', { label: '' })).toEqual({ value: '12', submitted: false })
  })
})

describe('密文回显', () => {
  it('默认显示圆点，开启后才显示明文', () => {
    expect(displayChar('8', false)).toBe('•')
    expect(displayChar('8', true)).toBe('8')
    expect(displayChar('', true)).toBe('')
  })
})

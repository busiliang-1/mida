import { describe, expect, it } from 'vitest'
import { fullTimeText, isEpochValue, shortTimeText } from '@/utils/time'

describe('time formatting', () => {
  it('detects jackson epoch millis but not ids or short numbers', () => {
    expect(isEpochValue(1796082545000)).toBe(true)
    expect(isEpochValue('1796082545000')).toBe(true)
    expect(isEpochValue('2026-12-01 10:23:00')).toBe(false)
    expect(isEpochValue(3001)).toBe(false)
    expect(isEpochValue(null)).toBe(false)
  })

  it('renders list time as MM-DD HH:mm', () => {
    const ms = new Date(2026, 11, 1, 13, 50).getTime()
    expect(shortTimeText(ms)).toBe('12-01 13:50')
    expect(shortTimeText('2026-12-01 13:50:22')).toBe('12-01 13:50')
    expect(shortTimeText('')).toBe('')
  })

  it('renders detail time as yyyy-MM-dd HH:mm', () => {
    const ms = new Date(2026, 11, 1, 7, 49).getTime()
    expect(fullTimeText(ms)).toBe('2026-12-01 07:49')
    expect(fullTimeText('2026-12-01T07:49:12')).toBe('2026-12-01 07:49')
    expect(fullTimeText(null)).toBe('')
  })
})

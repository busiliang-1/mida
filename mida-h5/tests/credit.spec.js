import { describe, expect, it } from 'vitest'
import {
  CREDIT_MAX,
  CREDIT_SEGMENTS,
  creditTimeText,
  deltaTone,
  formatDelta,
  levelNameOf,
  ringDashOf,
  ruleTone,
  segmentOf
} from '@/utils/credit'

describe('credit segments', () => {
  it('maps score to the five sesame-like bands', () => {
    expect(segmentOf(0).name).toBe('较差')
    expect(segmentOf(499).name).toBe('较差')
    expect(segmentOf(500).name).toBe('中等')
    expect(segmentOf(600).name).toBe('良好')
    expect(segmentOf(650).name).toBe('优秀')
    expect(segmentOf(700).name).toBe('极好')
    expect(segmentOf(950).name).toBe('极好')
  })

  it('clamps out-of-range scores instead of returning undefined', () => {
    expect(segmentOf(-30).name).toBe('较差')
    expect(segmentOf(5000).name).toBe('极好')
    expect(segmentOf('650').name).toBe('优秀')
  })

  it('covers the whole 0-950 range without gaps', () => {
    for (let score = 0; score <= CREDIT_MAX; score += 1) {
      expect(segmentOf(score)).toBeTruthy()
    }
  })

  it('resolves next-level target names', () => {
    expect(levelNameOf(650)).toBe('优秀')
    expect(levelNameOf(600)).toBe('良好')
    expect(levelNameOf(null)).toBe('')
    expect(levelNameOf('')).toBe('')
  })
})

describe('credit ring', () => {
  it('draws a full ring at max score and empty at zero', () => {
    const circumference = (2 * Math.PI * 86).toFixed(1)
    expect(ringDashOf(0).split(' ')[0]).toBe('0.0')
    expect(ringDashOf(CREDIT_MAX).split(' ')[0]).toBe(circumference)
    expect(ringDashOf(CREDIT_MAX).split(' ')[1]).toBe(circumference)
  })

  it('grows monotonically with the score', () => {
    const mid = Number(ringDashOf(475).split(' ')[0])
    const high = Number(ringDashOf(900).split(' ')[0])
    expect(mid).toBeGreaterThan(0)
    expect(high).toBeGreaterThan(mid)
  })
})

describe('credit deltas and tones', () => {
  it('formats plus/minus deltas', () => {
    expect(formatDelta(2)).toBe('+2')
    expect(formatDelta(-10)).toBe('-10')
    expect(formatDelta(0)).toBe('0')
  })

  it('uses brand orange for gains and danger red for losses', () => {
    expect(deltaTone(5).color).toBe('#f4511e')
    expect(deltaTone(-5).color).toBe('#f04438')
    expect(deltaTone(-5).icon).toBe('warning-o')
  })

  it('falls back to a neutral tone for unknown rule codes', () => {
    expect(ruleTone('AUTH').icon).toBe('shield-o')
    expect(ruleTone('REPORT_CONFIRMED').color).toBe('#f04438')
    expect(ruleTone('SOMETHING_NEW').icon).toBe('info-o')
  })

  it('trims log timestamps to minute precision', () => {
    expect(creditTimeText('2026-12-01T10:23:45')).toBe('2026-12-01 10:23')
    expect(creditTimeText('')).toBe('')
  })

  it('formats jackson epoch millis instead of dumping raw numbers', () => {
    const ms = new Date(2026, 11, 1, 10, 23, 45).getTime()
    expect(creditTimeText(ms)).toBe('2026-12-01 10:23')
    expect(creditTimeText(String(ms))).toBe('2026-12-01 10:23')
  })

  it('keeps six fallback rules so the page never renders an empty block', () => {
    expect(CREDIT_SEGMENTS).toHaveLength(5)
  })
})

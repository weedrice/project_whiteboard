import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import SeasonalLogoDecoration from '../SeasonalLogoDecoration.vue'

describe('SeasonalLogoDecoration', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date', 'setTimeout', 'clearTimeout'] })
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  // Expected data-season values on [particles, accessory].
  const standard = [null, null] as const
  const newYear = ['new-year', null] as const
  const spring = ['spring', 'spring'] as const
  const summer = ['summer', 'summer'] as const
  const halloween = ['halloween', 'halloween'] as const
  const snow = ['winter', null] as const
  const christmas = ['winter', 'winter'] as const

  it.each([
    ['2026-01-31', newYear, standard],
    ['2026-02-28', standard, spring],
    ['2026-03-31', spring, spring],
    ['2026-04-30', spring, standard],
    ['2026-05-31', standard, standard],
    ['2026-06-30', standard, summer],
    ['2026-07-31', summer, summer],
    ['2026-08-31', summer, standard],
    ['2026-09-30', standard, standard],
    ['2026-10-30', standard, halloween],
    ['2026-10-31', halloween, standard],
    ['2026-11-30', standard, snow],
    ['2026-12-20', snow, christmas],
    ['2026-12-27', christmas, snow],
    ['2026-12-31', snow, newYear],
    ['2027-12-19', snow, christmas],
    ['2027-12-26', christmas, snow],
    ['2028-12-24', snow, christmas],
    ['2028-12-31', christmas, newYear],
    ['2033-12-18', snow, christmas],
    ['2033-12-25', christmas, snow],
  ] as const)('updates at Korean midnight after %s without reloading', async (day, before, after) => {
    vi.setSystemTime(new Date(`${day}T23:59:59+09:00`))
    const wrapper = mount(SeasonalLogoDecoration)
    const expectSeason = ([particles, accessory]: readonly (string | null)[]) => {
      const seasons = (selector: string) => wrapper.findAll(selector).map(layer => layer.attributes('data-season'))
      expect(seasons('.logo-particles')).toEqual(particles ? [particles] : [])
      expect(seasons('.logo-accessory')).toEqual(accessory ? [accessory] : [])
    }
    try {
      expectSeason(before)
      await vi.advanceTimersByTimeAsync(1000)
      expectSeason(after)
    } finally {
      wrapper.unmount()
    }
  })

  it('switches from winter to New Year after a suspended tab wakes up', async () => {
    vi.setSystemTime(new Date('2027-12-25T00:00:00+09:00'))
    const wrapper = mount(SeasonalLogoDecoration)
    try {
      expect(wrapper.get('.logo-accessory').attributes('data-season')).toBe('winter')
      vi.setSystemTime(new Date('2028-01-01T00:01:00+09:00'))
      window.dispatchEvent(new Event('pageshow'))
      await nextTick()
      expect(wrapper.find('.logo-accessory').exists()).toBe(false)
      expect(wrapper.get('.logo-particles').attributes('data-season')).toBe('new-year')
    } finally {
      wrapper.unmount()
    }
  })
})

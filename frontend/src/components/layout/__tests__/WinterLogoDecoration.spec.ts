import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import WinterLogoDecoration from '../WinterLogoDecoration.vue'

describe('WinterLogoDecoration', () => {
  afterEach(() => {
    vi.useRealTimers()
  })

  it.each([
    ['2026-11-30T14:59:59Z', false],
    ['2026-12-31T14:59:59Z', true],
  ] as const)('updates at Korean midnight from %s without reloading', async (time, initiallyVisible) => {
    vi.useFakeTimers({ toFake: ['Date', 'setTimeout', 'clearTimeout'] })
    vi.setSystemTime(new Date(time))
    const wrapper = mount(WinterLogoDecoration)
    try {
      expect(wrapper.find('.winter-hat').exists()).toBe(initiallyVisible)
      await vi.advanceTimersByTimeAsync(1000)
      expect(wrapper.find('.winter-hat').exists()).toBe(!initiallyVisible)
      expect(wrapper.find('.winter-snow').exists()).toBe(!initiallyVisible)
    } finally {
      wrapper.unmount()
    }
  })

  it('restores the standard logo after sleeping through New Year', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setTimeout', 'clearTimeout'] })
    vi.setSystemTime(new Date('2027-12-25T00:00:00+09:00'))
    const wrapper = mount(WinterLogoDecoration)
    try {
      expect(wrapper.find('.winter-hat').exists()).toBe(true)
      vi.setSystemTime(new Date('2028-01-01T00:01:00+09:00'))
      window.dispatchEvent(new Event('pageshow'))
      await nextTick()
      expect(wrapper.find('.winter-hat').exists()).toBe(false)
      expect(wrapper.find('.winter-snow').exists()).toBe(false)
    } finally {
      wrapper.unmount()
    }
  })
})

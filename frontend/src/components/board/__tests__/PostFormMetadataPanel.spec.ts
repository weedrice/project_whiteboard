import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import PostFormMetadataPanel from '../PostFormMetadataPanel.vue'

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }))

describe('PostFormMetadataPanel', () => {
  it('distinguishes a series name from an enabled privacy option', () => {
    const wrapper = mount(PostFormMetadataPanel, {
      props: {
        categories: [], categoryId: '', seriesId: '3', seriesOptions: [{ seriesId: 3, title: '비밀글' }],
        newSeriesTitle: '', isCreatingSeries: false,
        isNotice: false, isSpoiler: false, isSecret: false,
      },
    })
    expect(wrapper.get('.nv-compose-settings-summary').text()).toBe('board.writePost.series · 비밀글')
  })

  it('creates a series only after composition finishes', async () => {
    const wrapper = mount(PostFormMetadataPanel, {
      props: {
        categories: [], seriesOptions: [], categoryId: '', seriesId: '',
        newSeriesTitle: '한글 시리즈', isCreatingSeries: false,
        isNotice: false, isSpoiler: false, isSecret: false,
      },
      global: { mocks: { $t: (key: string) => key } },
    })
    await wrapper.get('.nv-compose-settings-toggle').trigger('click')
    const input = wrapper.get('#new-series')
    for (const ime of [{ isComposing: true }, { keyCode: 229 }]) {
      const event = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true, ...ime })
      input.element.dispatchEvent(event)
      expect(event.defaultPrevented).toBe(false)
    }
    expect(wrapper.emitted('create-series')).toBeUndefined()
    const enter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })
    input.element.dispatchEvent(enter)
    expect(enter.defaultPrevented).toBe(true)
    expect(wrapper.emitted('create-series')).toHaveLength(1)
    wrapper.unmount()
  })
})

import { mount, RouterLinkStub } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { BoardListItem } from '@/types'
import HomeBoardStrip from '../HomeBoardStrip.vue'

const board: BoardListItem = {
  boardId: 1,
  boardUrl: 'language_study',
  boardName: '언어공부',
  iconUrl: '/icons/language.png',
  postCount: 1234,
  subscriberCount: 12,
  sortOrder: 1,
  isSubscribed: false,
  isActive: true,
  isPublic: true,
  subscriptionAccessible: true,
}

function mountStrip(boards: BoardListItem[]) {
  return mount(HomeBoardStrip, {
    props: { boards, isLoading: false, isError: false },
    global: { stubs: { RouterLink: RouterLinkStub } },
  })
}

describe('HomeBoardStrip', () => {
  it('keeps a single directory link and shows the space name and post count next to a decorative icon', () => {
    const wrapper = mountStrip([board])
    expect(wrapper.findAllComponents(RouterLinkStub).map(link => link.props('to')))
      .toEqual(['/boards/', '/board/language_study/'])
    const item = wrapper.get('li')
    expect(item.get('img').attributes('src')).toBe(board.iconUrl)
    expect(item.get('img').attributes('alt')).toBe('')
    expect(item.text()).toContain('언어공부')
    expect(item.text()).toContain('게시글 1,234')
  })

  it('falls back to initials for broken or missing icons and tries an updated icon', async () => {
    const wrapper = mountStrip([board])
    await wrapper.get('img').trigger('error')
    expect(wrapper.find('img').exists()).toBe(false)
    expect(wrapper.get('li [aria-hidden="true"]').text()).toBe('언')

    await wrapper.setProps({ boards: [{ ...board, iconUrl: '/icons/new.png' }] })
    expect(wrapper.get('img').attributes('src')).toBe('/icons/new.png')

    await wrapper.setProps({ boards: [{ ...board, iconUrl: undefined, boardName: '📰 news', postCount: 0 }] })
    expect(wrapper.find('img').exists()).toBe(false)
    expect(wrapper.get('li [aria-hidden="true"]').text()).toBe('N')
    expect(wrapper.get('li').text()).toContain('게시글 0')
  })

  it('announces loading once and distinguishes unavailable and empty spaces', async () => {
    const wrapper = mountStrip([])
    expect(wrapper.text()).toContain('아직 공개된 스페이스가 없습니다.')
    await wrapper.setProps({ isLoading: true })
    expect(wrapper.get('[role="status"]').text()).toBe('주목할 스페이스를 불러오는 중입니다.')
    await wrapper.setProps({ isLoading: false, isError: true })
    expect(wrapper.text()).toContain('스페이스 정보를 잠시 불러올 수 없습니다.')
  })
})

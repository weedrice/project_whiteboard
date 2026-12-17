import { mount, RouterLinkStub } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { FeedPost } from '@/types'
import HomeActivityList from '../HomeActivityList.vue'

describe('HomeActivityList', () => {
  it('links the five newest titles in order and keeps their metadata together', () => {
    const posts = Array.from({ length: 6 }, (_, index) => ({
      postId: 6 - index,
      boardUrl: 'free',
      boardName: 'Free',
      title: `A longer title ${index}`,
      authorName: 'Author',
      createdAt: '2026-01-01T10:00:00',
      commentCount: index,
    } as FeedPost))
    const wrapper = mount(HomeActivityList, {
      props: { posts },
      global: { stubs: { RouterLink: RouterLinkStub } },
    })

    const links = wrapper.findAllComponents(RouterLinkStub)
    expect(links).toHaveLength(5)
    expect(links[0].props('to')).toBe('/board/free/post/6/')
    expect(links[0].text()).toContain('A longer title 0')
    expect(links[0].get('time').attributes('datetime')).toBe(posts[0].createdAt)
    expect(links[0].find('svg').exists()).toBe(false)
    expect(links[1].get('svg').attributes('aria-hidden')).toBe('true')
    expect(links[4].props('to')).toBe('/board/free/post/2/')
  })
})

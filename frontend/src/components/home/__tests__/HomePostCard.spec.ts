import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import HomePostCard from '../HomePostCard.vue'
import type { FeedPost } from '@/types'

const push = vi.fn()

vi.mock('vue-router', async (importOriginal) => ({
  ...await importOriginal<typeof import('vue-router')>(),
  useRouter: () => ({
    push,
  }),
}))

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key: string) => key,
  }),
}))

vi.mock('@/utils/date', () => ({
  formatTimeAgo: () => '방금 전',
}))

const makePost = (overrides: Partial<FeedPost> = {}): FeedPost => ({
  postId: 101,
  boardUrl: 'free',
  boardName: '자유스페이스',
  authorName: '작성자',
  author: {
    userId: 1,
    displayName: '작성자',
    authorType: 'USER',
  },
  title: '오늘의 큐레이션',
  summary: '요약',
  contentsExcerpt: '<h2>소제목</h2><p><strong>강조</strong> 문단</p><ul><li>목록</li></ul>',
  viewCount: 10,
  likeCount: 2,
  commentCount: 1,
  isNotice: false,
  isNsfw: false,
  isSpoiler: false,
  liked: false,
  scrapped: false,
  subscribed: false,
  createdAt: '2026-05-19T10:00:00',
  ...overrides,
})

describe('HomePostCard', () => {
  beforeEach(() => {
    push.mockClear()
  })

  it('keeps the whole-card link flush with every card edge', () => {
    const styles = readFileSync(resolve(process.cwd(), 'src/styles/home-feed.css'), 'utf8')
    const hitAreaRule = styles.match(/\.nv-home-card\s*>\s*\.nv-home-card-hit-area\s*\{([^}]*)\}/)?.[1]

    expect(hitAreaRule).toContain('inset: 0')
    expect(hitAreaRule).toContain('margin-block: 0')
  })

  it('renders formatted excerpt HTML and uses the no-media featured line limit', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
        variant: 'featured',
      },
    })

    const body = wrapper.get('.nv-home-card-body')
    const content = body.get('.nv-home-curation-body')

    expect(wrapper.get('.nv-home-card').classes()).toContain('nv-elevated-surface')
    expect(content.classes()).toContain('nv-rich-content')
    expect(content.classes()).toContain('prose')
    expect(body.classes()).toContain('nv-home-card-body-featured-no-media')
    expect(body.html()).toContain('<h2>소제목</h2>')
    expect(body.html()).toContain('<strong>강조</strong>')
    expect(body.find('ul').exists()).toBe(true)
    expect(body.find('li').text()).toBe('목록')
  })

  it('keeps a blinded summary and thumbnail out of the preview', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({ isBlinded: true, thumbnailUrl: '/api/v1/files/1' }),
        variant: 'featured',
      },
    })
    expect(wrapper.find('.nv-home-media').exists()).toBe(false)
    expect(wrapper.find('.nv-home-card-body').exists()).toBe(false)
  })

  it('uses the tighter featured line limit when media is present', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'featured',
      },
    })

    expect(wrapper.get('.nv-home-card-body').classes()).toContain('nv-home-card-body-featured-with-media')
  })

  it('omits media previews when they are disabled', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'compact',
        showMediaPreview: false,
      },
    })

    expect(wrapper.find('.nv-home-media').exists()).toBe(false)
    expect(wrapper.find('img[src="/api/v1/files/1"]').exists()).toBe(false)
    expect(wrapper.get('.nv-home-card-body').classes()).toContain('nv-home-card-body-no-media')
  })

  it('omits the body while preserving the post title when body rendering is disabled', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
        variant: 'compact',
        showBody: false,
      },
    })

    expect(wrapper.get('.nv-home-card-title').text()).toBe('오늘의 큐레이션')
    expect(wrapper.find('.nv-home-card-body').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('강조 문단')
    expect(wrapper.text()).not.toContain('요약')
  })

  it('can omit the author in related-post contexts', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
        variant: 'compact',
        showBody: false,
        showAuthor: false,
      },
    })

    expect(wrapper.get('.nv-home-card-title').text()).toBe('오늘의 큐레이션')
    expect(wrapper.text()).not.toContain('작성자')
  })

  it('keeps grid cards on the lightweight feed preview renderer', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
        variant: 'grid',
      },
    })

    const body = wrapper.get('.nv-home-card-body')
    const content = body.get('.prose-feed')

    expect(content.classes()).toContain('prose-feed')
    expect(body.classes()).not.toContain('nv-rich-content')
    expect(body.classes()).not.toContain('prose')
  })

  it('lays out trending media beside a whole-card post link', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'trending',
      },
    })

    const card = wrapper.get('.nv-home-card')
    const hitArea = wrapper.get('.nv-home-card-hit-area')
    const boardLink = wrapper.get('.nv-home-card-board-link')
    const metaValues = wrapper.get('.nv-home-card-meta').findAll('span').map(span => span.text())

    expect(card.classes()).toContain('nv-home-card-trending')
    expect(card.classes()).toContain('nv-home-card-has-media')
    expect(card.classes()).toContain('nv-home-card-clickable')
    expect(hitArea.attributes('href')).toBe('/board/free/post/101/')
    expect(boardLink.attributes('href')).toBe('/board/free/')
    expect(wrapper.get('.nv-home-card-image-link').element.tagName).toBe('DIV')
    expect(wrapper.get('.nv-home-media img').classes()).toEqual(expect.arrayContaining(['h-full', 'w-full', 'object-contain']))
    expect(wrapper.get('.nv-home-card-content').text()).toContain('오늘의 큐레이션')
    expect(wrapper.get('.nv-home-card-content').text()).toContain('강조 문단')
    expect(metaValues).toEqual(['2', '10'])
    expect(wrapper.text()).not.toContain('작성자')

    await hitArea.trigger('click')

    expect(push).toHaveBeenCalledWith('/board/free/post/101/')
  })

  it('splits personal feed navigation between the board identity and the post card', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'personal',
      },
    })

    const card = wrapper.get('.nv-home-card')
    const hitArea = wrapper.get('.nv-home-card-hit-area')
    const boardLink = wrapper.get('.nv-home-card-board-link')
    const image = wrapper.get('.nv-home-card-image-link')
    const footer = wrapper.get('.nv-home-card-personal-footer')

    expect(card.classes()).toEqual(expect.arrayContaining([
      'nv-home-card-personal',
      'nv-home-card-has-media',
      'nv-home-card-clickable',
    ]))
    expect(hitArea.attributes('href')).toBe('/board/free/post/101/')
    expect(boardLink.attributes('href')).toBe('/board/free/')
    expect(image.element.tagName).toBe('DIV')
    expect(image.get('img').classes()).toEqual(expect.arrayContaining(['h-full', 'w-full', 'object-cover']))
    expect(wrapper.get('.nv-home-card-meta').text()).toBe('방금 전')
    expect(footer.text()).toContain('작성자')
    expect(footer.text()).toContain('2')
    expect(footer.text()).toContain('1')
    expect(wrapper.text()).not.toContain('10')

    await boardLink.trigger('click')
    await hitArea.trigger('click')

    expect(push).toHaveBeenNthCalledWith(1, '/board/free/')
    expect(push).toHaveBeenNthCalledWith(2, '/board/free/post/101/')
  })

  it.each([
    'article',
    '.nv-home-card-title-link',
    '.nv-home-card-body strong',
    '.nv-home-card-image-link img',
    '.nv-home-card-personal-footer',
  ])('opens a personal feed post when %s receives the click directly', async (selector) => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({ firstMediaType: 'image', firstMediaUrl: '/api/v1/files/1' }),
        variant: 'personal',
      },
    })

    await wrapper.get(selector).trigger('click')

    expect(push).toHaveBeenCalledExactlyOnceWith('/board/free/post/101/')
  })

  it('keeps personal feed video controls separate from post navigation', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({ firstMediaType: 'video', firstMediaUrl: 'https://www.youtube.com/watch?v=video-id' }),
        variant: 'personal',
      },
    })

    await wrapper.get('button').trigger('click')
    expect(wrapper.find('iframe').exists()).toBe(true)
    expect(push).not.toHaveBeenCalled()
  })

  it('does not hijack modified clicks in personal feed content', async () => {
    const wrapper = mount(HomePostCard, {
      props: { post: makePost(), variant: 'personal' },
    })
    await wrapper.get('article').trigger('click', { ctrlKey: true })
    await wrapper.get('.nv-home-card-body').trigger('click', { metaKey: true })
    await wrapper.get('.nv-home-card-board-link').trigger('click', { ctrlKey: true })
    expect(push).not.toHaveBeenCalled()
  })

  it('renders blockquote HTML when the featured post has no media', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          contentsExcerpt: '<blockquote><p>quoted text</p></blockquote>',
          firstMediaType: undefined,
          firstMediaUrl: undefined,
          thumbnailUrl: undefined,
        }),
        variant: 'featured',
      },
    })

    const body = wrapper.get('.nv-home-card-body')
    const content = body.get('.nv-home-curation-body')

    expect(body.classes()).toContain('nv-home-card-body-featured-no-media')
    expect(content.classes()).toContain('nv-rich-content')
    expect(body.find('blockquote').exists()).toBe(true)
    expect(body.find('blockquote p').text()).toBe('quoted text')
  })

  it('renders summary through the sanitized HTML path when an excerpt is not available', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          contentsExcerpt: undefined,
          summary: '<p><em>fallback</em> text</p><script>alert("xss")</script>',
        }),
        variant: 'featured',
      },
    })

    const body = wrapper.get('.nv-home-card-body')
    const content = body.get('.nv-home-curation-body')

    expect(content.classes()).toContain('nv-rich-content')
    expect(content.classes()).toContain('prose')
    expect(body.find('em').text()).toBe('fallback')
    expect(body.html()).not.toContain('<script>')
  })

  it('defers video iframe rendering until the preview is requested', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'video',
          firstMediaUrl: 'https://www.youtube.com/watch?v=video-id',
        }),
        variant: 'featured',
      },
    })

    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.find('.nv-home-card-interactive').exists()).toBe(true)

    await wrapper.get('button[aria-label="home.card.videoPreview"]').trigger('click')

    const iframe = wrapper.get('iframe')
    expect(iframe.attributes('src')).toBe('https://www.youtube-nocookie.com/embed/video-id')
    expect(iframe.attributes('sandbox')).toBe('allow-scripts allow-same-origin allow-presentation')
    expect(iframe.attributes('allow')).toBe('encrypted-media; picture-in-picture')
    expect(iframe.attributes('loading')).toBe('lazy')
    expect(iframe.attributes('referrerpolicy')).toBe('strict-origin-when-cross-origin')
    expect(iframe.attributes('allow')).not.toContain('clipboard-write')
    expect(iframe.attributes('allow')).not.toContain('autoplay')
    expect(push).not.toHaveBeenCalled()
  })

  it('uses a real title link and keeps the article out of link semantics', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
      },
    })

    const article = wrapper.get('article')
    const titleLink = wrapper.get('.nv-home-card-title-link')

    expect(article.attributes('role')).toBeUndefined()
    expect(article.attributes('tabindex')).toBeUndefined()
    expect(titleLink.attributes('href')).toBe('/board/free/post/101/')

    await article.trigger('click')
    expect(push).not.toHaveBeenCalled()

    await titleLink.trigger('click')

    expect(push).toHaveBeenCalledWith('/board/free/post/101/')
  })

  it('moves featured author, time, and likes into the card header', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost(),
        variant: 'featured',
      },
    })

    const header = wrapper.get('.nv-home-card-top')
    const meta = header.get('.nv-home-card-meta')

    expect(meta.text()).toContain('작성자')
    expect(meta.text()).toContain('방금 전')
    expect(meta.text()).toContain('2')
    expect(wrapper.text().match(/작성자/g)).toHaveLength(1)
  })

  it('uses one native link across the entire featured card', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'featured',
      },
    })

    const card = wrapper.get('.nv-home-card')
    const hitArea = wrapper.get('.nv-home-card-hit-area')
    const image = wrapper.get('.nv-home-card-image-link')
    const title = wrapper.get('.nv-home-card-title-link')
    const body = wrapper.get('.nv-home-card-body')

    expect(card.classes()).toContain('nv-home-card-clickable')
    expect(hitArea.attributes('href')).toBe('/board/free/post/101/')
    expect(hitArea.attributes('aria-label')).toBe('오늘의 큐레이션')
    expect(image.element.tagName).toBe('DIV')
    expect(title.element.tagName).toBe('SPAN')
    expect(body.element.tagName).toBe('DIV')

    await hitArea.trigger('click')

    expect(push).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith('/board/free/post/101/')
  })

  it('preserves the browser default for modified link clicks', () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'featured',
      },
    })

    const hitArea = wrapper.get('.nv-home-card-hit-area')
    let wasDefaultPreventedByComponent = true
    hitArea.element.addEventListener('click', (event) => {
      wasDefaultPreventedByComponent = event.defaultPrevented
      event.preventDefault()
    }, { once: true })
    const modifiedClick = new MouseEvent('click', {
      bubbles: true,
      cancelable: true,
      ctrlKey: true,
    })

    hitArea.element.dispatchEvent(modifiedClick)

    expect(wasDefaultPreventedByComponent).toBe(false)
    expect(push).not.toHaveBeenCalled()
  })

  it('keeps the featured card link clickable when spoiler content is blurred', async () => {
    const wrapper = mount(HomePostCard, {
      props: {
        post: makePost({
          isSpoiler: true,
          firstMediaType: 'image',
          firstMediaUrl: '/api/v1/files/1',
        }),
        variant: 'featured',
      },
    })

    const media = wrapper.get('.nv-home-media')
    const hitArea = wrapper.get('.nv-home-card-hit-area')
    const body = wrapper.get('.nv-home-card-body')

    expect(media.classes()).toContain('blur-[10px]')
    expect(media.classes()).not.toContain('pointer-events-none')
    expect(body.classes()).toContain('blur-[8px]')
    expect(body.classes()).not.toContain('pointer-events-none')

    await hitArea.trigger('click')

    expect(push).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith('/board/free/post/101/')
  })
})

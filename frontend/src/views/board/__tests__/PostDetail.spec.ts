import { defineComponent, ref, shallowRef } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import PostDetail from '../PostDetail.vue'
import {
  resetNotificationStreamConnectionForTest,
  setNotificationStreamConnection,
} from '@/features/notifications/stream/notificationStreamConnectionEvents'

const {
  route,
  router,
  authState,
  postValue,
  deleteMutate,
  likeMutate,
  unlikeMutate,
  scrapMutate,
  unscrapMutate,
  reportMutate,
  blindPostMutateAsync,
  unblindPostMutateAsync,
  toastAdd,
  invalidateQueries,
  subscribeCommentTopic,
  unsubscribeCommentTopic,
  recycleNotificationStreamConnection,
} = vi.hoisted(() => ({
  route: {
    params: { postId: '15' },
    query: { page: '2' } as Record<string, string>,
    name: 'post-detail',
    path: '/board/free/post/15',
    hash: '',
    fullPath: '/board/free/post/15?page=2'
  },
  router: {
    push: vi.fn(),
    replace: vi.fn(),
    back: vi.fn()
  },
  authState: {
    isAuthenticated: true,
    isAdmin: false,
    sessionGeneration: 0,
    user: {
      userId: 7
    }
  },
  postValue: {
    postId: 15,
    title: '테스트 글',
    contents: '<h2>첫 섹션</h2><p>본문</p><h3>세부 항목</h3>',
    viewCount: 12,
    likeCount: 4,
    commentCount: 2,
    isNotice: false,
    isNsfw: false,
    isSpoiler: false,
    author: {
      userId: 7,
      displayName: '작성자',
      authorType: 'USER'
    },
    board: {
      boardId: 1,
      boardName: '자유스페이스',
      boardUrl: 'free',
      isAdmin: false
    },
    tags: ['vue'],
    liked: false,
    scrapped: false,
    seriesNavigation: null as null | {
      series: {
        seriesId: number
        title: string
        currentIndex?: number
        totalCount?: number
      }
      previousPost?: unknown
      nextPost?: unknown
    },
    boardListPage: undefined as number | undefined,
    createdAt: '2026-04-22T10:00:00',
    modifiedAt: '2026-04-22T10:00:00'
  },
  deleteMutate: vi.fn(),
  likeMutate: vi.fn(),
  unlikeMutate: vi.fn(),
  scrapMutate: vi.fn(),
  unscrapMutate: vi.fn(),
  reportMutate: vi.fn(),
  blindPostMutateAsync: vi.fn(async () => undefined),
  unblindPostMutateAsync: vi.fn(async () => undefined),
  toastAdd: vi.fn(),
  invalidateQueries: vi.fn(),
  subscribeCommentTopic: vi.fn(),
  unsubscribeCommentTopic: vi.fn(),
  recycleNotificationStreamConnection: vi.fn(),
}))

vi.mock('@/features/notifications/stream/notificationStreamController', () => ({
  recycleNotificationStreamConnection,
}))

vi.mock('@/api/notification', () => ({
  notificationApi: {
    subscribeCommentTopic,
    unsubscribeCommentTopic,
  },
}))

vi.mock('@tanstack/vue-query', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@tanstack/vue-query')>()
  return {
    ...actual,
    useQueryClient: () => ({ invalidateQueries }),
  }
})

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => router
  }
})

vi.mock('vue-i18n', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-i18n')>()
  return {
    ...actual,
    useI18n: () => ({
      t: (key: string) => key
    })
  }
})

vi.mock('@unhead/vue', () => ({
  useHead: vi.fn()
}))

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => authState
}))

vi.mock('@/stores/toast', () => ({
  useToastStore: () => ({
    addToast: toastAdd
  })
}))

vi.mock('@/composables/useConfirm', () => ({
  useConfirm: () => ({
    confirm: vi.fn(async () => true)
  })
}))

vi.mock('@/features/board/posts/queries/usePost', () => ({
  usePost: () => ({
    usePostDetail: () => ({
      data: ref(postValue),
      isLoading: ref(false),
      error: postQueryError
    }),
    useRelatedPosts: () => ({
      data: ref([]),
      isLoading: ref(false)
    }),
    useDeletePost: () => ({ mutateAsync: deleteMutate }),
    useLikePost: () => ({ mutateAsync: likeMutate }),
    useUnlikePost: () => ({ mutateAsync: unlikeMutate }),
    useScrapPost: () => ({ mutateAsync: scrapMutate }),
    useUnscrapPost: () => ({ mutateAsync: unscrapMutate }),
    useReportPost: () => ({ mutateAsync: reportMutate }),
    useBlindPostByManager: () => ({
      mutateAsync: blindPostMutateAsync
    }),
    useUnblindPostByManager: () => ({
      mutateAsync: unblindPostMutateAsync
    }),
    usePostVersions: () => ({
      data: ref([]),
      isLoading: ref(false),
      isError: ref(false),
      refetch: vi.fn()
    })
  })
}))

vi.mock('@/utils/logger', () => ({
  default: {
    error: vi.fn()
  }
}))

vi.mock('@/utils/sanitize', () => ({
  asSanitizedHtml: (html: string) => html,
  sanitizeQuillHtml: (html: string) => html
}))

vi.mock('@/utils/date', () => ({
  formatDate: () => '2026-04-22'
}))

vi.mock('@/utils/keyboard', async (importOriginal) => ({
    ...await importOriginal<typeof import('@/utils/keyboard')>(),
  isInputFocused: () => false
}))


const postQueryError = shallowRef<unknown>(null)

const PostTagsStub = defineComponent({
  name: 'PostTags',
  props: {
    modelValue: {
      type: Array,
      default: () => []
    }
  },
  emits: ['tag-click'],
  template: '<button type="button" data-testid="tag" @click="$emit(\'tag-click\', modelValue[0])">#{{ modelValue[0] }}</button>'
})

describe('PostDetail', () => {
  beforeEach(() => {
    postQueryError.value = null
    resetNotificationStreamConnectionForTest()
    subscribeCommentTopic.mockReset().mockResolvedValue(undefined)
    unsubscribeCommentTopic.mockReset().mockResolvedValue(undefined)
    recycleNotificationStreamConnection.mockReset()
    route.params.postId = '15'
    route.hash = ''
    router.push.mockReset()
    router.replace.mockReset()
    router.back.mockReset()
    toastAdd.mockReset()
    invalidateQueries.mockReset()
    route.query = { page: '2' }
    route.fullPath = '/board/free/post/15?page=2'
    authState.isAuthenticated = true
    authState.isAdmin = false
    authState.user = { userId: 7 }

    postValue.postId = 15
    postValue.title = '테스트 글'
    postValue.contents = '<h2>첫 섹션</h2><p>본문</p><h3>세부 항목</h3>'
    postValue.viewCount = 12
    postValue.likeCount = 4
    postValue.commentCount = 2
    postValue.isSpoiler = false
    postValue.author = {
      userId: 7,
      displayName: '작성자',
      authorType: 'USER'
    }
    postValue.board = {
      boardId: 1,
      boardName: '자유스페이스',
      boardUrl: 'free',
      isAdmin: false
    }
    postValue.tags = ['vue']
    postValue.liked = false
    postValue.scrapped = false
    postValue.seriesNavigation = null
    postValue.boardListPage = undefined
    postValue.createdAt = '2026-04-22T10:00:00'
    postValue.modifiedAt = '2026-04-22T10:00:00'

    vi.stubGlobal('navigator', {
      clipboard: {
        writeText: vi.fn().mockResolvedValue(undefined)
      },
      share: vi.fn().mockResolvedValue(undefined)
    })
  })

  it.each([403, 404])('hides cached post, comments, and open history after HTTP %s access denial', async (status) => {
    const wrapper = mount(PostDetail, {
      global: {
        mocks: { $t: (key: string) => key },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostDetailHeader: true,
          PostDetailArticleContent: true,
          PostDetailQuickActions: true,
          PostVersionHistoryModal: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true,
        },
      },
    })
    await flushPromises()
    wrapper.findComponent({ name: 'PostDetailHeader' }).vm.$emit('show-history')
    await flushPromises()
    expect(wrapper.findComponent({ name: 'PostVersionHistoryModal' }).props('isOpen')).toBe(true)
    expect(wrapper.findComponent({ name: 'CommentList' }).exists()).toBe(true)

    // Vue Query retains the prior successful payload on background refetch failure.
    postQueryError.value = { isAxiosError: true, response: { status }, message: 'access denied' }
    await flushPromises()

    expect(postValue.title).toBe('테스트 글')
    expect(wrapper.findComponent({ name: 'PostDetailArticleContent' }).exists()).toBe(false)
    expect(wrapper.findComponent({ name: 'CommentList' }).exists()).toBe(false)
    expect(wrapper.findComponent({ name: 'PostDetailQuickActions' }).props('visible')).toBe(false)
    expect(wrapper.findComponent({ name: 'PostVersionHistoryModal' }).props('isOpen')).toBe(false)
    expect(wrapper.findComponent({ name: 'ReportModal' }).props('targetText')).not.toContain(postValue.title)
    expect(wrapper.text()).toContain('board.postDetail.restricted')
    wrapper.unmount()
  })

  it('keeps copy in the header and only shows quick actions after the header scrolls away', async () => {
    Object.defineProperty(window, 'innerWidth', {
      configurable: true,
      value: 1440
    })

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.vm.$nextTick()
    await wrapper.vm.$nextTick()

    const copy = wrapper.get('.nv-post-header [aria-label="layout.shortcuts.copyUrl"]')
    expect(copy.text()).toBe('')
    expect(wrapper.text()).not.toContain('/board/free/post/15')
    expect(wrapper.find('.nv-post-mobile-actions').exists()).toBe(false)
    const header = wrapper.getComponent({ name: 'PostDetailHeader' })
    header.vm.$emit('visibility-change', false)
    await wrapper.vm.$nextTick()
    const quickActions = wrapper.get('.nv-post-mobile-actions')
    expect(wrapper.find('.nv-post-board-actions').exists()).toBe(false)
    expect(quickActions.attributes('role')).toBe('navigation')
    expect(quickActions.attributes('aria-label')).toBe('board.postDetail.quickActions')
    await copy.trigger('click')

    expect(navigator.clipboard.writeText).toHaveBeenCalledWith(expect.stringMatching(/\/board\/free\/post\/15\/$/))
    expect(wrapper.text()).not.toContain('board.postDetail.reactions')
    expect(quickActions.text()).toContain('board.postDetail.comments')
    expect(quickActions.text()).toContain('board.postDetail.toList')
    expect(quickActions.text()).toContain('board.postDetail.scrollTop')
    header.vm.$emit('visibility-change', true)
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.nv-post-mobile-actions').exists()).toBe(false)
    expect(wrapper.findAll('.nv-post-action-btn-circle')).toHaveLength(3)
    const likeButton = wrapper.get('.nv-post-action-btn-circle[aria-label^="common.likes "]')
    expect(likeButton.attributes('aria-label')).toBe(`common.likes ${likeButton.text()}`)
    expect(wrapper.find('.nv-post-action-btn-circle[aria-label="board.postDetail.bookmark"]').exists()).toBe(true)
    expect(wrapper.find('.nv-post-action-btn-circle[aria-label="common.share"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('board.postDetail.tableOfContents')
  })

  it('renders editor html inside the rich content surface', async () => {
    postValue.contents = '<h2>제목 블록</h2><blockquote><p>인용문</p></blockquote><pre><code>const value = 1</code></pre>'

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    const content = wrapper.get('.nv-rich-content')

    expect(content.classes()).toContain('prose')
    expect(content.find('h2').text()).toBe('제목 블록')
    expect(content.find('blockquote p').text()).toBe('인용문')
    expect(content.find('pre code').text()).toBe('const value = 1')
  })

  it('shows a readable fallback when URL copy fails', async () => {
    vi.stubGlobal('navigator', {
      clipboard: {
        writeText: vi.fn().mockRejectedValue(new Error('copy failed'))
      },
      share: vi.fn().mockResolvedValue(undefined)
    })

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.get('.nv-post-copy-btn').trigger('click')

    await vi.waitFor(() => {
      expect(toastAdd).toHaveBeenCalledWith('common.messages.processFailed', 'error')
    })
  })

  it('navigates back to the board route from the list action even when the list is already mounted', async () => {
    const mountedList = document.createElement('section')
    mountedList.id = 'board-post-list'
    document.body.appendChild(mountedList)

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.get('.nv-post-back-btn').trigger('click')

    expect(router.push).toHaveBeenCalledWith({
      path: '/board/free/',
      query: {
        page: '2'
      }
    })

    wrapper.unmount()
    mountedList.remove()
  })

  it('shows author actions directly in the header instead of the overflow menu', async () => {
    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    expect(wrapper.find('.nv-post-header [aria-label="common.share"]').exists()).toBe(false)
    expect(wrapper.find('[aria-label="board.postDetail.moreActions"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('common.edit')
    expect(wrapper.text()).toContain('common.delete')
  })

  it('shows compact series metadata near the title', async () => {
    postValue.seriesNavigation = {
      series: {
        seriesId: 3,
        title: 'Series title',
        currentIndex: 3,
        totalCount: 7
      }
    }

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    expect(wrapper.text()).toContain('board.postDetail.seriesMeta')
  })

  it('uses the original board route after a delete succeeds', async () => {
    let finishDelete!: () => void
    deleteMutate.mockImplementationOnce(() => new Promise<void>((resolve) => { finishDelete = resolve }))
    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.get('[aria-label="common.delete"]').trigger('click')

    await vi.waitFor(() => {
      expect(deleteMutate).toHaveBeenCalled()
    })

    postValue.board.boardUrl = 'changed'
    finishDelete()
    await flushPromises()

    expect(router.push).toHaveBeenCalledWith({
      path: '/board/free/',
      query: {
        page: '2'
      }
    })
  })

  it('places the report action to the right of the share button for non-author users', async () => {
    authState.user = { userId: 99 }

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    const labels = wrapper
      .find('.nv-post-reaction-row')
      .findAll('button')
      .map((button) => button.attributes('aria-label'))

    expect(labels).toEqual([
      `common.likes ${postValue.likeCount}`,
      'board.postDetail.bookmark',
      'common.share',
      'common.report'
    ])
  })

  it('focuses the comment composer from the quick action without rendering a duplicate CTA', async () => {
    vi.useFakeTimers()

    const composerStub = {
      name: 'CommentList',
      template: '<div><div id="comment-composer"><textarea></textarea></div></div>'
    }

    const wrapper = mount(PostDetail, {
      attachTo: document.body,
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: composerStub,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.vm.$nextTick()

    const composer = document.getElementById('comment-composer') as HTMLDivElement
    const textarea = composer.querySelector('textarea') as HTMLTextAreaElement
    const scrollSpy = vi.fn()
    const focusSpy = vi.fn()

    composer.scrollIntoView = scrollSpy
    textarea.focus = focusSpy

    wrapper.getComponent({ name: 'PostDetailHeader' }).vm.$emit('visibility-change', false)
    await wrapper.vm.$nextTick()
    const commentButton = wrapper.findAll('button').find(
      (button) => button.attributes('aria-label') === 'board.postDetail.comments'
    )
    expect(commentButton?.exists()).toBe(true)
    expect(wrapper.find('.nv-post-mobile-comment-cta').exists()).toBe(false)

    await commentButton?.trigger('click')
    vi.runOnlyPendingTimers()

    expect(scrollSpy).toHaveBeenCalled()
    expect(focusSpy).toHaveBeenCalled()

    wrapper.unmount()
    vi.useRealTimers()
  })

  it('does not render the removed floating reaction bars', async () => {
    Object.defineProperty(window, 'innerWidth', {
      configurable: true,
      value: 1280
    })
    Object.defineProperty(window, 'scrollY', {
      configurable: true,
      value: 360
    })

    const wrapper = mount(PostDetail, {
      attachTo: document.body,
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    window.dispatchEvent(new Event('scroll'))
    await wrapper.vm.$nextTick()

    expect(wrapper.find('.nv-post-desktop-bar').exists()).toBe(false)
    expect(wrapper.find('.nv-post-mobile-bar').exists()).toBe(false)
  })

  it('keeps a direct post URL stable and applies the API page only on return to the board', async () => {
    route.query = {}
    route.fullPath = '/board/free/post/15'
    postValue.boardListPage = 3

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await flushPromises()
    expect(router.replace).not.toHaveBeenCalled()
    await wrapper.get('.nv-post-back-btn').trigger('click')
    expect(router.push).toHaveBeenCalledWith({ path: '/board/free/', query: { page: '4' } })
    wrapper.unmount()
  })

  it('ignores malformed hash values while mounting the post detail', async () => {
    route.hash = '#%'

    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.vm.$nextTick()

    expect(wrapper.find('.nv-rich-content').exists()).toBe(true)
  })

  it('handles tag search navigation in the parent view', async () => {
    route.query = { page: '2', categoryId: '3' }
    const wrapper = mount(PostDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: PostTagsStub,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true
        }
      }
    })

    await wrapper.get('[data-testid="tag"]').trigger('click')

    expect(router.push).toHaveBeenCalledWith({
      path: '/tag/vue'
    })
  })

  it('binds comment topics to the latest SSE connection when connect responses overlap', async () => {
    let resolveFirstSubscribe!: () => void
    subscribeCommentTopic
      .mockReturnValueOnce(new Promise<void>((resolve) => { resolveFirstSubscribe = resolve }))
      .mockResolvedValueOnce(undefined)
    const wrapper = mount(PostDetail, {
      global: {
        mocks: { $t: (key: string) => key },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true,
        },
      },
    })

    setNotificationStreamConnection({ connectionId: 'connection-old', sessionGeneration: 0 })
    await vi.waitFor(() => expect(subscribeCommentTopic).toHaveBeenCalledWith(
      '15',
      'connection-old',
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    ))
    setNotificationStreamConnection({ connectionId: 'connection-new', sessionGeneration: 0 })
    await vi.waitFor(() => expect(subscribeCommentTopic).toHaveBeenCalledWith(
      '15',
      'connection-new',
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    ))

    resolveFirstSubscribe()
    await Promise.resolve()
    wrapper.unmount()
    await Promise.resolve()

    expect(unsubscribeCommentTopic).toHaveBeenCalledWith(
      '15',
      'connection-new',
      expect.objectContaining({ skipGlobalErrorHandler: true }),
    )
    expect(unsubscribeCommentTopic).not.toHaveBeenCalledWith(
      '15',
      'connection-old',
      expect.anything(),
    )
  })

  it('recycles the stream when an uncertain topic registration may have reached the server', async () => {
    subscribeCommentTopic.mockRejectedValueOnce(new Error('connection lost after request dispatch'))
    const wrapper = mount(PostDetail, {
      global: {
        mocks: { $t: (key: string) => key },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true,
        },
      },
    })

    setNotificationStreamConnection({ connectionId: 'connection-current', sessionGeneration: 0 })
    await vi.waitFor(() => expect(recycleNotificationStreamConnection).toHaveBeenCalledTimes(1))
    wrapper.unmount()
  })

  it('recycles the stream when active topic cleanup fails during unmount', async () => {
    unsubscribeCommentTopic.mockRejectedValueOnce(new Error('cleanup failed'))
    const wrapper = mount(PostDetail, {
      global: {
        mocks: { $t: (key: string) => key },
        stubs: {
          RouterLink: RouterLinkStub,
          CommentList: true,
          PostTags: true,
          UserMenu: true,
          BaseModal: true,
          ReportModal: true,
        },
      },
    })

    setNotificationStreamConnection({ connectionId: 'connection-current', sessionGeneration: 0 })
    await vi.waitFor(() => expect(subscribeCommentTopic).toHaveBeenCalled())
    wrapper.unmount()
    await vi.waitFor(() => expect(recycleNotificationStreamConnection).toHaveBeenCalledTimes(1))
  })
})

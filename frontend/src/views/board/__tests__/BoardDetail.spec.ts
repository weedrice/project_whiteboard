import { defineComponent, h, nextTick, ref } from 'vue'
import { mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import BoardDetail from '../BoardDetail.vue'

const {
  route,
  router,
  addRecentBoard,
  confirmMock,
  subscribeMutate,
  boardPayload,
  postsPayload,
  infinitePostsPayload,
  noticesPayload,
  boardState,
  useBoardPostsCalls,
  useInfiniteBoardPostsCalls,
  fetchNextPage,
  isMobilePostList
} = vi.hoisted(() => ({
  route: {
    params: {
      boardUrl: 'free'
    },
    query: {} as Record<string, string>,
    name: 'board-detail',
    path: '/board/free'
  },
  router: {
    replace: vi.fn(),
    push: vi.fn()
  },
  addRecentBoard: vi.fn(),
  confirmMock: vi.fn(),
  subscribeMutate: vi.fn(),
  boardPayload: {
    boardId: 1,
    boardName: 'Free Board',
    boardUrl: 'free',
    description: 'Open discussion board',
    iconUrl: '',
    sortOrder: 1,
    subscriberCount: 12,
    adminDisplayName: 'Admin',
    adminUserId: 44,
    isSubscribed: false,
    isActive: true,
    isPublic: true,
    subscriptionAccessible: true,
    allowNsfw: false,
    isAdmin: true,
    categories: [
      { categoryId: 1, name: '\uC77C\uBC18', sortOrder: 1, isActive: true, minWriteRole: 'USER' },
      { categoryId: 2, name: 'QnA', sortOrder: 2, isActive: true, minWriteRole: 'USER' }
    ],
    latestPosts: [],
    agentUseYn: false
  },
  postsPayload: {
    content: [] as Array<Record<string, unknown>>,
    totalElements: 0,
    totalPages: 0
  },
  infinitePostsPayload: {
    pages: [] as Array<Record<string, unknown>>
  },
  noticesPayload: [] as Array<Record<string, unknown>>,
  boardState: {
    value: null as null | Record<string, unknown>
  },
  useBoardPostsCalls: [] as unknown[][],
  useInfiniteBoardPostsCalls: [] as unknown[][],
  fetchNextPage: vi.fn(),
  isMobilePostList: {
    value: false
  }
}))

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
  useAuthStore: () => ({
    isAuthenticated: true,
    user: {
      role: 'USER'
    }
  })
}))

vi.mock('@/features/board/recent/useRecentBoards', () => ({
  useRecentBoards: () => ({
    addRecentBoard
  })
}))

vi.mock('@/composables/useConfirm', () => ({
  useConfirm: () => ({
    confirm: confirmMock
  })
}))

vi.mock('@/features/board/useBoard', () => ({
  useBoard: () => ({
    useBoardDetail: () => ({
      data: ref(boardState.value),
      isLoading: ref(false),
      error: ref(null)
    }),
    useBoardPosts: (...args: unknown[]) => {
      useBoardPostsCalls.push(args)
      return {
        data: ref(postsPayload),
        isLoading: ref(false),
        isFetching: ref(false),
        error: ref(null)
      }
    },
    useInfiniteBoardPosts: (...args: unknown[]) => {
      useInfiniteBoardPostsCalls.push(args)
      return {
        data: ref(infinitePostsPayload),
        isLoading: ref(false),
        isFetching: ref(false),
        isFetchingNextPage: ref(false),
        hasNextPage: ref(true),
        fetchNextPage,
        error: ref(null)
      }
    },
    useBoardNotices: () => ({
      data: ref(noticesPayload),
      isLoading: ref(false),
      error: ref(null)
    }),
    useSubscribeBoard: () => ({
      mutate: subscribeMutate,
      isPending: ref(false)
    })
  })
}))

vi.mock('@/composables/useMediaQuery', () => ({
  useMobileViewport: () => isMobilePostList
}))

vi.mock('@/utils/image', () => ({
  getOptimizedBoardIconUrl: (url: string) => url,
  handleImageError: vi.fn()
}))

vi.mock('@/utils/keyboard', async (importOriginal) => ({
  ...await importOriginal<typeof import('@/utils/keyboard')>(),
  isInputFocused: () => false
}))

vi.mock('@/utils/errorHandler', () => ({
  isRestrictedResourceError: () => false
}))

describe('BoardDetail', () => {
  beforeEach(() => {
    route.params.boardUrl = 'free'
    delete (route.params as Record<string, string | undefined>).postId
    route.query = {}
    route.name = 'board-detail'
    route.path = '/board/free'
    postsPayload.content = []
    postsPayload.totalElements = 0
    postsPayload.totalPages = 0
    infinitePostsPayload.pages = []
    noticesPayload.length = 0
    boardState.value = boardPayload
    useBoardPostsCalls.length = 0
    useInfiniteBoardPostsCalls.length = 0
    fetchNextPage.mockReset()
    isMobilePostList.value = false
    router.replace.mockReset()
    router.push.mockReset()
    addRecentBoard.mockReset()
    confirmMock.mockReset()
    confirmMock.mockResolvedValue(true)
    subscribeMutate.mockReset()
  })

  it.each([true, false])('places one search and write row on the correct side of the list (mobile=%s)', async (mobile) => {
    isMobilePostList.value = mobile
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: { $t: (key: string) => key },
        stubs: {
          RouterLink: RouterLinkStub, RouterView: true, PostList: true,
          Pagination: true, UserMenu: true, BaseSkeleton: true,
        },
      },
    })
    const search = wrapper.get('#board-search-input')
    const list = wrapper.get('post-list-stub')
    expect(wrapper.findAll('#board-search-input')).toHaveLength(1)
    const direction = mobile ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING
    expect(search.element.compareDocumentPosition(list.element) & direction).toBeTruthy()
    const write = wrapper.get('.nv-board-search-write-btn')
    expect(wrapper.findAll('.nv-board-search-write-btn')).toHaveLength(1)
    expect(write.element.compareDocumentPosition(list.element) & direction).toBeTruthy()
    const sort = wrapper.find('.nv-board-search-row select:not(#board-search-type)')
    expect(sort.exists()).toBe(mobile)
    expect(wrapper.findAll('.nv-board-density-control')).toHaveLength(1)
    const toolbar = wrapper.get(mobile ? '.nv-board-search-row' : '.nv-board-toolbar-sticky')
    const density = toolbar.get('.nv-board-density-control')
    await density.findAll('button')[1].trigger('click')
    expect(list.attributes('density')).toBe('compact')
    await density.findAll('button')[0].trigger('click')
    expect(list.attributes('density')).toBe('default')
    if (mobile) await sort.setValue('likeCount,desc')
    expect(list.attributes('currentsort')).toBe(mobile ? 'likeCount,desc' : 'createdAt,desc')
    await search.setValue('needle')
    await search.trigger('keyup.enter')
    await nextTick()
    expect(router.replace).toHaveBeenCalledWith(expect.objectContaining({
      query: expect.objectContaining({ q: 'needle' }),
    }))
    wrapper.unmount()
  })

  it('shows all, concept, and real category filters in the toolbar', () => {
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    expect(wrapper.text()).toContain('QnA')
    expect(wrapper.text()).toContain('board.detail.filter.all')
    expect(wrapper.text()).toContain('board.detail.filter.concept')
    expect(wrapper.text()).not.toContain('Post Index')
    expect(wrapper.text()).not.toContain('\uC77C\uBC18')
    expect(wrapper.html()).toContain('nv-board-header-panel')
    expect(wrapper.html()).toContain('nv-board-toolbar-sticky')
    expect(wrapper.get('.nv-board-filter-rail').attributes('role')).toBe('group')
    expect(wrapper.get('.nv-board-filter-rail').attributes('aria-label')).toBe('board.detail.filterLabel')

    const allButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.all')
    expect(allButton?.attributes('aria-pressed')).toBe('true')
  })

  it('enables posts query from route boardUrl before board detail data resolves', () => {
    boardState.value = null

    mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const enabled = useBoardPostsCalls[0]?.[3] as { value: boolean } | undefined
    expect(enabled?.value).toBe(true)
  })

  it('uses mobile infinite post loading without rendering pagination', async () => {
    isMobilePostList.value = true
    postsPayload.totalPages = 4
    infinitePostsPayload.pages = [
      {
        content: [
          {
            postId: 501,
            boardUrl: 'free',
            title: 'Mobile post',
            createdAt: '2026-01-04T00:00:00',
            viewCount: 0,
            likeCount: 0,
            commentCount: 0,
            isNotice: false,
            isNsfw: false,
            isSpoiler: false,
            author: { userId: 1, displayName: 'Author' }
          }
        ],
        totalPages: 4,
      }
    ]

    const PostListStub = defineComponent({
      name: 'PostListStub',
      props: {
        posts: {
          type: Array,
          required: true
        },
        enableInfiniteLoad: {
          type: Boolean,
          default: false
        },
        hasMorePosts: {
          type: Boolean,
          default: false
        }
      },
      emits: ['load-more'],
      setup(props, { emit }) {
        return () => h(
          'button',
          {
            'data-testid': 'mobile-post-list',
            'data-infinite': String(props.enableInfiniteLoad),
            'data-has-more': String(props.hasMorePosts),
            'data-post-count': String(props.posts.length),
            onClick: () => emit('load-more')
          },
          'load'
        )
      }
    })

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: PostListStub,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const postList = wrapper.get('[data-testid="mobile-post-list"]')
    expect(postList.attributes('data-infinite')).toBe('true')
    expect(postList.attributes('data-has-more')).toBe('true')
    expect(postList.attributes('data-post-count')).toBe('1')
    expect(wrapper.findComponent({ name: 'Pagination' }).exists()).toBe(false)

    await postList.trigger('click')

    expect(fetchNextPage).toHaveBeenCalledTimes(1)
    const pagedEnabled = useBoardPostsCalls[0]?.[3] as { value: boolean } | undefined
    const infiniteEnabled = useInfiniteBoardPostsCalls[0]?.[3] as { value: boolean } | undefined
    expect(pagedEnabled?.value).toBe(false)
    expect(infiniteEnabled?.value).toBe(true)
  })

  it('syncs category selection into the board URL state', async () => {
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const categoryButton = wrapper.findAll('button').find((button) => button.text() === 'QnA')

    await categoryButton?.trigger('click')

    expect(router.replace).toHaveBeenLastCalledWith({
      path: '/board/free',
      query: {
        categoryId: '2'
      }
    })
    expect(categoryButton?.attributes('aria-pressed')).toBe('true')
  })

  it('syncs search query into the board URL state', async () => {
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const searchInput = wrapper.find('#board-search-input')
    const searchSelect = wrapper.find('#board-search-type')
    const searchButton = wrapper.findAll('button').find((button) => button.text() === 'search.doSearch')
    const searchWriteLink = wrapper.find('.nv-board-search-write-btn')

    await searchInput.setValue('vue')
    await searchSelect.setValue('TITLE')
    expect(wrapper.find('button[aria-label="board.detail.clearSearch"]').exists()).toBe(true)
    await searchButton?.trigger('click')

    expect(searchSelect.classes()).toContain('nv-board-search-select')
    expect(searchSelect.attributes('id')).toBe('board-search-type')
    expect(wrapper.get('label[for="board-search-type"]').text()).toBe('board.detail.searchScopeLabel')
    expect(searchSelect.attributes('name')).toBe('searchType')
    expect(searchInput.attributes('name')).toBe('searchQuery')
    expect(searchInput.attributes('autocomplete')).toBe('off')
    expect(searchButton?.classes()).toContain('nv-board-search-btn')
    expect(searchWriteLink.exists()).toBe(true)
    expect(searchWriteLink.classes()).toContain('nv-board-write-btn')
    expect(searchWriteLink.text()).toBe('common.write')
    expect(router.replace).toHaveBeenLastCalledWith({
      path: '/board/free',
      query: {
        q: 'vue',
        type: 'TITLE'
      }
    })
  })

  it('keeps the all filter active while search results are shown without category or concept filters', () => {
    route.query = {
      q: 'vue',
      type: 'TITLE'
    }

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const allButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.all')

    expect(allButton?.attributes('aria-pressed')).toBe('true')
  })

  it('toggles the concept filter through route-synced board state', async () => {
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const conceptButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.concept')
    await conceptButton?.trigger('click')

    expect(conceptButton?.attributes('aria-pressed')).toBe('true')
    expect(router.replace).toHaveBeenLastCalledWith({
      path: '/board/free',
      query: {
        concept: '1'
      }
    })
  })

  it('resets to the default all filter when the all chip is pressed', async () => {
    route.query = {
      categoryId: '2'
    }

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const allButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.all')
    await allButton?.trigger('click')

    expect(allButton?.attributes('aria-pressed')).toBe('true')
    expect(router.replace).toHaveBeenLastCalledWith({
      path: '/board/free',
      query: {}
    })
  })

  it('keeps the active search query when the all chip is pressed', async () => {
    route.query = {
      q: 'vue',
      type: 'TITLE'
    }

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const allButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.all')
    await allButton?.trigger('click')

    expect(router.replace).toHaveBeenLastCalledWith({
      path: '/board/free',
      query: {
        q: 'vue',
        type: 'TITLE'
      }
    })
  })

  it('does not keep a category chip active when search and category query params are mixed', () => {
    route.query = {
      q: 'vue',
      type: 'TITLE',
      categoryId: '2'
    }

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const allButton = wrapper.findAll('button').find((button) => button.text() === 'board.detail.filter.all')
    const categoryButton = wrapper.findAll('button').find((button) => button.text() === 'QnA')

    expect(allButton?.attributes('aria-pressed')).toBe('true')
    expect(categoryButton?.attributes('aria-pressed')).toBe('false')
    expect(router.replace).toHaveBeenCalledWith({
      path: '/board/free',
      query: {
        q: 'vue',
        type: 'TITLE'
      }
    })
  })

  it('updates the current sort when the list emits a new sort value', async () => {
    const PostListStub = defineComponent({
      name: 'PostListStub',
      props: {
        currentSort: {
          type: String,
          default: ''
        }
      },
      emits: ['update:sort'],
      setup(props, { emit }) {
        return () => h(
          'button',
          {
            'data-testid': 'sort-proxy',
            onClick: () => emit('update:sort', 'likeCount,desc')
          },
          props.currentSort
        )
      }
    })

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: PostListStub,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    expect(wrapper.get('[data-testid="sort-proxy"]').text()).toBe('createdAt,desc')

    await wrapper.get('[data-testid="sort-proxy"]').trigger('click')

    expect(wrapper.get('[data-testid="sort-proxy"]').text()).toBe('likeCount,desc')
  })

  it('uses the shared board detail shortcuts for write navigation and subscription', async () => {
    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    await nextTick()

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'n' }))
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'f' }))

    expect(router.push).toHaveBeenCalledWith('/board/free/write')
    expect(router.push).toHaveBeenCalledTimes(1)
    expect(subscribeMutate).toHaveBeenCalledWith({
      boardUrl: 'free',
      isSubscribed: false
    })
    expect(subscribeMutate).toHaveBeenCalledTimes(1)

    wrapper.unmount()
  })

  it('suppresses the current post highlight after create navigation', () => {
    route.name = 'post-detail'
    ;(route.params as Record<string, string>).postId = '123'
    route.query = {
      fromCreate: '1',
      page: '2',
      categoryId: '7'
    }
    postsPayload.totalPages = 4
    postsPayload.content = [
      {
        postId: 123,
        boardUrl: 'free',
        title: 'Created post',
        createdAt: '2026-01-04T00:00:00',
        viewCount: 0,
        likeCount: 0,
        commentCount: 0,
        isNotice: false,
        isNsfw: false,
        isSpoiler: false,
        author: { userId: 1, displayName: 'Author' }
      }
    ]

    const PostListStub = defineComponent({
      name: 'PostListStub',
      props: {
        currentPostId: {
          type: String,
          default: undefined
        },
        resolvePostRoute: {
          type: Function,
          required: true
        }
      },
      setup(props) {
        return () => h('div', {
          'data-testid': 'post-list-proxy',
          'data-current-post-id': props.currentPostId ?? '',
          'data-link': JSON.stringify(props.resolvePostRoute(postsPayload.content[0]))
        })
      }
    })

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: PostListStub,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const postList = wrapper.get('[data-testid="post-list-proxy"]')
    expect(postList.attributes('data-current-post-id')).toBe('')
    expect(JSON.parse(postList.attributes('data-link') ?? 'null')).toEqual({
      path: '/board/free/post/123/',
      query: { categoryId: '7' },
      state: { boardListPage: 1 },
    })
  })

  it('shows the latest three notices first and expands to all notices', async () => {
    noticesPayload.push(
      { postId: 1, boardUrl: 'free', title: 'Old notice', createdAt: '2026-01-01T00:00:00', isNotice: true },
      { postId: 4, boardUrl: 'free', title: 'Newest notice', createdAt: '2026-01-04T00:00:00', isNotice: true },
      { postId: 3, boardUrl: 'free', title: 'Middle notice', createdAt: '2026-01-03T00:00:00', isNotice: true },
      { postId: 2, boardUrl: 'free', title: 'Second notice', createdAt: '2026-01-02T00:00:00', isNotice: true }
    )

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    expect(wrapper.text()).toContain('board.detail.notices.title')
    expect(wrapper.text()).toContain('Newest notice')
    expect(wrapper.text()).toContain('Middle notice')
    expect(wrapper.text()).toContain('Second notice')
    expect(wrapper.text()).not.toContain('Old notice')

    const moreButton = wrapper.find('.nv-board-notice-more')
    expect(moreButton.exists()).toBe(true)
    expect(moreButton.attributes('aria-expanded')).toBe('false')

    await moreButton.trigger('click')

    expect(wrapper.text()).toContain('Old notice')
    expect(moreButton.attributes('aria-expanded')).toBe('true')
  })

  it('does not unsubscribe when the app confirm is cancelled', async () => {
    boardState.value = {
      ...boardPayload,
      isSubscribed: true
    }
    confirmMock.mockResolvedValue(false)

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const subscribeButton = wrapper.findAll('button').find((button) => button.text() === 'common.unsubscribe')
    await subscribeButton?.trigger('click')
    await Promise.resolve()

    expect(confirmMock).toHaveBeenCalledWith('user.subscriptions.unsubscribeConfirm')
    expect(subscribeMutate).not.toHaveBeenCalled()
  })

  it('unsubscribes after the app confirm is accepted', async () => {
    boardState.value = {
      ...boardPayload,
      isSubscribed: true
    }

    const wrapper = mount(BoardDetail, {
      global: {
        mocks: {
          $t: (key: string) => key
        },
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })

    const subscribeButton = wrapper.findAll('button').find((button) => button.text() === 'common.unsubscribe')
    await subscribeButton?.trigger('click')
    await Promise.resolve()

    expect(subscribeMutate).toHaveBeenCalledWith({
      boardUrl: 'free',
      isSubscribed: true
    })
  })

  it('replaces an out-of-range desktop page and updates the paged query params', async () => {
    route.query = { page: '999' }
    postsPayload.totalPages = 4

    mount(BoardDetail, {
      global: {
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })
    await nextTick()

    expect(router.replace).toHaveBeenCalledWith({
      path: '/board/free',
      query: { page: '4' }
    })
    expect((useBoardPostsCalls[0][1] as { value: { page: number } }).value.page).toBe(3)
  })

  it('replaces an out-of-range mobile page and updates the infinite query params', async () => {
    route.query = { page: '999' }
    isMobilePostList.value = true
    infinitePostsPayload.pages = [{ content: [], totalElements: 0, totalPages: 3 }]

    mount(BoardDetail, {
      global: {
        stubs: {
          RouterLink: RouterLinkStub,
          RouterView: true,
          PostList: true,
          Pagination: true,
          UserMenu: true,
          BaseSkeleton: true
        }
      }
    })
    await nextTick()

    expect(router.replace).toHaveBeenCalledWith({
      path: '/board/free',
      query: { page: '3' }
    })
    expect((useInfiniteBoardPostsCalls[0][1] as { value: { page: number } }).value.page).toBe(2)
  })
})

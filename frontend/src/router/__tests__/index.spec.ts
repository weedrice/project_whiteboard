import { authQueryConfig } from '@/test/authScopedQueryOptions'
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import type { RouteRecordRaw } from 'vue-router'
import router from '../index'
import { useAuthStore } from '@/stores/auth'
import logger from '@/utils/logger'
import { boardApi } from '@/api/board'
import { emoticonApi } from '@/api/emoticon'
import { postApi } from '@/api/post'
import { userApi } from '@/api/user'
import { postDetailQueryKey } from '@/features/board/posts/queries/postQueryKeys'
import i18n, { setAppLocale } from '@/i18n'
import { useToastStore } from '@/stores/toast'
import { apiDataResponse } from '@/test/apiResponseFixtures'
import { QUERY_STALE_TIME } from '@/utils/constants'
import { configureAuthQueryScope, sessionQueryKey } from '@/queryAuthScope'

const queryClientMock = vi.hoisted(() => ({
    fetchQuery: vi.fn(({ queryFn, queryKey }: { queryKey: readonly unknown[], queryFn: (context: { queryKey: readonly unknown[], signal: AbortSignal }) => Promise<unknown> }) => (
        queryFn({ queryKey, signal: new AbortController().signal })
    ))
}))

function deferred<T>() {
    let resolve!: (value: T) => void
    let reject!: (reason?: unknown) => void
    const promise = new Promise<T>((resolvePromise, rejectPromise) => {
        resolve = resolvePromise
        reject = rejectPromise
    })
    return { promise, reject, resolve }
}

// Mock Auth Store
vi.mock('@/stores/auth', () => ({
    useAuthStore: vi.fn()
}))

vi.mock('@/queryClient', () => ({
    queryClient: queryClientMock
}))

vi.mock('@/utils/pageReload', () => ({
    reloadPage: vi.fn()
}))

vi.mock('@/api/board', () => ({
    boardApi: {
        getBoard: vi.fn()
    }
}))

vi.mock('@/api/emoticon', () => ({
    emoticonApi: {
        getEmoticonData: vi.fn()
    }
}))

vi.mock('@/api/post', () => ({
    postApi: {
        getPost: vi.fn()
    }
}))

vi.mock('@/api/user', () => ({
    userApi: {
        getUserSettings: vi.fn()
    }
}))

// Mock View Components to prevent API calls during routing
vi.mock('@/views/PrivacyPolicy.vue', () => ({ default: { template: '<div>PrivacyPolicy</div>' } }))
vi.mock('@/views/TermsOfService.vue', () => ({ default: { template: '<div>TermsOfService</div>' } }))
vi.mock('@/views/common/ErrorPage.vue', () => ({ default: { template: '<div>ErrorPage</div>' } }))
vi.mock('@/views/user/MyPage.vue', () => ({ default: { template: '<div>MyPage</div>' } }))
vi.mock('@/views/user/MyPageDashboard.vue', () => ({ default: { template: '<div>MyPageDashboard</div>' } }))
vi.mock('@/views/user/UserSettings.vue', () => ({ default: { template: '<div>UserSettings</div>' } }))
vi.mock('@/views/user/PointHistory.vue', () => ({ default: { template: '<div>PointHistory</div>' } }))
vi.mock('@/views/user/ScrapList.vue', () => ({ default: { template: '<div>ScrapList</div>' } }))
vi.mock('@/views/user/MyMessages.vue', () => ({ default: { template: '<div>MyMessages</div>' } }))
vi.mock('@/views/user/MyNotifications.vue', () => ({ default: { template: '<div>MyNotifications</div>' } }))
vi.mock('@/views/user/MyReports.vue', () => ({ default: { template: '<div>MyReports</div>' } }))
vi.mock('@/views/user/BlockList.vue', () => ({ default: { template: '<div>BlockList</div>' } }))
vi.mock('@/views/user/SubscribedBoards.vue', () => ({ default: { template: '<div>SubscribedBoards</div>' } }))
vi.mock('@/views/onboarding/OnboardingPage.vue', () => ({ default: { template: '<div>OnboardingPage</div>' } }))
vi.mock('@/views/home/HomeFeed.vue', () => ({ default: { template: '<div>HomeFeed</div>' } }))
vi.mock('@/views/search/SearchPage.vue', () => ({ default: { template: '<div>SearchPage</div>' } }))
vi.mock('@/views/search/RecentViewed.vue', () => ({ default: { template: '<div>RecentViewed</div>' } }))
vi.mock('@/views/auth/AuthLayout.vue', () => ({ default: { template: '<div>AuthLayout</div>' } }))
vi.mock('@/views/auth/LoginPage.vue', () => ({ default: { template: '<div>LoginPage</div>' } }))
vi.mock('@/views/auth/SignupPage.vue', () => ({ default: { template: '<div>SignupPage</div>' } }))
vi.mock('@/views/auth/FindAccountPage.vue', () => ({ default: { template: '<div>FindAccountPage</div>' } }))
vi.mock('@/views/auth/ForgotPasswordPage.vue', () => ({ default: { template: '<div>ForgotPasswordPage</div>' } }))
vi.mock('@/views/auth/ResetPasswordPage.vue', () => ({ default: { template: '<div>ResetPasswordPage</div>' } }))
vi.mock('@/views/auth/OAuthCallback.vue', () => ({ default: { template: '<div>OAuthCallback</div>' } }))
vi.mock('@/views/board/AllBoardsPage.vue', () => ({ default: { template: '<div>AllBoardsPage</div>' } }))
vi.mock('@/views/board/BoardCreate.vue', () => ({ default: { template: '<div>BoardCreate</div>' } }))
vi.mock('@/views/board/BoardEdit.vue', () => ({ default: { template: '<div>BoardEdit</div>' } }))
vi.mock('@/views/board/BoardDetail.vue', () => ({ default: { template: '<div>BoardDetail</div>' } }))
vi.mock('@/views/board/PostDetail.vue', () => ({ default: { template: '<div>PostDetail</div>' } }))
vi.mock('@/views/board/PostWrite.vue', () => ({ default: { template: '<div>PostWrite</div>' } }))
vi.mock('@/views/board/PostEdit.vue', () => ({ default: { template: '<div>PostEdit</div>' } }))
vi.mock('@/views/emoticon/EmoticonList.vue', () => ({ default: { template: '<div>EmoticonList</div>' } }))
vi.mock('@/views/emoticon/EmoticonRegister.vue', () => ({ default: { template: '<div>EmoticonRegister</div>' } }))
vi.mock('@/views/emoticon/EmoticonDetail.vue', () => ({ default: { template: '<div>EmoticonDetail</div>' } }))
vi.mock('@/views/emoticon/EmoticonEdit.vue', () => ({ default: { template: '<div>EmoticonEdit</div>' } }))
vi.mock('@/views/admin/AdminMonitoring.vue', () => ({ default: { template: '<div>AdminMonitoring</div>' } }))
vi.mock('@/views/admin/AdminDashboard.vue', () => ({ default: { template: '<div>AdminDashboard</div>' } }))
vi.mock('@/views/admin/UserManagement.vue', () => ({ default: { template: '<div>UserManagement</div>' } }))
vi.mock('@/views/admin/BoardManagement.vue', () => ({ default: { template: '<div>BoardManagement</div>' } }))
vi.mock('@/views/admin/AdminInquiryPosts.vue', () => ({ default: { template: '<div>AdminInquiryPosts</div>' } }))
vi.mock('@/views/admin/AdminManagement.vue', () => ({ default: { template: '<div>AdminManagement</div>' } }))
vi.mock('@/views/admin/ReportManagement.vue', () => ({ default: { template: '<div>ReportManagement</div>' } }))
vi.mock('@/views/admin/SecuritySettings.vue', () => ({ default: { template: '<div>SecuritySettings</div>' } }))
vi.mock('@/views/admin/GlobalSettings.vue', () => ({ default: { template: '<div>GlobalSettings</div>' } }))

const collectLazyLoaders = (routes: RouteRecordRaw[]): Array<() => Promise<unknown>> => {
    const loaders: Array<() => Promise<unknown>> = []
    for (const route of routes) {
        if (typeof route.component === 'function') {
            loaders.push(route.component as () => Promise<unknown>)
        }
        if (route.children) {
            loaders.push(...collectLazyLoaders(route.children))
        }
    }
    return loaders
}

type BoardPermissionResponse = {
    isAdmin: boolean
    categories: Array<{
        categoryId: number
        name: string
        minWriteRole: string
    }>
}

const boardPermissionResponse = (data: BoardPermissionResponse) =>
    apiDataResponse<typeof boardApi.getBoard>(data)

const postDetailResponse = (authorUserId: number) =>
    apiDataResponse<typeof postApi.getPost>({
        postId: 10,
        title: 'Editable post',
        contents: 'content',
        viewCount: 0,
        likeCount: 0,
        commentCount: 0,
        isNotice: false,
        isNsfw: false,
        isSpoiler: false,
        author: {
            userId: authorUserId,
            displayName: 'Author',
            authorType: 'USER',
        },
        board: {
            boardId: 1,
            boardName: 'Open',
            boardUrl: 'open',
        },
        createdAt: '2026-05-27T00:00:00Z',
    })

const completedUserSettingsResponse = () =>
    apiDataResponse<typeof userApi.getUserSettings>({
        theme: 'LIGHT',
        language: 'ko',
        timezone: 'Asia/Seoul',
        hideNsfw: false,
        pushEnabled: false,
        onboardingCompletedAt: '2026-07-09T00:00:00',
    })

const emoticonDetailResponse = (
    creatorId: number,
    overrides: Partial<Awaited<ReturnType<typeof emoticonApi.getEmoticonData>>> = {},
) => ({
    emoticonId: 7,
    creatorId,
    name: 'Owned',
    ...overrides,
}) as Awaited<ReturnType<typeof emoticonApi.getEmoticonData>>

const scrollRoute = (
    overrides: Partial<Parameters<NonNullable<typeof router.options.scrollBehavior>>[0]>,
) => ({
    path: '/',
    fullPath: '/',
    hash: '',
    query: {},
    params: {},
    matched: [],
    meta: {},
    redirectedFrom: undefined,
    name: undefined,
    ...overrides,
}) as Parameters<NonNullable<typeof router.options.scrollBehavior>>[0]

const failingRoute = (path: string, name: string, message: string): RouteRecordRaw => ({
    path,
    name,
    component: () => Promise.reject(new Error(message)),
})

const axiosStatusError = (status: number) => ({
    name: 'AxiosError',
    message: `Request failed with status code ${status}`,
    isAxiosError: true,
    response: {
        status,
    },
    toJSON: () => ({}),
})

type MockAuthUser = {
    userId?: number
    role?: 'USER' | 'ADMIN' | 'SUPER_ADMIN' | 'BOARD_ADMIN' | 'MODERATOR'
    status?: 'ACTIVE' | 'SUSPENDED' | 'DELETED'
}

type MockAuthStore = {
    user: MockAuthUser | null
    accessToken: string | null
    isAuthenticated: boolean
    sessionGeneration: number
    bootstrapState: 'idle' | 'loading' | 'authenticated' | 'transient-error' | 'terminal-error'
    bootstrapSession: ReturnType<typeof vi.fn<() => Promise<boolean>>>
    retryBootstrapSession: ReturnType<typeof vi.fn<() => Promise<boolean>>>
    fetchUser: ReturnType<typeof vi.fn<() => Promise<boolean | void>>>
    logout: ReturnType<typeof vi.fn<() => void>>
}

describe('Router Navigation Guards', () => {
    let mockAuthStore: MockAuthStore

    beforeEach(() => {
        setActivePinia(createPinia())
        vi.clearAllMocks()
        sessionStorage.clear()

        // Setup default auth store mock
        mockAuthStore = {
            user: null,
            accessToken: null,
            isAuthenticated: false,
            sessionGeneration: 0,
            bootstrapState: 'idle',
            bootstrapSession: vi.fn().mockResolvedValue(false),
            retryBootstrapSession: vi.fn().mockResolvedValue(false),
            fetchUser: vi.fn(),
            logout: vi.fn().mockImplementation(() => {
                mockAuthStore.user = null
                mockAuthStore.isAuthenticated = false
            }),
        }
        vi.mocked(useAuthStore).mockReturnValue(mockAuthStore as unknown as ReturnType<typeof useAuthStore>)
        configureAuthQueryScope(() => mockAuthStore.sessionGeneration, () => mockAuthStore.user?.userId ?? null)
        i18n.global.locale.value = 'ko'
        vi.mocked(boardApi.getBoard).mockResolvedValue(boardPermissionResponse({
            isAdmin: false,
            categories: [{ categoryId: 1, name: 'Open', minWriteRole: 'USER' }]
        }))
        vi.mocked(emoticonApi.getEmoticonData).mockResolvedValue(emoticonDetailResponse(1))
        vi.mocked(postApi.getPost).mockResolvedValue(postDetailResponse(1))
        vi.mocked(userApi.getUserSettings).mockResolvedValue(completedUserSettingsResponse())
        history.pushState({}, '', '/')
    })

    it('redirects to login if requiresAuth and not authenticated', async () => {
        mockAuthStore.isAuthenticated = false
        await router.push('/mypage')
        expect(router.currentRoute.value.name).toBe('login')
        expect(router.currentRoute.value.query.redirect).toBe('/mypage')
    })

    it('allows navigation if requiresAuth and authenticated', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        await router.push('/mypage')
        expect(queryClientMock.fetchQuery).toHaveBeenCalledWith(expect.objectContaining({
            queryKey: sessionQueryKey(0, ['user', 'settings']),
            staleTime: QUERY_STALE_TIME.MEDIUM,
        }))
        expect(router.currentRoute.value.name).toBe('mypage')
    })

    it('redirects authenticated users to onboarding until setup is completed', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        await router.push('/')
        vi.mocked(userApi.getUserSettings).mockResolvedValueOnce(apiDataResponse<typeof userApi.getUserSettings>({
            theme: 'LIGHT',
            language: 'ko',
            timezone: 'Asia/Seoul',
            hideNsfw: false,
            pushEnabled: false,
            onboardingCompletedAt: null,
        }))

        await router.push('/mypage')

        expect(router.currentRoute.value.name).toBe('onboarding')
        expect(router.currentRoute.value.query.redirect).toBe('/mypage')
    })

    it.each([
        ['/onboarding', 'onboarding'],
        ['/error?status=500', 'error'],
    ])('keeps %s accessible when onboarding is incomplete', async (path, name) => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(userApi.getUserSettings).mockResolvedValueOnce(apiDataResponse<typeof userApi.getUserSettings>({
            theme: 'LIGHT',
            language: 'ko',
            timezone: 'Asia/Seoul',
            hideNsfw: false,
            pushEnabled: false,
            onboardingCompletedAt: null,
        }))

        await router.push(path)

        expect(router.currentRoute.value.name).toBe(name)
    })

    it('redirects to home if guestOnly and authenticated', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        await router.push('/login')
        expect(router.currentRoute.value.name).toBe('home')
    })

    it('allows guestOnly login route after token-backed user hydration returns false', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = true
        mockAuthStore.fetchUser.mockResolvedValueOnce(false)

        await router.push('/login')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
        expect(mockAuthStore.logout).not.toHaveBeenCalled()
        expect(router.currentRoute.value.name).toBe('login')
    })

    it('allows navigation if guestOnly and not authenticated', async () => {
        mockAuthStore.isAuthenticated = false
        await router.push('/login')
        expect(router.currentRoute.value.name).toBe('login')
    })

    it('redirects to home if role check fails', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        await router.push('/admin/dashboard')
        expect(router.currentRoute.value.name).toBe('home')
    })

    it('allows navigation if role check passes', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'SUPER_ADMIN' }
        await router.push('/admin/dashboard')
        expect(router.currentRoute.value.name).toBe('AdminDashboard')
    })

    it('restricts monitoring to super admins', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'ADMIN' }
        await router.push('/admin/monitoring')
        expect(router.currentRoute.value.name).toBe('home')
        mockAuthStore.user = { role: 'SUPER_ADMIN' }
        await router.push('/admin/monitoring')
        expect(router.currentRoute.value.name).toBe('AdminMonitoring')
    })

    it('checks board write permission before entering post write route', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }

        await router.push('/board/open/write')

        expect(boardApi.getBoard).toHaveBeenCalledWith('open', authQueryConfig())
        expect(router.currentRoute.value.name).toBe('post-write')
    })

    it('redirects to board detail when the user cannot write any category', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(boardApi.getBoard).mockResolvedValueOnce(boardPermissionResponse({
            isAdmin: false,
            categories: [{ categoryId: 1, name: 'Admins', minWriteRole: 'BOARD_ADMIN' }]
        }))

        await router.push('/board/restricted/write')

        expect(router.currentRoute.value.name).toBe('board-detail')
        expect(router.currentRoute.value.params.boardUrl).toBe('restricted')
    })

    it('uses the English permission toast when the active locale is English', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        await setAppLocale('en')
        vi.mocked(boardApi.getBoard).mockResolvedValueOnce(boardPermissionResponse({
            isAdmin: false,
            categories: [{ categoryId: 1, name: 'Admins', minWriteRole: 'BOARD_ADMIN' }]
        }))

        await router.push('/board/restricted/write')

        expect(useToastStore().toasts.at(-1)?.message).toBe('You do not have permission to write on this space.')
    })

    it('redirects to error when board write permission cannot be verified', async () => {
        const loggerSpy = vi.spyOn(logger, 'error').mockImplementation(() => undefined)
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(boardApi.getBoard).mockRejectedValueOnce(new Error('board failed'))

        await router.push('/board/error/write')

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe('500')
        loggerSpy.mockRestore()
    })

    it.each([403, 404, 500])('redirects to error status %s when board permission fetch fails with Axios status', async (status) => {
        const loggerSpy = vi.spyOn(logger, 'error').mockImplementation(() => undefined)
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(boardApi.getBoard).mockRejectedValueOnce(axiosStatusError(status))

        await router.push(`/board/status-${status}/write`)

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe(String(status))
        loggerSpy.mockRestore()
    })

    it('checks post author permission before entering post edit route', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        await router.push('/')

        await router.push('/board/open/post/10/edit')

        expect(queryClientMock.fetchQuery).toHaveBeenCalledWith(expect.objectContaining({
            queryKey: sessionQueryKey(0, postDetailQueryKey('10', false)),
        }))
        expect(postApi.getPost).toHaveBeenCalledWith('10', authQueryConfig({ params: { incrementView: false } }))
        expect(router.currentRoute.value.name).toBe('post-edit')
    })

    it('redirects to post detail when the user is not the post author', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 2, role: 'USER' }
        await router.push('/')

        await router.push('/board/open/post/10/edit')

        expect(router.currentRoute.value.name).toBe('post-detail')
        expect(router.currentRoute.value.params.boardUrl).toBe('open')
        expect(router.currentRoute.value.params.postId).toBe('10')
    })

    it('redirects to error when post author permission cannot be verified', async () => {
        const loggerSpy = vi.spyOn(logger, 'error').mockImplementation(() => undefined)
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        vi.mocked(postApi.getPost).mockRejectedValueOnce(new Error('post failed'))
        await router.push('/')

        await router.push('/board/open/post/10/edit')

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe('500')
        loggerSpy.mockRestore()
    })

    it.each([403, 404, 500])('redirects to error status %s when post author fetch fails with Axios status', async (status) => {
        const loggerSpy = vi.spyOn(logger, 'error').mockImplementation(() => undefined)
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        vi.mocked(postApi.getPost).mockRejectedValueOnce(axiosStatusError(status))
        await router.push('/')

        await router.push(`/board/open/post/${status}/edit`)

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe(String(status))
        loggerSpy.mockRestore()
    })

    it('checks board manager permission before entering board edit route', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(boardApi.getBoard).mockResolvedValueOnce(boardPermissionResponse({
            isAdmin: true,
            categories: []
        }))

        await router.push('/board/free/edit')

        expect(boardApi.getBoard).toHaveBeenCalledWith('free', authQueryConfig())
        expect(router.currentRoute.value.name).toBe('board-edit')
    })

    it('redirects to board detail when the user cannot manage the board', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { role: 'USER' }
        vi.mocked(boardApi.getBoard).mockResolvedValueOnce(boardPermissionResponse({
            isAdmin: false,
            categories: []
        }))

        await router.push('/board/restricted/edit')

        expect(router.currentRoute.value.name).toBe('board-detail')
        expect(router.currentRoute.value.params.boardUrl).toBe('restricted')
    })

    it('checks emoticon ownership before entering emoticon edit route', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }

        await router.push('/emoticons/7/edit')

        expect(queryClientMock.fetchQuery).toHaveBeenCalledWith(expect.objectContaining({
            queryKey: ['session', mockAuthStore.sessionGeneration, 'emoticon', 7],
            retry: false,
        }))
        expect(emoticonApi.getEmoticonData).toHaveBeenCalledWith(7, authQueryConfig())
        expect(router.currentRoute.value.name).toBe('emoticon-edit')
    })

    it.each(['/emoticons/foo', '/emoticons/0', '/emoticons/1.5'])(
        'redirects an invalid emoticon detail id to the 404 error route: %s',
        async (path) => {
            await router.push(path)

            expect(router.currentRoute.value.name).toBe('error')
            expect(router.currentRoute.value.query.status).toBe('404')
            expect(emoticonApi.getEmoticonData).not.toHaveBeenCalled()
        },
    )

    it.each([
        '/user/foo',
        '/user/0',
        '/board/open/post/foo',
        '/board/open/post/0/edit',
        '/scheduled-posts/1.5/edit',
    ])('redirects an invalid numeric resource id to the 404 error route: %s', async (path) => {
        await router.push(path)

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe('404')
    })

    it('redirects to emoticon detail when the user does not own the emoticon', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        vi.mocked(emoticonApi.getEmoticonData).mockResolvedValueOnce(emoticonDetailResponse(2, {
            emoticonId: 8,
            name: 'Not owned',
        }))

        await router.push('/emoticons/8/edit')

        expect(router.currentRoute.value.name).toBe('emoticon-detail')
        expect(router.currentRoute.value.params.emoticonId).toBe('8')
    })

    it('fetches user if token exists but user is missing', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = true // Assuming token implies authenticated for this check

        await router.push('/')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
    })

    it('redirects to login when fetchUser fails for protected route', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = false
        mockAuthStore.fetchUser.mockRejectedValueOnce(new Error('invalid token'))

        await router.push('/mypage')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
        expect(mockAuthStore.logout).toHaveBeenCalled()
        expect(router.currentRoute.value.name).toBe('login')
        expect(router.currentRoute.value.query.redirect).toBe('/mypage')
    })

    it('redirects to error when fetchUser resolves without restoring user but token remains for protected route', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = true
        mockAuthStore.fetchUser.mockResolvedValueOnce(false)

        await router.push('/mypage')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
        expect(mockAuthStore.logout).not.toHaveBeenCalled()
        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query.status).toBe('503')
    })

    it('redirects after terminal hydration without issuing a second explicit logout', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = true
        mockAuthStore.fetchUser.mockImplementationOnce(async () => {
            mockAuthStore.accessToken = null
            mockAuthStore.isAuthenticated = false
            return false
        })

        await router.push('/mypage')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
        expect(mockAuthStore.logout).not.toHaveBeenCalled()
        expect(router.currentRoute.value.name).toBe('login')
        expect(router.currentRoute.value.query.redirect).toBe('/mypage')
    })

    it('logs out but keeps navigation for public route when fetchUser fails', async () => {
        mockAuthStore.accessToken = 'token'
        mockAuthStore.user = null
        mockAuthStore.isAuthenticated = false
        mockAuthStore.fetchUser.mockRejectedValueOnce(new Error('invalid token'))

        await router.push('/')

        expect(mockAuthStore.fetchUser).toHaveBeenCalled()
        expect(mockAuthStore.logout).toHaveBeenCalled()
        expect(router.currentRoute.value.name).toBe('home')
    })

    it('preserves the requested route when bootstrap profile hydration is retryable', async () => {
        mockAuthStore.isAuthenticated = true
        mockAuthStore.accessToken = null
        mockAuthStore.bootstrapState = 'transient-error'
        mockAuthStore.bootstrapSession.mockResolvedValueOnce(false)

        await router.push('/mypage')

        expect(router.currentRoute.value.name).toBe('error')
        expect(router.currentRoute.value.query).toMatchObject({
            status: '503',
            retry: '/mypage',
        })
    })

    it('cancels onboarding redirect when settings resolve after the session changes', async () => {
        await router.push('/terms')
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        const settingsRequest = deferred<Awaited<ReturnType<typeof userApi.getUserSettings>>>()
        vi.mocked(userApi.getUserSettings).mockImplementationOnce(() => settingsRequest.promise)

        const navigation = router.push('/mypage')
        await vi.waitFor(() => expect(userApi.getUserSettings).toHaveBeenCalled())
        mockAuthStore.sessionGeneration += 1
        settingsRequest.resolve(apiDataResponse<typeof userApi.getUserSettings>({
            theme: 'LIGHT',
            language: 'ko',
            timezone: 'Asia/Seoul',
            hideNsfw: false,
            pushEnabled: false,
            onboardingCompletedAt: null,
        }))
        await navigation

        expect(router.currentRoute.value.name).toBe('terms-of-service')
    })

    it('cancels board permission decisions when the session changes during the fetch', async () => {
        await router.push('/terms')
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        const boardRequest = deferred<Awaited<ReturnType<typeof boardApi.getBoard>>>()
        vi.mocked(boardApi.getBoard).mockImplementationOnce(() => boardRequest.promise)

        const navigation = router.push('/board/restricted/edit')
        await vi.waitFor(() => expect(boardApi.getBoard).toHaveBeenCalledWith('restricted', authQueryConfig()))
        mockAuthStore.sessionGeneration += 1
        boardRequest.resolve(boardPermissionResponse({ isAdmin: false, categories: [] }))
        await navigation

        expect(router.currentRoute.value.name).toBe('terms-of-service')
    })

    it('cancels emoticon ownership decisions when the session changes during the fetch', async () => {
        await router.push('/terms')
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        const emoticonRequest = deferred<Awaited<ReturnType<typeof emoticonApi.getEmoticonData>>>()
        vi.mocked(emoticonApi.getEmoticonData).mockImplementationOnce(() => emoticonRequest.promise)

        const navigation = router.push('/emoticons/8/edit')
        await vi.waitFor(() => expect(emoticonApi.getEmoticonData).toHaveBeenCalledWith(8, authQueryConfig()))
        mockAuthStore.sessionGeneration += 1
        emoticonRequest.resolve(emoticonDetailResponse(2, { emoticonId: 8 }))
        await navigation

        expect(router.currentRoute.value.name).toBe('terms-of-service')
    })

    it('cancels post author decisions when the session changes during the fetch', async () => {
        await router.push('/terms')
        mockAuthStore.isAuthenticated = true
        mockAuthStore.user = { userId: 1, role: 'USER' }
        const postRequest = deferred<Awaited<ReturnType<typeof postApi.getPost>>>()
        vi.mocked(postApi.getPost).mockImplementationOnce(() => postRequest.promise)

        const navigation = router.push('/board/open/post/10/edit')
        await vi.waitFor(() => expect(postApi.getPost).toHaveBeenCalledWith('10', authQueryConfig({ params: { incrementView: false } })))
        mockAuthStore.sessionGeneration += 1
        postRequest.resolve(postDetailResponse(2))
        await navigation

        expect(router.currentRoute.value.name).toBe('terms-of-service')
    })

    it('stores loginRedirect when entering guest-only route from non-guest page', async () => {
        mockAuthStore.isAuthenticated = false

        await router.push('/')
        await router.push('/login')

        expect(JSON.parse(sessionStorage.getItem('loginRedirect') ?? '{}')).toMatchObject({ path: '/' })
    })

    it('leaves the full session exchange to oauth callback even with stale auth state', async () => {
        await router.push('/terms')
        mockAuthStore.isAuthenticated = true
        mockAuthStore.accessToken = 'stale-access'
        mockAuthStore.user = { userId: 1, role: 'USER' }

        mockAuthStore.bootstrapSession.mockClear()
        mockAuthStore.fetchUser.mockClear()
        queryClientMock.fetchQuery.mockClear()
        vi.mocked(userApi.getUserSettings).mockClear()
        vi.mocked(boardApi.getBoard).mockClear()
        vi.mocked(emoticonApi.getEmoticonData).mockClear()
        vi.mocked(postApi.getPost).mockClear()
        await router.push('/auth/oauth/callback')

        expect(router.currentRoute.value.name).toBe('oauth-callback')
        expect(sessionStorage.getItem('loginRedirect')).toBeNull()
        expect(mockAuthStore.bootstrapSession).not.toHaveBeenCalled()
        expect(mockAuthStore.fetchUser).not.toHaveBeenCalled()
        expect(queryClientMock.fetchQuery).not.toHaveBeenCalled()
        expect(userApi.getUserSettings).not.toHaveBeenCalled()
        expect(boardApi.getBoard).not.toHaveBeenCalled()
        expect(emoticonApi.getEmoticonData).not.toHaveBeenCalled()
        expect(postApi.getPost).not.toHaveBeenCalled()
    })

    it('applies scroll behavior for saved position, hash and default top', () => {
        const scrollBehavior = router.options.scrollBehavior!

        expect(scrollBehavior(scrollRoute({ hash: '' }), scrollRoute({}), { left: 10, top: 20 })).toEqual({ left: 10, top: 20 })
        expect(scrollBehavior(scrollRoute({ hash: '#section-1' }), scrollRoute({}), null)).toEqual({ el: '#section-1', behavior: 'smooth' })
        expect(scrollBehavior(scrollRoute({ hash: '' }), scrollRoute({}), null)).toEqual({ top: 0 })
    })

    it('preserves scroll when paginating the board list with a post open', () => {
        const scrollBehavior = router.options.scrollBehavior!

        const from = scrollRoute({
            name: 'post-detail',
            hash: '',
            params: {
                boardUrl: 'free',
                postId: '15',
            },
            query: {
                page: '1',
            },
        })
        const to = scrollRoute({
            name: 'post-detail',
            hash: '',
            params: {
                boardUrl: 'free',
                postId: '15',
            },
            query: {
                page: '2',
            },
        })

        expect(scrollBehavior(to, from, null)).toBe(false)
    })

    it('clears chunk reload key in afterEach hook', async () => {
        sessionStorage.setItem('chunk-reload-attempted', '1')

        await router.push('/login')

        expect(sessionStorage.getItem('chunk-reload-attempted')).toBeNull()
    })

    it('redirects to error route after repeated chunk load failure', async () => {
        const pushSpy = vi.spyOn(router, 'push')
        const removeRoute = router.addRoute(failingRoute(
            '/chunk-fail-retry',
            'chunk-fail-retry',
            'Importing a module script failed',
        ))
        sessionStorage.setItem('chunk-reload-attempted', '1')

        await router.push('/chunk-fail-retry').catch(() => undefined)

        await vi.waitFor(() => expect(sessionStorage.getItem('chunk-reload-attempted')).toBeNull())
        expect(pushSpy).toHaveBeenCalledWith({
            name: 'error',
            state: { chunkRetry: '/chunk-fail-retry' },
            query: {
                status: '500',
            },
        })

        removeRoute()
        pushSpy.mockRestore()
    })

    it.each([
        'Failed to fetch dynamically imported module',
        'Unable to preload CSS for /assets/Board-12345678.css',
        'error loading dynamically imported module: /js/Board-12345678.js',
    ])('sets a retry marker on the first asset failure: %s', async (message) => {
        const removeRoute = router.addRoute(failingRoute(
            '/chunk-fail-first',
            'chunk-fail-first',
            message,
        ))
        sessionStorage.removeItem('chunk-reload-attempted')

        await router.push('/chunk-fail-first').catch(() => undefined)

        expect(sessionStorage.getItem('chunk-reload-attempted')).toBe('1')

        removeRoute()
        sessionStorage.removeItem('chunk-reload-attempted')
    })

    it('logs and redirects to error route for non-chunk navigation errors', async () => {
        const loggerSpy = vi.spyOn(logger, 'error').mockImplementation(() => undefined)
        const pushSpy = vi.spyOn(router, 'push')
        const removeRoute = router.addRoute(failingRoute(
            '/general-error',
            'general-error',
            'general failure',
        ))

        await router.push('/general-error').catch(() => undefined)

        expect(loggerSpy).toHaveBeenCalled()
        expect(pushSpy).toHaveBeenCalledWith({
            name: 'error',
            query: {
                status: '500',
            },
        })

        removeRoute()
        pushSpy.mockRestore()
        loggerSpy.mockRestore()
    })

    it('loads all lazy route component loaders', async () => {
        const loaders = collectLazyLoaders(router.options.routes as RouteRecordRaw[])
        const uniqueLoaders = Array.from(new Set(loaders))

        const results = await Promise.allSettled(uniqueLoaders.map((loader) => loader()))
        expect(results.every((result) => result.status === 'fulfilled')).toBe(true)
    }, 15000)
})

import { queryTestContext, authQueryConfig } from '@/test/authScopedQueryOptions'
import { ref } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useQuery } from '@tanstack/vue-query'
import { useHomeLanding } from '../useHomeLanding'
import { postApi } from '@/api/post'
import { apiDataResponse } from '@/test/apiResponseFixtures'

const queryData = vi.hoisted(() => ({
    current: null as unknown,
}))

vi.mock('@tanstack/vue-query', () => ({
    useQuery: vi.fn((options: Record<string, unknown>) => ({
        data: ref(queryData.current),
        isLoading: ref(false),
        isFetching: ref(false),
        isError: ref(false),
        error: ref(null),
        refetch: vi.fn(),
        options,
    })),
}))

vi.mock('@/api/post', () => ({
    emptyHomeLanding: () => ({
        curatedPosts: [],
        latestPosts: [],
        boards: [],
        stats: {
            boardCount: 0,
            postCount: 0,
            liveCount: 0,
            onlineCount: 0,
            postsToday: 0,
            postsTodayDeltaPercent: null,
            activeBoardCount: 0,
            newMembersLast24Hours: 0,
            commentsToday: 0,
            postViewsToday: 0,
            postLikesToday: 0,
        },
    }),
    postApi: {
        getHomeLanding: vi.fn(),
    },
}))

vi.mock('@/stores/auth', () => ({
    useAuthStore: () => ({
        sessionGeneration: 0,
        isAuthenticated: false,
        user: null,
    }),
}))

const makePost = (postId: number, title: string, authorName = `Author ${postId}`) => ({
    postId,
    boardUrl: 'free',
    boardName: 'Free',
    authorName,
    title,
    viewCount: postId,
    likeCount: 0,
    commentCount: 0,
    isNotice: false,
    isNsfw: false,
    isSpoiler: false,
    createdAt: '2025-01-01',
})

const makeStats = () => ({
    boardCount: 1,
    postCount: 2,
    liveCount: 1,
    onlineCount: 4,
    postsToday: 2,
    postsTodayDeltaPercent: null,
    activeBoardCount: 1,
    newMembersLast24Hours: 0,
    commentsToday: 1,
    postViewsToday: 3,
    postLikesToday: 2,
})

describe('useHomeLanding', () => {
    beforeEach(() => {
        vi.clearAllMocks()
        queryData.current = {
            curatedPosts: [
                makePost(1, 'Featured', 'A'),
                makePost(2, 'Pick', 'B'),
                makePost(3, 'Pick 2', 'C'),
                makePost(4, 'Pick 3', 'D'),
                makePost(5, 'Trend 1', 'E'),
                makePost(6, 'Trend 2', 'F'),
                makePost(7, 'Trend 3', 'G'),
                makePost(8, 'Trend 4', 'H'),
                makePost(9, 'Trend 5', 'I'),
                makePost(10, 'Trend 6', 'J'),
                makePost(11, 'Extra', 'K'),
            ],
            latestPosts: [
                makePost(21, 'Latest 1', 'L1'),
                makePost(20, 'Latest 2', 'L2'),
                makePost(19, 'Latest 3', 'L3'),
                makePost(18, 'Latest 4', 'L4'),
                makePost(17, 'Latest 5', 'L5'),
                makePost(16, 'Latest 6', 'L6'),
                makePost(15, 'Latest 7', 'L7'),
            ],
            boards: [{ boardId: 1, boardUrl: 'free', boardName: 'Free', subscriberCount: 10, postCount: 24 }],
            stats: makeStats(),
        }
        vi.mocked(postApi.getHomeLanding).mockResolvedValue(
            apiDataResponse<typeof postApi.getHomeLanding>(null)
        )
    })

    it('maps source home landing posts into feed-ready sections', () => {
        const landing = useHomeLanding()

        expect(landing.isError.value).toBe(false)
        expect(landing.featured.value?.postId).toBe(1)
        expect(landing.editorPicks.value.map(post => post.postId)).toEqual([2, 3, 4])
        expect(landing.trending.value.map(post => post.postId)).toEqual([2, 3, 4, 5, 6, 7, 8, 9, 10])
        expect(landing.liveActivity.value.map(post => post.postId)).toEqual([21, 20, 19, 18, 17, 16])
        expect(landing.posts.value.map(post => post.postId)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
        expect(landing.spotlightBoards.value[0]?.boardUrl).toBe('free')
        expect(landing.stats.value.boardCount).toBe(1)
        expect(landing.selectedPeriod.value).toBe('24h')
        expect(vi.mocked(useQuery).mock.calls[0]?.[0]).not.toHaveProperty('placeholderData')
    })

    it('uses the API empty landing fallback before query data is available', () => {
        queryData.current = null

        const landing = useHomeLanding()

        expect(landing.featured.value).toBeNull()
        expect(landing.editorPicks.value).toEqual([])
        expect(landing.trending.value).toEqual([])
        expect(landing.liveActivity.value).toEqual([])
        expect(landing.stats.value.boardCount).toBe(0)
    })

    it('forwards the selected period into the landing query function', async () => {
        const landing = useHomeLanding()
        const queryOptions = vi.mocked(useQuery).mock.calls[0]?.[0] as unknown as {
            queryKey: unknown
            queryFn: (context: ReturnType<typeof queryTestContext>) => Promise<unknown>
        }

        await queryOptions.queryFn(queryTestContext(queryOptions, { queryKey: ['home', 'landing', '24h', 'guest'] }))
        expect(postApi.getHomeLanding).toHaveBeenLastCalledWith('24h', authQueryConfig())

        landing.setPeriod('7d')
        await queryOptions.queryFn(queryTestContext(queryOptions, { queryKey: ['home', 'landing', '7d', 'guest'] }))
        expect(postApi.getHomeLanding).toHaveBeenLastCalledWith('7d', authQueryConfig())
    })
})

import { computed, ref, watch, type ComputedRef, type Ref } from 'vue'
import type { RouteLocationNormalizedLoaded, Router } from 'vue-router'
import { useBoardDetailShortcuts } from '@/composables/useKeyboardShortcuts'
import type { BoardDetail, PostSummary } from '@/types'
import { boardReturnQuery } from './boardListStateModel'
import { buildPostDetailPath, encodePathSegment } from '@/utils/urlPath'

export const BOARD_DETAIL_SEARCH_INPUT_ID = 'board-search-input'

interface UseBoardDetailNavigationOptions {
  route: RouteLocationNormalizedLoaded
  router: Router
  boardUrl: ComputedRef<string>
  currentPostId: ComputedRef<string | undefined>
  page: Ref<number>
  totalPages: ComputedRef<number>
  board: Ref<BoardDetail | null | undefined>
  canWrite: ComputedRef<boolean>
  isSubscribePending: Ref<boolean>
  handleSubscribe: () => Promise<void>
  handlePageChange: (newPage: number, totalPages: number) => void
  resetNoticeState: () => void
}

function hasInteractiveFocus(): boolean {
  if (typeof document === 'undefined') {
    return false
  }

  const activeElement = document.activeElement as HTMLElement | null
  if (!activeElement || activeElement === document.body) {
    return false
  }

  if (activeElement.isContentEditable) {
    return true
  }

  const tagName = activeElement.tagName.toLowerCase()
  return ['input', 'textarea', 'select', 'button', 'a'].includes(tagName)
}

export function useBoardDetailNavigation({
  route,
  router,
  boardUrl,
  currentPostId,
  page,
  totalPages,
  board,
  canWrite,
  isSubscribePending,
  handleSubscribe,
  handlePageChange,
  resetNoticeState
}: UseBoardDetailNavigationOptions) {
  const suppressedCurrentPostId = ref<string | null>(null)
  const highlightedPostId = computed(() => (
    currentPostId.value && currentPostId.value !== suppressedCurrentPostId.value
      ? currentPostId.value
      : undefined
  ))

  const buildBoardListRoute = () => ({
    path: `/board/${encodePathSegment(boardUrl.value)}/`,
    query: boardReturnQuery(route.query, page.value)
  })

  function onPageChange(newPage: number) {
    handlePageChange(newPage, totalPages.value)
  }

  function getPostRoute(post: PostSummary) {
    return {
      path: buildPostDetailPath(boardUrl.value, post.postId),
      query: boardReturnQuery(route.query, 0),
      state: { boardListPage: page.value },
    }
  }

  watch(() => route.params.boardUrl, () => {
    resetNoticeState()
    suppressedCurrentPostId.value = null
  })

  watch([currentPostId, () => route.query.fromCreate], ([postId, fromCreate]) => {
    if (!postId) {
      suppressedCurrentPostId.value = null
      return
    }

    if (fromCreate === '1') {
      suppressedCurrentPostId.value = postId
      router.replace({
        path: route.path,
        ...(route.hash && { hash: route.hash }),
        query: boardReturnQuery(route.query, undefined)
      })
    }
  }, { immediate: true })

  useBoardDetailShortcuts({
    goToNextPage: () => {
      if (page.value < totalPages.value - 1) {
        onPageChange(page.value + 1)
      }
    },
    goToPrevPage: () => {
      if (page.value > 0) {
        onPageChange(page.value - 1)
      }
    },
    goToFirstPage: () => {
      onPageChange(0)
    },
    goToLastPage: () => {
      if (totalPages.value > 0) {
        onPageChange(totalPages.value - 1)
      }
    },
    goToWrite: () => {
      if (board.value) {
        router.push(`/board/${encodePathSegment(board.value.boardUrl)}/write`)
      }
    },
    toggleSubscribe: handleSubscribe,
    canWrite: () => canWrite.value && !!board.value,
    canGoNext: () => page.value < totalPages.value - 1,
    canGoPrev: () => page.value > 0,
    canToggleSubscribe: () => !isSubscribePending.value,
    shouldIgnoreShortcut: hasInteractiveFocus
  })

  return {
    buildBoardListRoute,
    getPostRoute,
    highlightedPostId,
    onPageChange,
    searchInputElementId: BOARD_DETAIL_SEARCH_INPUT_ID,
  }
}

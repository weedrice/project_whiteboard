import type { ComputedRef, Ref } from 'vue'
import type { RouteLocationNormalizedLoaded, RouteLocationRaw, Router } from 'vue-router'
import type { Post } from '@/types'
import type { PostDetailViewModel } from '@/features/board/posts/detail/usePostDetailViewModel'
import { boardReturnQuery, readBoardListPage } from '@/features/board/detail/boardListStateModel'
import { encodePathSegment } from '@/utils/urlPath'

interface UsePostDetailNavigationOptions {
  route: RouteLocationNormalizedLoaded
  router: Router
  listPage: Ref<number | undefined>
  post: Ref<Post | undefined>
  postView: ComputedRef<PostDetailViewModel | null>
}

export function usePostDetailNavigation({
  route,
  router,
  listPage,
  post,
  postView,
}: UsePostDetailNavigationOptions) {
  function buildBoardListRoute(boardUrl: string): RouteLocationRaw {
    return {
      path: `/board/${encodePathSegment(boardUrl)}/`,
      query: boardReturnQuery(route.query, listPage.value)
    }
  }

  function handleTagClick(tag: string) {
    router.push({
      path: `/tag/${encodePathSegment(tag)}`,
    })
  }

  function syncBoardListPageForDirectEntry() {
    const suggestedPage = post.value?.boardListPage
    if (
      route.name !== 'post-detail'
      || String(post.value?.postId) !== String(route.params.postId)
      || typeof suggestedPage !== 'number'
      || !Number.isSafeInteger(suggestedPage)
      || suggestedPage <= 0
      || readBoardListPage(router.options) !== undefined
      || route.query.page
      || route.query.q
      || route.query.type
      || route.query.categoryId
      || route.query.concept
    ) {
      return
    }

    listPage.value = suggestedPage
  }

  function buildEditRoute() {
    const viewModel = postView.value
    if (!viewModel) return '/'
    return `/board/${encodePathSegment(viewModel.boardUrl)}/post/${encodePathSegment(viewModel.postId)}/edit`
  }

  function goToList() {
    if (postView.value?.boardUrl) {
      router.push(buildBoardListRoute(postView.value.boardUrl))
      return
    }

    router.back()
  }

  return {
    buildBoardListRoute,
    handleTagClick,
    syncBoardListPageForDirectEntry,
    buildEditRoute,
    goToList,
  }
}

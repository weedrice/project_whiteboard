import { computed, ref, watch } from 'vue'
import type { LocationQuery, LocationQueryRaw, RouterOptions } from 'vue-router'
import {
  areQueriesEqual,
  parsePageFromQuery
} from '@/utils/routeQueryValue'
import {
  buildBoardListQueryFromSource,
  clampBoardListPage,
  createBoardListQueryParams,
  readBoardListPage,
  resolveBoardListRouteState,
  type BoardListFilterState,
  type BoardListQueryParams,
  type BoardListSearchState,
} from '@/features/board/detail/boardListStateModel'

type BoardListRoute = {
  path: string
  hash?: string
  params?: { boardUrl?: string | string[]; postId?: string | string[] }
  query: LocationQuery
}

type BoardListRouter = {
  options?: RouterOptions
  replace: (to: { path: string; hash?: string; query: LocationQueryRaw; state?: { boardListPage: number } }) => unknown
}

export function useBoardListState(route: BoardListRoute, router: BoardListRouter) {
  const page = ref(0)
  const size = ref(20)
  const searchQuery = ref('')
  const searchType = ref('TITLE_CONTENT')
  const appliedSearch = ref<BoardListSearchState | null>(null)
  const isSearching = computed(() => appliedSearch.value !== null)
  const conceptOnly = ref(false)
  const selectedCategoryId = ref<number | null>(null)
  const sort = ref('createdAt,desc')
  let skipNextPageSync = false

  const getFilterState = (): BoardListFilterState => ({
    isSearching: isSearching.value,
    searchQuery: appliedSearch.value?.q ?? '',
    searchType: appliedSearch.value?.searchType ?? 'TITLE_CONTENT',
    selectedCategoryId: selectedCategoryId.value,
    conceptOnly: conceptOnly.value,
  })

  const setPage = (nextPage: number, options?: { skipRouteSync?: boolean }) => {
    if (options?.skipRouteSync && page.value !== nextPage) {
      skipNextPageSync = true
    } else if (options?.skipRouteSync) {
      skipNextPageSync = false
    }

    page.value = nextPage
  }

  const buildListQueryFromSource = (
    sourceQuery: LocationQuery | LocationQueryRaw,
    targetPage: number,
    nextSearchState?: BoardListSearchState | null,
    nextCategoryId?: number | null,
    nextConceptOnly?: boolean
  ): LocationQueryRaw => buildBoardListQueryFromSource({
    sourceQuery,
    targetPage,
    filterState: getFilterState(),
    nextSearchState,
    nextCategoryId,
    nextConceptOnly,
  })

  const buildListQuery = (
    targetPage: number,
    nextSearchState?: BoardListSearchState | null,
    nextCategoryId?: number | null,
    nextConceptOnly?: boolean
  ) => (
    buildListQueryFromSource(route.query, targetPage, nextSearchState, nextCategoryId, nextConceptOnly)
  )

  const syncListQuery = (
    targetPage: number,
    nextSearchState?: BoardListSearchState | null,
    nextCategoryId?: number | null,
    nextConceptOnly?: boolean
  ) => {
    const embedded = !!route.params?.postId
    const query = buildListQuery(embedded ? 0 : targetPage, nextSearchState, nextCategoryId, nextConceptOnly)
    // Router navigation to the same URL is ignored. Update just this history entry.
    const history = router.options?.history
    if (embedded && history && areQueriesEqual(route.query, query)) {
      history.replace(history.location, { boardListPage: targetPage })
      return
    }
    router.replace({
      path: route.path,
      query,
      ...(route.hash && { hash: route.hash }),
      ...(embedded ? { state: { boardListPage: targetPage } } : {})
    })
  }

  const buildPaginationRoute = (targetPage: number) => ({
    path: route.path,
    query: buildListQuery(targetPage)
  })

  const queryParams = computed<BoardListQueryParams>(() => createBoardListQueryParams({
    ...getFilterState(),
    page: page.value,
    size: size.value,
    sort: sort.value,
  }))

  const resetToDefaultList = () => {
    searchQuery.value = ''
    appliedSearch.value = null
    conceptOnly.value = false
    selectedCategoryId.value = null
    setPage(0, { skipRouteSync: true })
  }

  function handleSearch() {
    const trimmedQuery = searchQuery.value.trim()
    if (!trimmedQuery) {
      clearSearch()
      return
    }

    appliedSearch.value = { q: trimmedQuery, searchType: searchType.value }
    conceptOnly.value = false
    selectedCategoryId.value = null
    setPage(0, { skipRouteSync: true })
    syncListQuery(0, {
      q: trimmedQuery,
      searchType: searchType.value
    }, null, false)
  }

  function clearSearch() {
    resetToDefaultList()
    syncListQuery(0, null, null, false)
  }

  function activateAllPostsFilter() {
    const nextSearchState = appliedSearch.value

    conceptOnly.value = false
    selectedCategoryId.value = null
    setPage(0, { skipRouteSync: true })
    syncListQuery(0, nextSearchState, null, false)
  }

  function toggleConceptPosts() {
    const nextConceptOnly = !conceptOnly.value
    conceptOnly.value = nextConceptOnly
    selectedCategoryId.value = null
    searchQuery.value = ''
    appliedSearch.value = null
    setPage(0, { skipRouteSync: true })
    syncListQuery(0, null, null, nextConceptOnly)
  }

  function toggleCategory(categoryId: number | null) {
    const nextCategoryId = selectedCategoryId.value === categoryId ? null : categoryId
    conceptOnly.value = false
    selectedCategoryId.value = nextCategoryId
    searchQuery.value = ''
    appliedSearch.value = null
    setPage(0, { skipRouteSync: true })
    syncListQuery(0, null, nextCategoryId, false)
  }

  function changeListPage(nextPage: number) {
    if (nextPage === page.value) return
    setPage(nextPage)
    if (route.params?.postId) syncListQuery(nextPage)
  }

  function handleSortChange(newSort: string) {
    if (sort.value === newSort) {
      return
    }

    sort.value = newSort
    changeListPage(0)
  }

  function handlePageChange(newPage: number, totalPages: number) {
    changeListPage(clampBoardListPage(newPage, totalPages))
  }

  function resetListState() {
    searchQuery.value = ''
    appliedSearch.value = null
    conceptOnly.value = false
    selectedCategoryId.value = null
    sort.value = 'createdAt,desc'
    setPage(0, { skipRouteSync: true })
  }

  watch([
    () => route.params?.boardUrl,
    () => route.query,
    () => route.params?.postId,
  ], ([boardUrl, newQuery, postId], [previousBoardUrl, previousQuery, previousPostId]) => {
    // Moving to a comment anchor must not reset the list below the article.
    if (postId && postId === previousPostId && boardUrl === previousBoardUrl
      && previousQuery && areQueriesEqual(newQuery, previousQuery)) return
    if (boardUrl !== previousBoardUrl) {
      // Reset board-local state before restoring the destination URL in this same watcher.
      sort.value = 'createdAt,desc'
      skipNextPageSync = false
    }
    const routeState = resolveBoardListRouteState(newQuery)
    const entryPage = postId && newQuery.page === undefined ? readBoardListPage(router.options) : undefined
    page.value = entryPage ?? routeState.page

    const normalizedQuery = buildListQueryFromSource(
      newQuery,
      routeState.page,
      routeState.searchState,
      routeState.selectedCategoryId,
      routeState.conceptOnly
    )

    if (!areQueriesEqual(newQuery, normalizedQuery)) {
      router.replace({
        path: route.path,
        ...(route.hash && { hash: route.hash }),
        query: normalizedQuery
      })
    }

    if (searchQuery.value !== routeState.routeQuery) {
      searchQuery.value = routeState.routeQuery
    }
    if (searchType.value !== routeState.routeSearchType) {
      searchType.value = routeState.routeSearchType
    }
    appliedSearch.value = routeState.searchState
    if (selectedCategoryId.value !== routeState.selectedCategoryId) {
      selectedCategoryId.value = routeState.selectedCategoryId
    }
    if (conceptOnly.value !== routeState.conceptOnly) {
      conceptOnly.value = routeState.conceptOnly
    }
  }, { immediate: true })

  watch(page, (newPage) => {
    if (skipNextPageSync) {
      skipNextPageSync = false
      return
    }
    // Embedded pagination must never manufacture ?page=N variants of a post.
    if (route.params?.postId || newPage === parsePageFromQuery(route.query.page)) {
      return
    }
    syncListQuery(newPage)
  })

  return {
    page,
    size,
    searchQuery,
    searchType,
    isSearching,
    conceptOnly,
    selectedCategoryId,
    sort,
    queryParams,
    buildPaginationRoute,
    handleSearch,
    clearSearch,
    activateAllPostsFilter,
    toggleConceptPosts,
    toggleCategory,
    handleSortChange,
    handlePageChange,
    resetListState
  }
}

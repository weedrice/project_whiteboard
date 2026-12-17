<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Compass, FileText, TrendingUp } from 'lucide-vue-next'
import { useHead } from '@unhead/vue'
import { useI18n } from 'vue-i18n'
import { getIntlLocale } from '@/utils/locale'
import { useRoute, useRouter } from 'vue-router'
import ErrorState from '@/components/common/ui/ErrorState.vue'
import BaseSegmentedControl from '@/components/common/ui/BaseSegmentedControl.vue'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import HomeBoardStrip from '@/components/home/HomeBoardStrip.vue'
import HomeAttendancePanel from '@/components/home/HomeAttendancePanel.vue'
import HomeLandingSkeleton from '@/components/home/HomeLandingSkeleton.vue'
import HomePostCard from '@/components/home/HomePostCard.vue'
import HomeActivityList from '@/components/home/HomeActivityList.vue'
import HomePersonalFeed from '@/components/home/HomePersonalFeed.vue'
import PullToRefresh from '@/components/common/ui/PullToRefresh.vue'
import { useHomeLanding } from '@/composables/useHomeLanding'
import { useAuthStore } from '@/stores/auth'
import type { HomeLandingPeriod } from '@/types'
import {
  createHomeStatsCards,
  createHomeTrendingPeriods,
  filterHomePostsExcludingHero,
  getHomeBoardStrip,
  selectHomeHeroPost,
} from '@/views/home/homeFeedModel'

const { t, locale } = useI18n()
const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const attendancePanelRef = ref<InstanceType<typeof HomeAttendancePanel> | null>(null)
const personalFeedRef = ref<InstanceType<typeof HomePersonalFeed> | null>(null)
const homeTitle = computed(() => t('common.appName'))

type HomeView = 'recommended' | 'feed'

const activeHomeView = computed<HomeView>(() => (
  authStore.isAuthenticated && route.query.view === 'feed' ? 'feed' : 'recommended'
))
const homeViewOptions = computed(() => [
  {
    value: 'recommended',
    label: t('home.views.recommended'),
    id: 'home-recommended-tab',
    controls: 'home-recommended-panel',
  },
  {
    value: 'feed',
    label: t('home.views.personal'),
    id: 'home-personal-feed-tab',
    controls: 'home-personal-feed-panel',
  },
])

function setHomeView(view: HomeView) {
  const query = { ...route.query }
  if (view === 'feed') query.view = 'feed'
  else delete query.view
  void router.push({ name: route.name ?? 'home', query })
}

watch(() => authStore.isAuthenticated, (isAuthenticated) => {
  if (isAuthenticated || route.query.view !== 'feed') return
  const query = { ...route.query }
  delete query.view
  void router.replace({ name: route.name ?? 'home', query })
}, { immediate: true })

const {
  featured,
  editorPicks,
  trending,
  liveActivity,
  spotlightBoards,
  stats,
  selectedPeriod,
  setPeriod,
  isLoading,
  isFetching,
  isError,
  isBoardsLoading,
  isBoardsError,
  refetch,
} = useHomeLanding()

async function refreshActiveHomeView() {
  if (activeHomeView.value === 'feed') {
    await personalFeedRef.value?.refresh()
    return
  }
  await Promise.all([refetch(), attendancePanelRef.value?.refresh()])
}

const heroPost = computed(() => selectHomeHeroPost(featured.value, editorPicks.value, trending.value, liveActivity.value))
const heroPostId = computed(() => heroPost.value?.postId ?? null)
const visibleTrending = computed(() => filterHomePostsExcludingHero(trending.value, heroPostId.value))
const visibleLiveActivity = computed(() => filterHomePostsExcludingHero(liveActivity.value, heroPostId.value))
const hasSidebar = computed(() => visibleLiveActivity.value.length > 0 || authStore.isAuthenticated)
const boardStrip = computed(() => getHomeBoardStrip(spotlightBoards.value))
const isLatestFallback = computed(() => !!heroPost.value && !featured.value && !editorPicks.value.length && !trending.value.length)
const numberFormatter = computed(() => new Intl.NumberFormat(getIntlLocale(locale.value)))
const formatNumber = (value: number) => numberFormatter.value.format(value)

const siteStatsCards = computed(() => createHomeStatsCards(stats.value, {
  postsToday: t('home.landing.statsCards.postsToday'),
  postsTodayDeltaVsYesterday: t('home.landing.statsCards.postsTodayDeltaVsYesterday', { value: '{value}' }),
  noComparisonData: t('home.landing.statsCards.noComparisonData'),
  activeBoards: t('home.landing.statsCards.activeBoards'),
  activeBoardsMeta: t('home.landing.statsCards.activeBoardsMeta'),
  newMembers: t('home.landing.statsCards.newMembers'),
  newMembersMeta: t('home.landing.statsCards.newMembersMeta'),
  comments: t('home.landing.statsCards.comments'),
  commentsMeta: t('home.landing.statsCards.commentsMeta'),
  postViewsToday: t('home.landing.statsCards.postViewsToday'),
  postLikesToday: t('home.landing.statsCards.postLikesToday'),
  publicPostsMeta: t('home.landing.statsCards.publicPostsMeta'),
}, formatNumber))

const trendingPeriods = computed<{ value: HomeLandingPeriod; label: string }[]>(() => createHomeTrendingPeriods({
  last24Hours: t('home.landing.trendingPeriods.last24Hours'),
  last7Days: t('home.landing.trendingPeriods.last7Days'),
  last30Days: t('home.landing.trendingPeriods.last30Days'),
}))

useHead({
  titleTemplate: '%s',
  title: homeTitle,
  meta: [
    {
      name: 'description',
      content: computed(() => t('home.landing.seoDescription', { appName: t('common.appName') })),
    },
    {
      property: 'og:title',
      content: computed(() => t('common.appName')),
    },
    {
      property: 'og:description',
      content: computed(() => t('home.landing.seoDescription', { appName: t('common.appName') })),
    },
  ],
})
</script>

<template>
  <PullToRefresh :refresh="refreshActiveHomeView">
    <div class="space-y-6 pb-8">
      <h1 class="sr-only">{{ $t('home.landing.curatedToday') }}</h1>

      <BaseSegmentedControl
        v-if="authStore.isAuthenticated"
        :model-value="activeHomeView"
        :options="homeViewOptions"
        :label="$t('home.views.label')"
        variant="underline"
        selection-mode="tab"
        @update:model-value="setHomeView($event as HomeView)"
      />

      <div
        v-if="activeHomeView === 'recommended'"
        id="home-recommended-panel"
        :role="authStore.isAuthenticated ? 'tabpanel' : undefined"
        :aria-labelledby="authStore.isAuthenticated ? 'home-recommended-tab' : undefined"
        class="space-y-8 sm:space-y-10"
      >
        <HomeLandingSkeleton v-if="isLoading" />
        <ErrorState
          v-else-if="isError"
          title-tag="h2"
          :message="$t('common.messages.loadFailed')"
          :show-retry="true"
          @retry="refetch"
        />

        <template v-else>
          <div
            class="nv-home-hero"
            :class="{ 'nv-home-hero-split': heroPost && hasSidebar }"
          >
            <section class="min-w-0 space-y-4">
              <div class="flex flex-wrap items-center justify-between gap-2">
                <div class="nv-home-heading flex items-center gap-2" aria-hidden="true">
                  <Compass class="h-5 w-5 text-[var(--nv-accent)] max-[359px]:hidden" aria-hidden="true" />
                  {{ $t('home.landing.curatedToday') }}
                </div>
                <BaseSegmentedControl
                  class="max-[359px]:[&>button]:px-1.5 max-[359px]:[&>button]:tracking-normal"
                  :model-value="selectedPeriod"
                  :options="trendingPeriods"
                  :label="$t('home.landing.trendingNow')"
                  variant="pill"
                  :disabled="isFetching"
                  @update:model-value="setPeriod($event as HomeLandingPeriod)"
                />
              </div>

              <HomePostCard
                v-if="heroPost"
                :post="heroPost"
                :is-latest="isLatestFallback"
                variant="featured"
              />
              <div v-else-if="!visibleLiveActivity.length" class="nv-home-empty">
                <FileText class="mb-3 h-7 w-7 text-[var(--nv-accent)]" aria-hidden="true" />
                <p class="text-lg font-semibold text-[var(--nv-ink)]">
                  {{ isFetching ? $t('home.landing.featuredLoading') : $t('home.landing.emptyTitle') }}
                </p>
                <template v-if="!isFetching">
                  <p class="mt-2 text-sm leading-6 text-[var(--nv-muted)]">
                    {{ $t('home.landing.emptyDescription') }}
                  </p>
                  <div class="mt-5 flex flex-wrap gap-2">
                    <BaseButton to="/boards/">{{ $t('home.landing.emptySecondaryAction') }}</BaseButton>
                    <BaseButton to="/board/create" variant="secondary">
                      {{ $t('home.landing.emptyPrimaryAction') }}
                    </BaseButton>
                  </div>
                </template>
              </div>
            </section>

            <div v-show="hasSidebar" class="min-w-0 space-y-5">
              <HomeAttendancePanel ref="attendancePanelRef" />
              <section v-if="visibleLiveActivity.length">
                <h2 class="nv-home-heading flex min-h-9 items-center">{{ $t('home.landing.liveActivityTitle') }}</h2>
                <HomeActivityList :posts="visibleLiveActivity" />
              </section>
            </div>
          </div>

          <HomeBoardStrip
            :boards="boardStrip"
            :is-loading="isBoardsLoading"
            :is-error="isBoardsError"
            :aria-busy="isFetching ? 'true' : 'false'"
          />

          <section v-if="visibleTrending.length" class="space-y-4">
            <h2 class="nv-home-heading flex items-center gap-2">
              <TrendingUp class="h-5 w-5 text-[var(--nv-accent)]" aria-hidden="true" />
              {{ $t('home.landing.trendingNow') }}
            </h2>
            <div class="grid gap-x-8 gap-y-4 lg:grid-cols-2">
              <HomePostCard
                v-for="post in visibleTrending"
                :key="post.postId"
                :post="post"
                variant="trending"
              />
            </div>
          </section>

          <section class="border-t border-[var(--nv-line)] pt-5">
            <div class="flex flex-wrap items-center gap-x-4 gap-y-2 text-xs text-[var(--nv-muted)]">
              <h2 id="home-site-stats-label" class="text-sm font-semibold text-[var(--nv-ink-soft)]">
                {{ $t('home.landing.siteStats') }}
              </h2>
              <span class="flex items-center gap-1.5">
                <span class="h-1.5 w-1.5 rounded-full bg-[var(--nv-accent)]" aria-hidden="true" />
                {{ $t('home.landing.online') }} {{ formatNumber(stats.onlineCount) }}
              </span>
              <span>{{ $t('home.landing.totalPosts') }} {{ formatNumber(stats.postCount) }}</span>
            </div>
            <div role="group" aria-labelledby="home-site-stats-label" class="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
              <article v-for="card in siteStatsCards" :key="card.label" class="text-xs text-[var(--nv-muted)]">
                <p class="flex flex-wrap items-baseline gap-x-2">
                  {{ card.label }}
                  <strong class="text-sm tabular-nums text-[var(--nv-ink-soft)]">{{ card.value }}</strong>
                </p>
                <p class="mt-0.5">{{ card.meta }}</p>
              </article>
            </div>
          </section>
        </template>
      </div>

      <HomePersonalFeed v-else ref="personalFeedRef" />
    </div>
  </PullToRefresh>
</template>

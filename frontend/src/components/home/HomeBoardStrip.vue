<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ChevronRight } from 'lucide-vue-next'
import UserAvatar from '@/components/common/ui/UserAvatar.vue'
import { getOptimizedBoardIconUrl } from '@/utils/image'
import { getIntlLocale } from '@/utils/locale'
import type { BoardListItem } from '@/types'
import { encodePathSegment } from '@/utils/urlPath'

defineProps<{
  boards: BoardListItem[]
  isLoading: boolean
  isError: boolean
}>()

const { t, locale } = useI18n()
const numberFormatter = computed(() => new Intl.NumberFormat(getIntlLocale(locale.value)))
const iconColors = [
  'bg-[var(--nv-accent-bg)] text-[var(--nv-accent)]',
  'bg-[var(--nv-success-bg)] text-[var(--nv-success-text)]',
  'bg-[var(--nv-warning-bg)] text-[var(--nv-warning-text)]',
  'bg-[var(--nv-danger-bg)] text-[var(--nv-danger-text)]',
]

function iconInitial(board: BoardListItem) {
  // UserAvatar takes one UTF-16 code unit, so skip emoji and other multi-unit characters.
  return Array.from(board.boardName).find(char => char.length === 1 && /[\p{L}\p{N}]/u.test(char)) ?? board.boardUrl
}
</script>

<template>
  <section class="min-w-0 space-y-2">
    <div class="flex items-center justify-between gap-3">
      <h2 class="nv-home-heading">{{ t('home.landing.topBoards') }}</h2>
      <RouterLink
        to="/boards/"
        class="nv-hover-link nv-focus-ring nv-press-surface inline-flex min-h-11 shrink-0 cursor-pointer items-center gap-1 rounded-md text-sm font-medium text-[var(--nv-accent)]"
      >
        {{ t('common.viewAll') }}
        <ChevronRight class="size-4" aria-hidden="true" />
      </RouterLink>
    </div>

    <p v-if="isLoading" role="status" class="py-4 text-sm text-[var(--nv-muted)]">
      {{ t('home.landing.loadingBoards') }}
    </p>
    <ul v-else-if="boards.length" class="-mx-2 flex snap-x gap-2 overflow-x-auto overscroll-x-contain [scrollbar-width:thin]">
      <li v-for="board in boards" :key="board.boardId" class="max-w-60 min-w-36 flex-1 snap-start">
        <RouterLink
          :to="`/board/${encodePathSegment(board.boardUrl)}/`"
          class="nv-hover-surface nv-press-surface group flex h-full cursor-pointer items-center gap-2.5 rounded-xl p-2 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-[var(--nv-focus)]"
        >
          <UserAvatar
            :image-url="getOptimizedBoardIconUrl(board.iconUrl)"
            :name="iconInitial(board)"
            alt=""
            aria-hidden="true"
            size-class="size-10"
            fallback-class="text-lg font-semibold"
            :class="iconColors[board.boardId % iconColors.length]"
          />
          <div class="min-w-0">
            <p class="line-clamp-2 text-body-compact leading-5 font-semibold wrap-anywhere text-[var(--nv-ink)] group-hover:text-[var(--nv-accent)]" :title="board.boardName">
              {{ board.boardName }}
            </p>
            <p class="mt-0.5 text-xs wrap-anywhere text-[var(--nv-muted)] tabular-nums">
              {{ t('home.landing.posts') }} {{ numberFormatter.format(board.postCount ?? 0) }}
            </p>
          </div>
        </RouterLink>
      </li>
    </ul>
    <p v-else class="py-4 text-sm text-[var(--nv-muted)]">
      {{ isError ? t('home.landing.boardsUnavailable') : t('home.landing.emptyBoards') }}
    </p>
  </section>
</template>

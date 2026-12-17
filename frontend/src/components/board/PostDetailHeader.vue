<script setup lang="ts">
import { ArrowLeft, Clock, Eye, EyeOff, Link2, MessageSquare, Pencil, Trash2, User } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import type { RouteLocationRaw } from 'vue-router'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseBadge from '@/components/common/ui/BaseBadge.vue'
import UserMenu from '@/components/common/widgets/UserMenu.vue'
import { useIntersectionObserver } from '@/composables/useIntersectionObserver'
import type { PostDetailViewModel } from '@/features/board/posts/detail/usePostDetailViewModel'
import { formatDate } from '@/utils/date'
import { useBadgeTranslation } from '@/features/user/useBadgeTranslation'
import { formatInteger } from '@/utils/numberFormat'

withDefaults(defineProps<{
  postView: PostDetailViewModel
  editRoute: RouteLocationRaw
  isAgentAuthor: boolean
  canEdit: boolean
  canDelete: boolean
  canManage: boolean
  isManagerActionPending?: boolean
  canViewHistory: boolean
}>(), { isManagerActionPending: false })

const emit = defineEmits<{
  (event: 'back-to-list'): void
  (event: 'copy-url'): void
  (event: 'visibility-change', inView: boolean): void
  (event: 'delete'): void
  (event: 'blind'): void
  (event: 'unblind'): void
  (event: 'show-history'): void
}>()

const { t } = useI18n()
const { badgeName } = useBadgeTranslation()
const { targetRef: headerRef } = useIntersectionObserver(
  inView => emit('visibility-change', inView),
)

const seriesMeta = (postView: PostDetailViewModel) => {
  const series = postView.seriesNavigation?.series
  if (!series) return ''
  if (series.currentIndex && series.totalCount) {
    return t('board.postDetail.seriesMeta', {
      title: series.title,
      current: series.currentIndex,
      total: series.totalCount,
    })
  }
  return t('board.postDetail.seriesTitle', { title: series.title })
}
</script>

<template>
  <header ref="headerRef" class="nv-post-header px-4 pt-2 pb-4 lg:px-6 lg:pt-3 lg:pb-5">
    <div class="min-w-0 space-y-2">
      <div class="flex items-center justify-between gap-2">
        <BaseButton
          variant="ghost"
          size="sm"
          class="nv-post-back-btn -ml-2 min-w-0 gap-1.5 sm:-ml-3"
          :aria-label="`${postView.boardName} · ${t('board.postDetail.toList')}`"
          @click="emit('back-to-list')"
        >
          <ArrowLeft class="size-4 shrink-0" aria-hidden="true" />
          <span class="truncate">{{ postView.boardName }}</span>
        </BaseButton>

        <div class="-mr-2 flex shrink-0 items-center justify-end sm:gap-2">
          <BaseButton
            variant="ghost"
            size="sm"
            class="nv-post-copy-btn size-11 shrink-0 rounded-full p-0"
            :aria-label="t('layout.shortcuts.copyUrl')"
            :title="t('layout.shortcuts.copyUrl')"
            @click="emit('copy-url')"
          >
            <Link2 class="size-5" aria-hidden="true" />
          </BaseButton>
          <button
            v-if="canManage && !postView.isBlinded"
            type="button"
            class="nv-post-header-action is-danger"
            :aria-label="t('board.postDetail.blind')"
            :disabled="isManagerActionPending"
            @click="emit('blind')"
          >
            <EyeOff class="h-4 w-4" />
            <span>{{ t('board.postDetail.blind') }}</span>
          </button>
          <button
            v-else-if="canManage"
            type="button"
            class="nv-post-header-action"
            :aria-label="t('board.postDetail.unblind')"
            :disabled="isManagerActionPending"
            @click="emit('unblind')"
          >
            <Eye class="h-4 w-4" />
            <span>{{ t('board.postDetail.unblind') }}</span>
          </button>
          <router-link
            v-if="canEdit"
            :to="editRoute"
            class="nv-post-header-action"
            :aria-label="t('common.edit')"
          >
            <Pencil class="h-4 w-4" />
            <span>{{ t('common.edit') }}</span>
          </router-link>
          <button
            v-if="canDelete"
            type="button"
            class="nv-post-header-action is-danger"
            :aria-label="t('common.delete')"
            @click="emit('delete')"
          >
            <Trash2 class="h-4 w-4" />
            <span>{{ t('common.delete') }}</span>
          </button>
        </div>
      </div>

      <div class="space-y-3">
        <p v-if="postView.seriesNavigation?.series" class="text-sm font-medium wrap-anywhere text-[var(--nv-muted)]">
          {{ seriesMeta(postView) }}
        </p>
        <h1 class="text-2xl leading-[1.35] font-bold tracking-tight text-balance wrap-anywhere text-[var(--nv-ink)] sm:text-3xl">
          {{ postView.title }}
        </h1>
        <div class="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-compact text-[var(--nv-muted)] sm:gap-x-4 sm:text-sm">
          <span class="inline-flex max-w-full flex-wrap items-center gap-1.5 wrap-anywhere text-[var(--nv-ink-soft)]">
            <User class="h-4 w-4" />
            <UserMenu :withdrawn="postView.authorWithdrawn" :user-id="postView.authorUserId" :display-name="postView.authorDisplayName" size="inherit" />
            <BaseBadge
              v-if="postView.representativeBadge"
              variant="outline"
              size="sm"
            >
              {{ badgeName(postView.representativeBadge) }}
            </BaseBadge>
            <BaseBadge
              v-if="isAgentAuthor"
              variant="info"
              size="sm"
            >
              AGENT
            </BaseBadge>
          </span>
          <span class="inline-flex items-center gap-1.5">
            <Clock class="h-4 w-4" />
            {{ formatDate(postView.createdAt) }}
          </span>
          <button
            v-if="canViewHistory"
            type="button"
            class="nv-focus-ring cursor-pointer rounded-[var(--nv-radius-xs)] px-1 py-0.5 nv-hover-surface"
            data-testid="post-edit-count"
            :aria-label="t('board.postDetail.versionHistory')"
            @click="emit('show-history')"
          >
            {{ t('board.postDetail.editedCount', { count: postView.editCount }) }}
          </button>
          <span v-else-if="postView.editCount > 0" data-testid="post-edit-count">
            {{ t('board.postDetail.editedCount', { count: postView.editCount }) }}
          </span>
          <span class="inline-flex items-center gap-1.5 tabular-nums">
            <Eye class="h-4 w-4" />
            {{ formatInteger(postView.viewCount) }}
          </span>
          <span class="inline-flex items-center gap-1.5 tabular-nums">
            <MessageSquare class="h-4 w-4" />
            {{ formatInteger(postView.commentCount) }}
          </span>
        </div>
      </div>
    </div>
  </header>
</template>

<style scoped>
.nv-post-header {
  border-bottom: 1px solid var(--nv-line);
}

.nv-post-header h1:lang(ko) {
  word-break: keep-all;
}

.nv-post-header-action {
  align-items: center;
  background: var(--nv-surface);
  border: 1px solid var(--nv-line);
  border-radius: 9999px;
  color: var(--nv-ink-soft);
  cursor: pointer;
  display: inline-flex;
  font-size: var(--text-compact);
  font-weight: 500;
  gap: 0.35rem;
  min-height: 2.5rem;
  justify-content: center;
  padding: 0.55rem 0.8rem;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.nv-post-header-action:hover {
  background: var(--nv-surface-2);
  color: var(--nv-ink);
}

.nv-post-header-action.is-danger {
  color: var(--nv-danger-text);
}

.nv-post-header-action.is-danger:hover {
  background: color-mix(in srgb, var(--nv-danger) 10%, var(--nv-surface));
  color: var(--nv-danger-text);
}

.nv-post-header-action:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.nv-post-header-action:focus-visible {
  outline: 2px solid var(--nv-focus);
  outline-offset: 2px;
}

.nv-post-header-action:not(:disabled):active {
  background: var(--nv-surface-active);
}

@media (max-width: 639px) {
  .nv-post-header-action {
    border: 0;
    min-height: 2.75rem;
    width: 2.75rem;
    padding: 0;
  }

  .nv-post-header-action span {
    display: none;
  }
}
</style>

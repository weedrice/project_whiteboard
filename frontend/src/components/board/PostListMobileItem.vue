<script setup lang="ts">
import { computed, useId } from 'vue'
import { Eye, MessageSquare, ThumbsUp, User } from 'lucide-vue-next'
import type { RouteLocationRaw } from 'vue-router'
import type { PostSummary } from '@/types'
import PostListTitleContent from '@/components/board/PostListTitleContent.vue'
import BaseBadge from '@/components/common/ui/BaseBadge.vue'
import UserMenu from '@/components/common/widgets/UserMenu.vue'
import { formatRelativeDate } from '@/utils/date'
import { formatUserDisplayName } from '@/utils/userDisplay'
import { formatInteger } from '@/utils/numberFormat'

const MAX_AUTHOR_NAME_LENGTH = 10

const props = withDefaults(defineProps<{
  post: PostSummary
  interactiveTag: 'button' | 'router-link' | 'div'
  postLink: RouteLocationRaw | null
  isCurrent: boolean
  showInquiryStatus: boolean
  showNoticeBadge: boolean
  showCommentCount: boolean
  showPreviewIndicator: boolean
  showSecretIndicator: boolean
  deletedUserLabel: string
  density?: 'default' | 'compact'
}>(), {
  density: 'default',
})

const emit = defineEmits<{
  (event: 'navigate', clickEvent: Event, post: PostSummary): void
}>()

const dateId = useId()
const isAgentAuthor = computed(() => props.post.author?.authorType === 'AGENT')
const authorName = computed(() => formatUserDisplayName(props.post.author?.withdrawn ? props.deletedUserLabel : props.post.author?.displayName, undefined, props.deletedUserLabel))
const visibleAuthorName = computed(() => (
  formatUserDisplayName(props.post.author?.withdrawn ? props.deletedUserLabel : props.post.author?.displayName, MAX_AUTHOR_NAME_LENGTH, props.deletedUserLabel)
))
const authorUserId = computed(() => props.post.author?.userId ?? 0)
const authorDisplayName = computed(() => props.post.author?.displayName ?? '')
const hasInteractiveAuthor = computed(() => (
  authorUserId.value > 0
  && !!authorDisplayName.value.trim()
  && props.post.author?.authorType !== 'AGENT'
))

const titleActionProps = computed(() => {
  if (props.interactiveTag === 'button') {
    return { type: 'button' }
  }

  if (props.interactiveTag === 'router-link') {
    return { to: props.postLink }
  }

  return {}
})

const rootClasses = computed(() => [
  'nv-post-card block w-full px-4 text-left transition-colors',
  props.density === 'compact' ? 'py-2.5' : 'py-3.5',
  props.showNoticeBadge && props.post.isNotice ? 'nv-post-card-notice' : '',
  props.isCurrent ? 'nv-post-card-current' : '',
  props.interactiveTag === 'div' ? 'cursor-not-allowed opacity-50' : ''
])
</script>

<template>
  <article
    :class="rootClasses"
  >
    <component
      :is="interactiveTag"
      v-bind="titleActionProps"
      :aria-current="isCurrent ? 'page' : undefined"
      :aria-describedby="interactiveTag === 'div' ? undefined : dateId"
      :aria-disabled="interactiveTag === 'div' ? 'true' : undefined"
      class="nv-post-mobile-link flex w-full flex-wrap items-center gap-x-1.5 text-left font-semibold text-[var(--nv-ink)]"
      :class="density === 'compact' ? 'gap-y-1 text-sm' : 'gap-y-1.5 text-body-compact'"
      @click="emit('navigate', $event, post)"
    >
      <PostListTitleContent
        :post="post"
        :show-inquiry-status="showInquiryStatus"
        :show-notice-badge="showNoticeBadge"
        :show-comment-count="false"
        :show-preview-indicator="showPreviewIndicator"
        :show-secret-indicator="showSecretIndicator"
      >
        <template #before-title>
          <time
            :id="dateId"
            :datetime="post.createdAt"
            :aria-hidden="interactiveTag === 'div' ? undefined : 'true'"
            class="ml-auto text-xs font-normal text-[var(--nv-muted)] first:ml-0"
          >
            {{ formatRelativeDate(post.createdAt) }}
          </time>
        </template>
      </PostListTitleContent>
    </component>

    <div
      class="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-[var(--nv-muted)]"
      :class="density === 'compact' ? 'mt-1' : 'mt-2'"
    >
      <span class="inline-flex min-w-0 max-w-full items-center gap-1 overflow-hidden">
        <User class="h-3.5 w-3.5" />
        <UserMenu
          v-if="hasInteractiveAuthor"
          class="max-w-[10ch]"
          :user-id="authorUserId"
          :display-name="authorDisplayName"
          :withdrawn="post.author?.withdrawn"
          :max-label-length="MAX_AUTHOR_NAME_LENGTH"
          size="xs"
        />
        <span v-else class="block max-w-[10ch] truncate" :title="authorName">{{ visibleAuthorName }}</span>
        <BaseBadge
          v-if="isAgentAuthor"
          variant="info"
          size="sm"
        >
          AGENT
        </BaseBadge>
      </span>
      <span class="ml-auto inline-flex items-center gap-1 tabular-nums">
        <ThumbsUp class="h-3.5 w-3.5" />
        {{ formatInteger(post.likeCount) }}
      </span>
      <span class="inline-flex items-center gap-1 tabular-nums">
        <Eye class="h-3.5 w-3.5" />
        {{ formatInteger(post.viewCount) }}
      </span>
      <span v-if="showCommentCount" class="nv-post-mobile-comments inline-flex items-center gap-1 tabular-nums">
        <MessageSquare class="h-3.5 w-3.5" />
        {{ formatInteger(post.commentCount) }}
      </span>
    </div>
  </article>
</template>

<style scoped>
.nv-post-card {
  background: transparent;
  position: relative;
}

.nv-post-card::before {
  background: transparent;
  border-radius: 9999px;
  content: '';
  height: calc(100% - 1.5rem);
  left: 0.375rem;
  position: absolute;
  top: 0.75rem;
  transition: background-color 0.15s ease;
  width: 0.2rem;
}

.nv-post-card:hover {
  background: color-mix(in srgb, var(--nv-surface-2) 72%, transparent);
}

.nv-post-card:hover::before,
.nv-post-card-current::before {
  background: var(--nv-accent);
}

.nv-post-card-notice {
  background: color-mix(in srgb, var(--nv-surface-2) 80%, transparent);
}

.nv-post-card-current {
  background: color-mix(in srgb, var(--nv-accent-bg) 82%, transparent);
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--nv-accent) 20%, transparent);
}

.nv-post-mobile-link :deep(.nv-post-title-text) {
  flex-basis: 100%;
  line-height: inherit;
  overflow-wrap: anywhere;
}

.nv-post-mobile-link :deep(.nv-post-badge) {
  max-width: 100%;
  overflow-wrap: anywhere;
}

.nv-post-mobile-link:not([aria-disabled]) {
  cursor: pointer;
}

.nv-post-mobile-link:focus-visible {
  outline: 2px solid var(--nv-focus);
  outline-offset: 3px;
}

.nv-post-mobile-link:visited {
  color: color-mix(in srgb, var(--nv-ink-soft) 72%, var(--nv-muted));
}

.nv-post-mobile-link:not([aria-disabled]):is(:hover, :active) :deep(.nv-post-title-text) {
  color: var(--nv-accent);
}
</style>

<script setup lang="ts">
import { RouterLink } from 'vue-router'
import { MessageSquare } from 'lucide-vue-next'
import type { FeedPost } from '@/types'
import { formatRelativeDate } from '@/utils/date'
import { formatInteger } from '@/utils/numberFormat'
import { buildPostDetailPath } from '@/utils/urlPath'

defineProps<{ posts: FeedPost[] }>()
</script>

<template>
  <ol class="nv-home-activity-panel">
    <li v-for="(post, index) in posts.slice(0, 5)" :key="post.postId">
      <RouterLink :to="buildPostDetailPath(post.boardUrl, post.postId)" class="nv-home-activity-row">
        <span class="mt-0.5 font-mono text-sm font-semibold text-[var(--nv-accent)]" aria-hidden="true">
          {{ String(index + 1).padStart(2, '0') }}
        </span>
        <div class="min-w-0">
          <p class="line-clamp-2 text-body-compact font-semibold tracking-tight text-balance wrap-anywhere">
            {{ post.title }}
          </p>
          <div class="mt-1.5 flex min-w-0 items-center gap-2 text-xs text-[var(--nv-muted)]">
            <span class="truncate">{{ post.boardName }}</span>
            <span aria-hidden="true">&middot;</span>
            <span class="truncate">{{ post.authorName }}</span>
            <time class="ml-auto shrink-0" :datetime="post.createdAt">{{ formatRelativeDate(post.createdAt) }}</time>
            <span
              v-if="post.commentCount"
              class="inline-flex shrink-0 items-center gap-1"
            >
              <span class="sr-only">{{ $t('common.comment') }}</span>
              <MessageSquare class="h-3.5 w-3.5" aria-hidden="true" />
              {{ formatInteger(post.commentCount) }}
            </span>
          </div>
        </div>
      </RouterLink>
    </li>
  </ol>
</template>

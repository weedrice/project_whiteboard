<script setup lang="ts">
import { Image as ImageIcon, Lock } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import type { PostSummary } from '@/types'
import { isDefaultCategory } from '@/utils/board'
import { formatInteger } from '@/utils/numberFormat'

const props = withDefaults(defineProps<{
  post: PostSummary
  truncateTitle?: boolean
  showNoticeBadge?: boolean
  showCommentCount?: boolean
  showPreviewIndicator?: boolean
  showSecretIndicator?: boolean
  showInquiryStatus?: boolean
}>(), {
  truncateTitle: false,
  showNoticeBadge: true,
  showCommentCount: true,
  showPreviewIndicator: true,
  showSecretIndicator: true,
  showInquiryStatus: false
})

const { t } = useI18n()

const hasPreviewImage = (post: PostSummary) => (
  Boolean(post.thumbnailUrl) || post.hasImage
)

</script>

<template>
  <span
    v-if="post.category && !isDefaultCategory(post.category)"
    class="nv-post-badge nv-post-badge-category"
  >
    {{ post.category.name }}
  </span>
  <span v-if="showNoticeBadge && post.isNotice" class="nv-post-badge nv-post-badge-notice">
    {{ $t('common.notice') }}
  </span>
  <span
    v-if="showSecretIndicator && post.isSecret"
    class="inline-flex flex-shrink-0 items-center text-[var(--nv-warning-text)]"
    :title="t('board.writePost.secret')"
  >
    <Lock class="h-4 w-4" />
  </span>
  <span v-if="showPreviewIndicator && hasPreviewImage(post)" class="inline-flex flex-shrink-0 items-center text-[var(--nv-muted)]">
    <ImageIcon class="h-4 w-4" />
  </span>
  <span
    v-if="typeof post.inquiryAnswered === 'boolean' && props.showInquiryStatus"
    class="nv-post-badge"
    :class="post.inquiryAnswered ? 'nv-post-badge-success' : 'nv-post-badge-warn'"
  >
    {{ post.inquiryAnswered ? t('board.inquiryStatus.answered') : t('board.inquiryStatus.pending') }}
  </span>
  <slot name="before-title" />
  <span :class="['nv-post-title-text', truncateTitle ? 'truncate' : 'min-w-0 flex-1 break-words']">
    {{ post.title }}
  </span>
  <span v-if="showCommentCount && post.commentCount > 0" class="nv-post-comment-count flex-shrink-0 text-[var(--nv-accent)]">
    [{{ formatInteger(post.commentCount) }}]
  </span>
</template>

<style scoped>
.nv-post-badge {
  align-items: center;
  align-self: center;
  border-radius: 9999px;
  display: inline-flex;
  flex-shrink: 0;
  font-size: var(--text-micro);
  font-weight: 700;
  justify-content: center;
  letter-spacing: 0.02em;
  line-height: 1;
  min-height: 1.35rem;
  padding: 0.15rem 0.55rem;
  vertical-align: middle;
}

.nv-post-badge-category {
  background: color-mix(in srgb, var(--nv-surface-2) 70%, transparent);
  border: 1px solid var(--nv-line);
  color: var(--nv-ink-soft);
}

.nv-post-badge-notice {
  background: var(--nv-danger-bg);
  border: 1px solid var(--nv-danger-border);
  color: var(--nv-danger-text);
}

.nv-post-badge-success {
  background: var(--nv-success-bg);
  border: 1px solid var(--nv-success-border);
  color: var(--nv-success-text);
}

.nv-post-badge-warn {
  background: var(--nv-warning-bg);
  border: 1px solid var(--nv-warning-border);
  color: var(--nv-warning-text);
}

.nv-post-title-text,
.nv-post-comment-count {
  font-variant-numeric: tabular-nums;
  line-height: 1.35;
}
</style>

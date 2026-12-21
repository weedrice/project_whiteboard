<script setup lang="ts">
import BaseInput from '@/components/common/ui/BaseInput.vue'
import PostDraftStatusPanel from '@/components/board/PostDraftStatusPanel.vue'
import PostTags from '@/components/tag/PostTags.vue'
import type { DraftActionId, DraftPresentation } from '@/features/board/posts/draft/postDraftContracts'

defineProps<{
  tags: string[]
  hideTags?: boolean
  draftPresentation: DraftPresentation
  scheduledAt: string
  showScheduler: boolean
}>()

defineEmits<{
  'update:tags': [tags: string[]]
  draftAction: [action: DraftActionId]
  'update:scheduledAt': [value: string]
}>()
</script>

<template>
  <aside class="min-w-0 space-y-4 lg:sticky lg:top-24 lg:self-start">
    <section v-if="!hideTags" class="nv-compose-side-card rounded-2xl border border-[var(--nv-line)] p-4">
      <label for="post-tags-input" class="mb-2 block text-sm font-medium text-[var(--nv-ink)]">
        {{ $t('common.tags') }}
      </label>
      <PostTags
        :model-value="tags"
        input-id="post-tags-input"
        @update:model-value="$emit('update:tags', $event)"
      />
    </section>

    <PostDraftStatusPanel
      :presentation="draftPresentation"
      @action="$emit('draftAction', $event)"
    />

    <section
      v-if="showScheduler"
      class="nv-compose-side-card rounded-2xl border border-[var(--nv-line)] p-4"
    >
      <BaseInput
        id="scheduled-at"
        type="datetime-local"
        :model-value="scheduledAt"
        :label="$t('board.writePost.scheduleAt')"
        input-class="h-10"
        @update:model-value="$emit('update:scheduledAt', String($event))"
      />
      <p class="mt-2 text-xs nv-text-subtle">{{ $t('board.writePost.scheduleHelp') }}</p>
    </section>
  </aside>
</template>

<style scoped>
.nv-compose-side-card {
  background: color-mix(in srgb, var(--nv-surface) 94%, transparent);
}
</style>

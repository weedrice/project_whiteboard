<script setup lang="ts">
import { Eye, X } from 'lucide-vue-next'
import BaseButton from '@/components/common/ui/BaseButton.vue'

defineProps<{
  pageTitle: string
  boardLabel: string
  hideBoardLabel?: boolean
  hidePreview?: boolean
  isSubmitting: boolean
  submitLabel: string
  submitDisabled?: boolean
}>()

defineEmits<{
  cancel: []
  preview: []
  submit: []
}>()
</script>

<template>
  <div class="nv-compose-header">
    <div class="min-w-0">
      <h1 class="w-fit max-w-full truncate text-base font-semibold tracking-[-0.04em] text-[var(--nv-ink)] focus-visible:outline-none focus-visible:shadow-[inset_0_-2px_var(--nv-focus)] sm:text-2xl">
        {{ pageTitle }}
      </h1>
      <p
        v-if="!hideBoardLabel"
        class="nv-compose-board-context flex items-center gap-1 text-xs text-[var(--nv-muted)] sm:mt-1 sm:text-sm"
      >
        <span class="truncate">{{ boardLabel }}</span>
        <span class="hidden shrink-0 sm:inline">
          {{ $t('common.board') }}
        </span>
      </p>
    </div>

    <div class="flex shrink-0 items-center gap-1 sm:gap-2">
      <BaseButton type="button" variant="ghost" size="sm" class="min-w-11" :title="$t('common.cancel')" :disabled="isSubmitting" @click="$emit('cancel')">
        <X aria-hidden="true" class="size-5 sm:hidden" />
        <span class="sr-only sm:not-sr-only">{{ $t('common.cancel') }}</span>
      </BaseButton>
      <BaseButton v-if="!hidePreview" type="button" variant="secondary" size="sm" class="min-w-11" :title="$t('board.writePost.actions.preview')" :disabled="isSubmitting" @click="$emit('preview')">
        <Eye aria-hidden="true" class="size-5 sm:hidden" />
        <span class="sr-only sm:not-sr-only">{{ $t('board.writePost.actions.preview') }}</span>
      </BaseButton>
      <BaseButton type="button" variant="primary" size="sm" :loading="isSubmitting" :disabled="isSubmitting || submitDisabled" @click="$emit('submit')">
        <span class="max-sm:text-compact">{{ submitLabel }}</span>
      </BaseButton>
    </div>
  </div>
</template>

<style scoped>
.nv-compose-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

@media (max-width: 639px) {
  .nv-compose-header {
    position: sticky;
    top: 4rem;
    z-index: calc(var(--nv-z-sticky) - 1);
    gap: 0.5rem;
    padding-block: 0.375rem;
    border-bottom: 1px solid var(--nv-line);
    background: color-mix(in srgb, var(--nv-surface) 94%, transparent);
    backdrop-filter: blur(var(--nv-chrome-blur));
  }
}
</style>

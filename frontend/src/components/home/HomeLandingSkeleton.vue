<script setup lang="ts">
import BaseSkeleton from '@/components/common/ui/BaseSkeleton.vue'
</script>

<template>
  <div class="space-y-8 sm:space-y-10" role="status" aria-live="polite" aria-busy="true" :aria-label="$t('common.loading')">
    <div class="nv-home-hero nv-home-hero-split">
      <div class="min-w-0 space-y-4">
        <div class="flex min-h-11 items-center justify-between gap-2 sm:min-h-9">
          <BaseSkeleton width="7rem" height="1.5rem" />
          <BaseSkeleton width="10rem" height="2.25rem" rounded="rounded-full" />
        </div>
        <BaseSkeleton height="min(54vw, 18rem)" rounded="rounded-[var(--nv-radius-lg)]" />
        <BaseSkeleton width="88%" height="2rem" />
        <BaseSkeleton />
        <BaseSkeleton width="66%" />
        <div class="flex items-center gap-3">
          <BaseSkeleton width="2.25rem" height="2.25rem" rounded="rounded-full" />
          <BaseSkeleton width="9rem" />
        </div>
      </div>
      <div>
        <BaseSkeleton width="8rem" height="1.5rem" className="my-1.5" />
        <div v-for="index in 5" :key="index" class="space-y-2 py-4">
          <BaseSkeleton width="88%" height="1.25rem" />
          <BaseSkeleton width="52%" height="0.875rem" />
        </div>
      </div>
    </div>
    <div class="space-y-4">
      <BaseSkeleton width="9rem" height="1.5rem" />
      <div class="flex gap-6 overflow-hidden">
        <div v-for="index in 7" :key="index" class="flex shrink-0 items-center gap-3">
          <BaseSkeleton width="2.5rem" height="2.5rem" rounded="rounded-full" />
          <div class="space-y-2">
            <BaseSkeleton width="5rem" />
            <BaseSkeleton width="3rem" height="0.75rem" />
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { ArrowDownWideNarrow } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import BaseSelect from '@/components/common/ui/BaseSelect.vue'

const props = defineProps<{
  currentSort: string
}>()

const emit = defineEmits<{
  (event: 'update:sort', sort: string): void
}>()

const { t } = useI18n()
const mobileSortOptions = computed(() => {
  const options = [
    { value: 'createdAt,desc', label: t('board.list.sortNewest') },
    { value: 'createdAt,asc', label: t('board.list.sortOldest') },
    { value: 'likeCount,desc', label: t('board.list.sortMostLikes') },
    { value: 'likeCount,asc', label: t('board.list.sortFewestLikes') },
    { value: 'viewCount,desc', label: t('board.list.sortMostViews') },
    { value: 'viewCount,asc', label: t('board.list.sortFewestViews') },
  ]
  if (props.currentSort === 'postId,asc' || props.currentSort === 'postId,desc') {
    options.unshift({
      value: props.currentSort,
      label: props.currentSort === 'postId,asc'
        ? t('board.list.sortPostIdAscending')
        : t('board.list.sortPostIdDescending'),
    })
  }
  return options
})
</script>

<template>
  <div class="relative w-fit min-w-0 max-w-full">
    <ArrowDownWideNarrow
      class="pointer-events-none absolute left-0 top-1/2 hidden h-4 w-4 -translate-y-1/2 text-[var(--nv-muted)] min-[380px]:block"
      aria-hidden="true"
    />
    <BaseSelect
      :model-value="currentSort"
      :label="t('board.list.sortLabel')"
      :options="mobileSortOptions"
      input-class="min-h-11 cursor-pointer bg-transparent pl-0 pr-1 text-compact font-medium hover:bg-[var(--nv-surface-hover)] min-[380px]:pl-6 min-[380px]:text-sm"
      hide-label
      @update:model-value="emit('update:sort', String($event))"
    />
  </div>
</template>

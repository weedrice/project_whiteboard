<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { ChevronDown, SlidersHorizontal } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import BaseCheckbox from '@/components/common/ui/BaseCheckbox.vue'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseInput from '@/components/common/ui/BaseInput.vue'
import BaseSelect from '@/components/common/ui/BaseSelect.vue'
import type { PostFormCategoryOption } from '@/features/board/posts/form/usePostFormCategoryOptions'
import { isComposingKeyboardEvent } from '@/utils/keyboard'
import { POST_SERIES_TITLE_MAX_LENGTH } from '@/utils/postForm'

const props = defineProps<{
  categories: PostFormCategoryOption[]
  seriesOptions: Array<{ seriesId: number, title: string }>
  categoryId: string | number
  seriesId: string | number
  newSeriesTitle: string
  isCreatingSeries: boolean
  isNotice: boolean
  isSpoiler: boolean
  isSecret: boolean
  hideCategory?: boolean
  showNotice?: boolean
  hideSpoiler?: boolean
  hideSecret?: boolean
}>()

const emit = defineEmits<{
  (event: 'update:categoryId', value: string | number): void
  (event: 'update:seriesId', value: string | number): void
  (event: 'update:newSeriesTitle', value: string): void
  (event: 'create-series'): void
  (event: 'update:isNotice', value: boolean): void
  (event: 'update:isSpoiler', value: boolean): void
  (event: 'update:isSecret', value: boolean): void
}>()

const { t } = useI18n()
const settingsId = `post-settings-${useId()}`
const expanded = ref(false)
const selectedSeries = computed(() => {
  if (!props.seriesId) return ''
  const title = props.seriesOptions.find(series => series.seriesId === Number(props.seriesId))?.title
  const label = t('board.writePost.series')
  return title ? `${label} · ${title}` : label
})
const selectedSettings = computed(() => [
  !props.hideSecret && props.isSecret && t('board.writePost.secret'),
  !props.hideSpoiler && props.isSpoiler && t('board.writePost.spoiler'),
  props.showNotice && props.isNotice && t('common.notice'),
  selectedSeries.value,
].filter(Boolean))

function handleCreateSeriesKeydown(event: KeyboardEvent) {
  if (isComposingKeyboardEvent(event)) return
  event.preventDefault()
  if (!props.isCreatingSeries && props.newSeriesTitle.trim()) emit('create-series')
}
</script>

<template>
  <section class="min-w-0 space-y-2 lg:space-y-3 lg:rounded-2xl lg:border lg:border-[var(--nv-line)] lg:bg-[var(--nv-surface)] lg:p-4">
    <div class="flex min-w-0 items-center gap-2 lg:flex-col lg:items-stretch lg:gap-3">
      <BaseSelect
        v-if="!hideCategory && categories.length > 0"
        id="category"
        class="min-w-0 flex-1"
        :model-value="categoryId"
        :label="t('common.category')"
        label-class="max-lg:sr-only"
        input-class="min-h-11 cursor-pointer truncate border border-[var(--nv-line)] lg:min-h-0"
        @update:model-value="emit('update:categoryId', $event)"
      >
        <option value="" disabled>{{ t('board.writePost.selectCategory') }}</option>
        <option
          v-for="cat in categories"
          :key="cat.categoryId"
          :value="cat.categoryId"
          :disabled="cat.disabled"
        >
          {{ cat.name }}
        </option>
      </BaseSelect>
      <BaseButton
        type="button"
        size="sm"
        variant="secondary"
        class="nv-compose-settings-toggle min-h-11 shrink-0 gap-1.5 lg:min-h-0"
        :aria-expanded="expanded"
        :aria-controls="settingsId"
        :aria-describedby="!expanded && selectedSettings.length ? settingsId + '-summary' : undefined"
        @click="expanded = !expanded"
      >
        <SlidersHorizontal class="size-4 text-[var(--nv-muted)]" aria-hidden="true" />
        <span class="max-sm:text-compact lg:mr-auto">{{ t('board.writePost.sections.postSettings') }}</span>
        <ChevronDown class="size-4" :class="{ 'rotate-180': expanded }" aria-hidden="true" />
      </BaseButton>
    </div>

    <ul
      v-if="!expanded && selectedSettings.length"
      :id="settingsId + '-summary'"
      class="nv-compose-settings-summary flex min-w-0 flex-wrap gap-1.5"
    >
      <li
        v-for="(label, index) in selectedSettings"
        :key="index"
        class="max-w-full truncate rounded-md bg-[var(--nv-accent-bg)] px-2 py-1 text-xs font-medium text-[var(--nv-accent)]"
      >
        {{ label }}
      </li>
    </ul>

    <div :id="settingsId" :hidden="!expanded" class="min-w-0 space-y-2 pt-1">
      <BaseSelect
        id="series"
        :model-value="seriesId"
        :label="t('board.writePost.series')"
        input-class="min-w-0 cursor-pointer truncate border border-[var(--nv-line)]"
        @update:model-value="emit('update:seriesId', $event)"
      >
        <option value="">{{ t('board.writePost.noSeries') }}</option>
        <option v-for="series in seriesOptions" :key="series.seriesId" :value="series.seriesId">
          {{ series.title }}
        </option>
      </BaseSelect>
      <div class="flex items-center gap-2">
        <BaseInput
          id="new-series"
          class="min-w-0 flex-1"
          :model-value="newSeriesTitle"
          :maxlength="POST_SERIES_TITLE_MAX_LENGTH"
          :label="t('board.writePost.newSeries')"
          :placeholder="t('board.writePost.newSeriesPlaceholder')"
          hide-label
          input-class="border border-[var(--nv-line)]"
          :disabled="isCreatingSeries"
          @update:model-value="emit('update:newSeriesTitle', String($event))"
          @keydown.enter="handleCreateSeriesKeydown"
        />
        <BaseButton
          type="button"
          size="sm"
          variant="secondary"
          class="shrink-0"
          :loading="isCreatingSeries"
          :disabled="!newSeriesTitle.trim()"
          @click="emit('create-series')"
        >
          {{ t('board.writePost.createSeries') }}
        </BaseButton>
      </div>
      <div v-if="showNotice || !hideSpoiler || !hideSecret" class="border-t border-[var(--nv-line)]">
        <BaseCheckbox
          v-if="showNotice"
          id="isNotice"
          :model-value="isNotice"
          :label="t('common.notice')"
          @update:model-value="emit('update:isNotice', $event === true)"
        />
        <BaseCheckbox
          v-if="!hideSpoiler"
          id="spoiler"
          :model-value="isSpoiler"
          :label="t('board.writePost.spoiler')"
          @update:model-value="emit('update:isSpoiler', $event === true)"
        />
        <BaseCheckbox
          v-if="!hideSecret"
          id="secret"
          :model-value="isSecret"
          :label="t('board.writePost.secret')"
          :description="t('board.writePost.secretDesc')"
          @update:model-value="emit('update:isSecret', $event === true)"
        />
      </div>
    </div>
  </section>
</template>

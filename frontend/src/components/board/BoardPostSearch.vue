<script setup lang="ts">
import { computed } from 'vue'
import { Search, SquarePen, X } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseInput from '@/components/common/ui/BaseInput.vue'
import BaseSelect from '@/components/common/ui/BaseSelect.vue'
import { isComposingKeyboardEvent } from '@/utils/keyboard'
import { encodePathSegment } from '@/utils/urlPath'
import {
  createBoardPostSearchTypeOptions,
  shouldShowBoardPostSearchClear,
} from '@/components/board/boardPostSearchModel'

const props = defineProps<{
  searchQuery: string
  searchType: string
  searchInputElementId: string
  isSearching: boolean
  canWrite: boolean
  boardUrl: string
  transientListError?: string | null
}>()

const emit = defineEmits<{
  (event: 'update:searchQuery', value: string): void
  (event: 'update:searchType', value: string): void
  (event: 'search'): void
  (event: 'clear'): void
}>()

const { t } = useI18n()

const searchTypeOptions = computed(() => createBoardPostSearchTypeOptions(t))
const showClearButton = computed(() => shouldShowBoardPostSearchClear(props.isSearching, props.searchQuery))

const searchQueryModel = computed({
  get: () => props.searchQuery,
  set: (value: string) => emit('update:searchQuery', value)
})

const searchTypeModel = computed({
  get: () => props.searchType,
  set: (value: string) => emit('update:searchType', value)
})

const handleSearchKeyup = (event: KeyboardEvent) => {
  if (isComposingKeyboardEvent(event)) return
  emit('search')
}
</script>

<template>
  <div class="border-b border-[var(--nv-line)] px-3 pb-2 sm:border-b-0 sm:border-t sm:px-5 sm:py-4">
    <div class="nv-board-search-row">
      <div class="nv-board-search-group">
        <BaseSelect
          id="board-search-type"
          v-model="searchTypeModel"
          name="searchType"
          :label="t('board.detail.searchScopeLabel')"
          :options="searchTypeOptions"
          input-class="nv-board-search-select"
          hide-label
        />

        <div class="nv-board-search-input-wrap">
          <BaseInput
            :id="searchInputElementId"
            v-model="searchQueryModel"
            name="searchQuery"
            autocomplete="off"
            :label="t('board.detail.searchPlaceholder')"
            :aria-label="t('board.detail.searchPlaceholder')"
            :placeholder="t('board.detail.searchPlaceholder')"
            inputClass="nv-board-search-input"
            hideLabel
            @keyup.enter="handleSearchKeyup"
          >
            <template #prefix>
              <Search class="hidden h-4 w-4 text-[var(--nv-muted)] sm:block" />
            </template>
            <template v-if="showClearButton" #suffix>
              <button
                type="button"
                :aria-label="t('board.detail.clearSearch')"
                class="nv-board-search-clear flex cursor-pointer items-center justify-center rounded-full text-[var(--nv-muted)] hover:bg-[var(--nv-surface-hover)] active:bg-[var(--nv-surface-active)] focus-visible:outline-2 focus-visible:outline-[var(--nv-focus)]"
                @click="emit('clear')"
              >
                <X class="h-4 w-4" />
              </button>
            </template>
          </BaseInput>
        </div>

        <BaseButton @click="emit('search')" variant="secondary" type="button" class="nv-board-search-btn">
          <Search aria-hidden="true" class="h-[1.125rem] w-[1.125rem] sm:hidden" />
          <span class="sr-only sm:not-sr-only">{{ t('search.doSearch') }}</span>
        </BaseButton>
      </div>

      <slot name="sort" />

      <router-link
        v-if="canWrite"
        :to="`/board/${encodePathSegment(boardUrl)}/write`"
        class="nv-board-write-btn nv-board-search-write-btn"
      >
        <SquarePen aria-hidden="true" class="h-[1.125rem] w-[1.125rem] min-[380px]:hidden" />
        <span class="sr-only min-[380px]:not-sr-only">{{ t('common.write') }}</span>
      </router-link>
    </div>

    <p v-if="transientListError" class="mt-2 text-center text-xs nv-form-error">
      {{ transientListError }}
    </p>
  </div>
</template>

<style scoped>
.nv-board-search-row {
  align-items: center;
  display: grid;
  gap: 0.75rem;
  grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr);
  width: 100%;
}

.nv-board-search-group {
  display: grid;
  grid-column: 2;
  gap: 0.5rem;
  grid-template-columns: minmax(6.1rem, 7.25rem) minmax(0, 20rem) auto;
  justify-self: center;
  width: min(100%, 34rem);
}

:deep(.nv-board-search-select),
:deep(.nv-board-search-input) {
  background: color-mix(in srgb, var(--nv-surface) 96%, transparent);
  border: 1px solid var(--nv-line);
  border-color: var(--nv-line);
  border-radius: var(--nv-radius-sm);
  color: var(--nv-ink);
  height: 2.2rem;
  line-height: 1;
  min-height: 2.2rem;
}

:deep(.nv-board-search-select) {
  font-size: var(--text-xs);
  font-weight: 500;
  outline: none;
  padding: 0 0.55rem;
}

:deep(.nv-board-search-input) {
  padding-block: 0;
}

:deep(.nv-board-search-select:focus),
:deep(.nv-board-search-input:focus) {
  border-color: var(--nv-focus);
  box-shadow: 0 0 0 1px var(--nv-focus);
}

.nv-board-search-input-wrap {
  min-width: 0;
}

.nv-board-search-btn {
  background: var(--nv-accent);
  border-color: var(--nv-accent);
  border-radius: var(--nv-radius-sm);
  color: var(--nv-on-accent);
  height: 2.2rem;
  line-height: 1;
  min-height: 2.2rem;
  min-width: 3.9rem;
  padding-inline: 0.6rem;
  padding-block: 0;
  transition: box-shadow 0.2s ease;
  white-space: nowrap;
}

.nv-board-search-btn:hover {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 12%, transparent), color-mix(in srgb, var(--nv-hover-tint) 12%, transparent));
}

.nv-board-search-write-btn {
  grid-column: 3;
  justify-self: end;
  white-space: nowrap;
}

.nv-board-write-btn {
  align-items: center;
  background: var(--nv-accent);
  border: 1px solid var(--nv-accent);
  border-radius: var(--nv-radius-sm);
  color: var(--nv-on-accent);
  display: inline-flex;
  font-size: var(--text-compact);
  font-weight: 500;
  height: 2.2rem;
  justify-content: center;
  line-height: 1;
  min-height: 2.2rem;
  min-width: 4.75rem;
  padding: 0 0.8rem;
  transition: background-color 0.2s ease, border-color 0.2s ease, color 0.2s ease, box-shadow 0.2s ease;
}

.nv-board-write-btn:hover {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 12%, transparent), color-mix(in srgb, var(--nv-hover-tint) 12%, transparent));
}

.nv-board-write-btn,
.nv-board-search-btn:not(:disabled) {
  cursor: pointer;
}

.nv-board-write-btn:active,
.nv-board-search-btn:not(:disabled):active {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 20%, transparent), color-mix(in srgb, var(--nv-hover-tint) 20%, transparent));
}

.nv-board-write-btn:focus-visible,
.nv-board-search-btn:focus-visible {
  box-shadow: 0 0 0 2px var(--nv-surface), 0 0 0 4px var(--nv-focus);
  outline: none;
}

.nv-board-search-btn:disabled {
  cursor: not-allowed;
}

@media (max-width: 1023px) {
  .nv-board-search-row {
    grid-template-columns: 1fr;
  }

  .nv-board-search-group {
    grid-column: 1;
    grid-template-columns: 1fr;
    justify-self: center;
    width: min(100%, 24rem);
  }

  .nv-board-search-write-btn {
    grid-column: 1;
    justify-self: center;
    width: min(100%, 24rem);
  }
}

@media (max-width: 639px) {
  .nv-board-search-row {
    display: flex;
    flex-wrap: wrap;
    gap: 0.375rem;
  }

  .nv-board-search-group {
    flex: 0 0 100%;
    min-width: 0;
    grid-template-columns: fit-content(38%) minmax(0, 1fr) 2.75rem;
    gap: 0.375rem;
    width: 100%;
  }

  .nv-board-search-group > * {
    min-width: 0;
  }

  .nv-board-search-row :deep(.nv-board-density-control) {
    flex: none;
    margin-inline-start: auto;
    padding: 0.125rem;
  }

  .nv-board-search-row :deep(.nv-board-density-control button) {
    letter-spacing: normal;
    padding-inline: 0.375rem;
    text-transform: none;
  }

  .nv-board-search-write-btn {
    flex: none;
    min-width: 4rem;
    padding-inline: 0.5rem;
    width: auto;
  }

  .nv-board-search-btn {
    padding: 0;
    background: var(--nv-accent-bg);
    border-color: transparent;
    color: var(--nv-accent);
  }

  :deep(.nv-board-search-input) {
    padding-left: 0.625rem;
    text-overflow: ellipsis;
  }

  .nv-board-search-clear {
    height: 2.25rem;
    margin-right: -0.5rem;
    width: 2.25rem;
  }

  :deep(.nv-board-search-select),
  :deep(.nv-board-search-input),
  .nv-board-search-btn,
  .nv-board-write-btn {
    height: 2.75rem;
    min-height: 2.75rem;
  }
}

@media (max-width: 379px) {
  .nv-board-search-row {
    column-gap: 0.25rem;
  }

  .nv-board-search-row :deep(.nv-board-density-control button) {
    padding-inline: 0.125rem;
  }

  .nv-board-search-write-btn {
    min-width: 2.75rem;
    padding: 0;
  }
}
</style>

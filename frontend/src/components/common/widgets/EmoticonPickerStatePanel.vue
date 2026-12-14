<script setup lang="ts">
import { Smile } from 'lucide-vue-next'
import BaseSpinner from '@/components/common/ui/BaseSpinner.vue'

type PickerState = 'loading' | 'empty' | 'error'

defineProps<{
  state: PickerState
  message?: string
  retryLabel?: string
  backLabel?: string
}>()

const emit = defineEmits<{
  (e: 'retry'): void
  (e: 'back'): void
}>()
</script>

<template>
  <div v-if="state === 'loading'" class="loading-state">
    <div class="h-6 w-6 flex items-center justify-center">
      <BaseSpinner size="sm" class="scale-150" />
    </div>
  </div>

  <div v-else-if="state === 'empty'" class="empty-state" role="status" aria-live="polite">
    <Smile class="w-8 h-8 nv-text-subtle mb-2" aria-hidden="true" />
    <p>{{ message }}</p>
  </div>

  <div v-else class="error-state" role="alert">
    <p>{{ message }}</p>
    <div v-if="retryLabel || backLabel" class="error-actions">
      <button v-if="retryLabel" type="button" class="retry-btn nv-focus-ring min-h-11" @click="emit('retry')">
        {{ retryLabel }}
      </button>
      <button v-if="backLabel" type="button" class="retry-btn secondary nv-focus-ring min-h-11" @click="emit('back')">
        {{ backLabel }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.loading-state {
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 40px 0;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 0;
  color: var(--nv-muted);
  font-size: var(--text-compact);
}

.error-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 40px 0;
  color: var(--nv-danger-text);
  font-size: var(--text-compact);
  text-align: center;
}

.error-actions {
  display: flex;
  gap: 8px;
}

.retry-btn {
  border-radius: var(--nv-radius-xs);
  background: var(--nv-accent);
  color: var(--nv-on-accent);
  padding: 6px 10px;
  font-size: var(--text-xs);
  font-weight: 500;
}

.retry-btn.secondary {
  background: var(--nv-surface-muted);
  color: var(--nv-ink-soft);
}

.retry-btn:hover {
  background: color-mix(in srgb, var(--nv-accent) 88%, var(--nv-hover-tint) 12%);
}

.retry-btn.secondary:hover {
  background: var(--nv-surface-hover);
  color: var(--nv-ink);
}
</style>

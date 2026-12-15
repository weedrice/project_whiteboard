<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AdminPanel from '@/components/admin/AdminPanel.vue'
import { chartPath, metricSamples, monitoringTime, type ChartDefinition } from '@/features/admin/system/monitoringChart'
import type { MonitoringSnapshot } from '@/types/adminMonitoring'

const props = defineProps<{ snapshot: MonitoringSnapshot; chart: ChartDefinition }>()
const { t, locale } = useI18n()
const colors = ['var(--nv-accent)', 'var(--nv-warning-text)', 'var(--nv-success-text)']
const hover = ref<number>()
const last = computed(() => Math.round((props.snapshot.end - props.snapshot.start) / props.snapshot.step))
const cursor = computed(() => Math.min(hover.value ?? last.value, last.value))
const time = computed(() => monitoringTime(props.snapshot.start + cursor.value * props.snapshot.step))
const lines = computed(() => props.chart.metrics.map(({ key, label }, i) => ({
  key, label, color: colors[i], values: metricSamples(props.snapshot, key),
})))
const peak = computed(() => Math.max(...lines.value.flatMap(line =>
  line.values.filter((v): v is number => v !== null))))
const top = computed(() => peak.value > 0 ? Number((peak.value * 1.1).toPrecision(2)) : 1)
const paths = computed(() => lines.value.map(line => chartPath(line.values, top.value, last.value)))
const number = computed(() => new Intl.NumberFormat(locale.value, { maximumSignificantDigits: 4 }))
const readings = computed(() => lines.value.map(({ label, values, color }) => {
  const value = values[cursor.value]
  return { label, color, value: value == null ? t('admin.monitoring.empty') : number.value.format(value) }
}))
const heapPercent = computed(() => {
  if (!props.chart.metrics.some(metric => metric.key === 'heapUsedBytes')) return
  const used = props.snapshot.series.heapUsedBytes?.[cursor.value]
  const max = props.snapshot.series.heapMaxBytes?.[cursor.value]
  if (used == null || max == null || max <= 0) return
  return new Intl.NumberFormat(locale.value, { style: 'percent', maximumFractionDigits: 1 }).format(used / max)
})
const accessibleValue = computed(() => [
  time.value, ...(heapPercent.value ? [heapPercent.value] : []), ...readings.value.map(r => `${r.label} ${r.value} ${props.chart.unit}`),
].join(', '))

function point(event: PointerEvent) {
  const { left, width } = (event.currentTarget as HTMLElement).getBoundingClientRect()
  if (width > 0) hover.value = Math.max(0, Math.min(last.value, Math.round((event.clientX - left) / width * last.value)))
}

function navigate(event: KeyboardEvent) {
  const next: Record<string, number> = {
    ArrowLeft: cursor.value - 1, ArrowDown: cursor.value - 1,
    ArrowRight: cursor.value + 1, ArrowUp: cursor.value + 1,
    Home: 0, End: last.value,
  }
  const value = next[event.key]
  if (value === undefined) return
  event.preventDefault()
  hover.value = Math.max(0, Math.min(last.value, value))
}
</script>

<template>
  <AdminPanel class="min-w-0 tabular-nums">
    <div class="flex flex-wrap items-baseline justify-between gap-2">
      <h3 class="text-base font-semibold nv-title">{{ chart.title }}
        <span class="text-xs font-normal nv-text-subtle">{{ chart.unit }}</span>
        <span v-if="heapPercent" class="ml-2 text-sm text-[var(--nv-accent)]">{{ heapPercent }}</span>
      </h3>
      <span v-if="Number.isFinite(peak)" class="text-xs nv-text-subtle">{{ time }}</span>
    </div>
    <template v-if="Number.isFinite(peak)">
      <dl class="my-4 flex flex-wrap gap-x-5 gap-y-2">
        <div v-for="reading in readings" :key="reading.label">
          <dt class="text-xs nv-text-subtle">
            <span class="mr-1 inline-block h-2 w-2 rounded-full" :style="{ background: reading.color }" />
            {{ reading.label }}
          </dt>
          <dd class="text-lg font-semibold nv-title">{{ reading.value }}</dd>
        </div>
      </dl>
      <div class="flex gap-2 text-xs nv-text-subtle">
        <div aria-hidden="true" class="flex h-32 flex-col items-end justify-between">
          <span>{{ number.format(top) }}</span>
          <span>{{ number.format(top / 2) }}</span>
          <span>{{ number.format(0) }}</span>
        </div>
        <div class="min-w-0 flex-1">
          <div role="slider" tabindex="0" class="h-32 cursor-crosshair touch-pan-y rounded nv-focus-ring"
            :aria-label="chart.title" :aria-valuemin="0" :aria-valuemax="last"
            :aria-valuenow="cursor" :aria-valuetext="accessibleValue"
            @pointermove="point" @pointerdown="point" @pointerleave="hover = undefined"
            @keydown="navigate" @blur="hover = undefined">
            <svg class="h-full w-full overflow-visible" viewBox="0 -4 400 128" preserveAspectRatio="none" aria-hidden="true">
              <path d="M0 0H400 M0 60H400 M0 120H400" stroke="var(--nv-line)" />
              <path v-for="(path, i) in paths" :key="lines[i]?.key" :d="path" fill="none"
                :stroke="lines[i]?.color" stroke-width="2" vector-effect="non-scaling-stroke"
                stroke-linecap="round" stroke-linejoin="round" />
              <line v-if="hover !== undefined" :x1="400 * cursor / Math.max(1, last)" y1="0"
                :x2="400 * cursor / Math.max(1, last)" y2="120" stroke="currentColor" stroke-dasharray="3 3" />
            </svg>
          </div>
          <div class="mt-2 flex justify-between gap-2">
            <span>{{ monitoringTime(snapshot.start).slice(0, -3) }}</span>
            <span>{{ monitoringTime(snapshot.end).slice(0, -3) }}</span>
          </div>
        </div>
      </div>
    </template>
    <p v-else class="grid h-52 place-items-center text-sm nv-text-subtle">{{ t('admin.monitoring.empty') }}</p>
  </AdminPanel>
</template>

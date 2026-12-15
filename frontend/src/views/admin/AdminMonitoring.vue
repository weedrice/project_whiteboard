<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { Activity, Bell, Bot, Cpu, RefreshCw, Server } from 'lucide-vue-next'
import AdminDataPage from '@/components/admin/AdminDataPage.vue'
import AdminPanel from '@/components/admin/AdminPanel.vue'
import MonitoringChart from '@/components/admin/MonitoringChart.vue'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseSegmentedControl from '@/components/common/ui/BaseSegmentedControl.vue'
import BaseSpinner from '@/components/common/ui/BaseSpinner.vue'
import ErrorState from '@/components/common/ui/ErrorState.vue'
import { monitoringTime } from '@/features/admin/system/monitoringChart'
import { useAdminMonitoring } from '@/features/admin/system/useAdminMonitoring'
import { useMonitoringCharts } from '@/features/admin/system/useMonitoringCharts'
import type { MonitoringRange } from '@/types/adminMonitoring'

const { t } = useI18n()
const range = ref<MonitoringRange>('24h')
const ranges = computed(() => [
  { value: '1h', label: t('admin.monitoring.hours', { n: 1 }) },
  { value: '6h', label: t('admin.monitoring.hours', { n: 6 }) },
  { value: '24h', label: t('admin.monitoring.hours', { n: 24 }) },
  { value: '3d', label: t('admin.monitoring.days', { n: 3 }) },
  { value: '7d', label: t('admin.monitoring.days', { n: 7 }) },
] as const)
function chooseRange(value: string) {
  const option = ranges.value.find(item => item.value === value)
  if (option) range.value = option.value
}

const { snapshot, failed, fetching, refresh } = useAdminMonitoring(range)
const groups = useMonitoringCharts()
const section = ref('overview')
const charts = computed(() => groups.value.find(group => group.value === section.value)?.charts ?? [])
const services = computed(() => [
  { label: t('admin.monitoring.host'), icon: Cpu, value: snapshot.value?.series.hostUp?.at(-1) },
  { label: t('admin.monitoring.backend'), icon: Server, value: snapshot.value?.series.backendUp?.at(-1) },
  { label: t('admin.monitoring.mcp'), icon: Bot, value: snapshot.value?.series.mcpUp?.at(-1) },
  { label: t('admin.monitoring.prometheus'), icon: Activity, value: snapshot.value?.series.prometheusUp?.at(-1) },
])
function severity(value: string) {
  if (value === 'critical') return t('admin.monitoring.critical')
  if (value === 'warning') return t('admin.monitoring.warning')
  return t('admin.monitoring.info')
}
function elapsed(start: number, end: number) {
  const seconds = end - start
  return seconds >= 60 && seconds % 60 === 0
    ? t('admin.monitoring.minutes', { n: seconds / 60 })
    : t('admin.monitoring.seconds', { n: seconds })
}
</script>

<template>
  <AdminDataPage :title="t('admin.monitoring.title')"
    :description="snapshot ? t('admin.monitoring.updated', { time: monitoringTime(snapshot.end) }) : ''">
    <template #actions>
      <BaseButton size="sm" variant="secondary" :loading="fetching" @click="refresh">
        <RefreshCw v-if="!fetching" class="mr-2 size-4" aria-hidden="true" />
        {{ t('admin.monitoring.refresh') }}
      </BaseButton>
    </template>
    <div class="mt-5 flex flex-wrap items-center justify-between gap-3">
      <BaseSegmentedControl :model-value="range" :options="[...ranges]" :label="t('admin.monitoring.period')"
        @update:model-value="chooseRange" />
      <p v-if="snapshot" class="text-xs nv-text-subtle">{{ t('admin.monitoring.interval', { seconds: snapshot.step }) }}</p>
    </div>
    <ErrorState v-if="failed" class="mt-5" title-tag="h2" :message="t('common.messages.loadFailed')" show-retry @retry="refresh" />
    <div v-else-if="!snapshot" class="py-12" role="status" aria-busy="true"><BaseSpinner /></div>
    <template v-else>
      <p v-if="snapshot.partial" role="status" class="mt-4 rounded-lg bg-[var(--nv-warning-bg)] p-3 text-sm text-[var(--nv-warning-text)]">
        {{ t('admin.monitoring.partial') }}
      </p>
      <dl class="my-5 grid grid-cols-2 gap-3 xl:grid-cols-4">
        <AdminPanel v-for="service in services" :key="service.label" padding="sm">
          <dt class="flex flex-wrap items-center gap-2 text-sm font-medium nv-text">
            <component :is="service.icon" class="size-4 nv-text-subtle" aria-hidden="true" />
            {{ service.label }}
          </dt>
          <dd class="mt-2 flex items-center gap-2 text-sm font-semibold"
            :class="service.value === 1 ? 'text-[var(--nv-success-text)]' : service.value === 0 ? 'text-[var(--nv-danger-text)]' : 'nv-text-subtle'">
            <span class="size-2 rounded-full bg-current" />
            {{ service.value === 1 ? t('admin.monitoring.up') : service.value === 0 ? t('admin.monitoring.down') : t('admin.monitoring.unknown') }}
          </dd>
        </AdminPanel>
      </dl>
      <h2 class="sr-only">{{ t('admin.monitoring.section') }}</h2>
      <BaseSegmentedControl v-model="section" :options="groups" variant="pill" :label="t('admin.monitoring.section')" />
      <div class="mt-4 grid gap-4 lg:grid-cols-2">
        <MonitoringChart v-for="chart in charts" :key="snapshot.range + chart.title" :chart="chart" :snapshot="snapshot" />
      </div>
      <AdminPanel class="mt-6">
        <h2 class="flex items-center gap-2 text-base font-semibold nv-title">
          <Bell class="size-4" aria-hidden="true" />{{ t('admin.monitoring.alerts') }}
        </h2>
        <p v-if="!snapshot.alerts.length" class="mt-3 text-sm nv-text-subtle">
          {{ snapshot.partial ? t('admin.monitoring.unknown') : t('admin.monitoring.alertsEmpty') }}
        </p>
        <ul v-else class="mt-3 max-h-96 overflow-y-auto text-sm">
          <li v-for="alert in snapshot.alerts" :key="alert.name + alert.start"
            class="flex flex-wrap items-center justify-between gap-2 border-t nv-border py-3">
            <div class="min-w-0">
              <p class="break-all font-medium nv-title">{{ alert.name }}</p>
              <p class="mt-1 tabular-nums text-xs nv-text-subtle">
                {{ monitoringTime(alert.start) }}
                <template v-if="alert.end != null">– {{ monitoringTime(alert.end) }} · {{ elapsed(alert.start, alert.end) }}</template>
              </p>
            </div>
            <div class="flex items-center gap-2">
              <span class="text-xs nv-text-subtle">{{ severity(alert.severity) }}</span>
              <span class="rounded-full px-2 py-1 text-xs font-medium"
                :class="alert.end == null ? 'bg-[var(--nv-danger-bg)] text-[var(--nv-danger-text)]' : 'bg-[var(--nv-success-bg)] text-[var(--nv-success-text)]'">
                {{ alert.end == null ? t('admin.monitoring.firing') : t('admin.monitoring.resolved') }}
              </span>
            </div>
          </li>
        </ul>
      </AdminPanel>
    </template>
  </AdminDataPage>
</template>

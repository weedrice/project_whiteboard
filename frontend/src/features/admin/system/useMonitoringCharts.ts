import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { ChartDefinition } from './monitoringChart'

export function useMonitoringCharts() {
  const { t } = useI18n()
  return computed(() => {
    const chart = (title: string, unit: string, metrics: Record<string, string>): ChartDefinition => ({
      title, unit, metrics: Object.entries(metrics).map(([key, label]) => ({ key, label })),
    })
    const host = t('admin.monitoring.host')
    const backend = t('admin.monitoring.backend')
    const mcp = t('admin.monitoring.mcp')
    const rate = t('admin.monitoring.rate')
    const cpu = chart(t('admin.monitoring.cpu'), '%', { hostCpuPercent: host, processCpuPercent: backend, mcpCpuPercent: mcp })
    const memory = chart(t('admin.monitoring.memory'), 'MiB', {
      memAvailableBytes: t('admin.monitoring.available'),
      memTotalBytes: t('admin.monitoring.total'),
      swapUsedBytes: t('admin.monitoring.swap'),
    })
    const heap = chart(t('admin.monitoring.heap'), 'MiB', {
      heapUsedBytes: t('admin.monitoring.used'),
      heapMaxBytes: t('admin.monitoring.max'),
      heapAfterGcBytes: t('admin.monitoring.afterGc'),
    })
    const latency = chart(t('admin.monitoring.latency'), 'ms', {
      httpP95Seconds: t('admin.monitoring.p95'),
      httpP99Seconds: t('admin.monitoring.p99'),
    })
    const requests = chart(t('admin.monitoring.requests'), rate, {
      httpRps: t('admin.monitoring.allRequests'),
      http5xxRps: t('admin.monitoring.serverErrors'),
    })
    const tools = chart(t('admin.monitoring.tools'), rate, {
      mcpCallsPerSecond: t('admin.monitoring.total'),
      mcpErrorsPerSecond: t('admin.monitoring.errors'),
    })
    const asyncTasks = chart(t('admin.monitoring.async'), '', {
      asyncActive: t('admin.monitoring.running'),
      asyncQueued: t('admin.monitoring.queued'),
    })
    const pending = chart(t('admin.monitoring.pending'), '', {
      feedPending: t('admin.monitoring.feed'),
      notificationPending: t('admin.monitoring.notifications'),
      semanticPending: t('admin.monitoring.semantic'),
    })
    return [
      { value: 'overview', label: t('admin.monitoring.overview'), charts: [memory, heap, requests, latency, tools, pending] },
      { value: 'host', label: host, charts: [cpu, memory] },
      { value: 'jvm', label: t('admin.monitoring.jvm'), charts: [
        heap, chart(t('admin.monitoring.gc'), '%', { gcPausePercent: t('admin.monitoring.gc') }),
        cpu, chart(t('admin.monitoring.threads'), '', { threads: t('admin.monitoring.threads') }),
      ] },
      { value: 'mcp', label: mcp, charts: [
        tools, chart(t('admin.monitoring.mcpLatency'), 'ms', { mcpP95Seconds: t('admin.monitoring.p95') }),
        chart(t('admin.monitoring.rss'), 'MiB', { mcpRssBytes: mcp }),
        chart(t('admin.monitoring.cpu'), '%', { mcpCpuPercent: mcp }),
        chart(t('admin.monitoring.inFlight'), '', { mcpInFlight: t('admin.monitoring.inFlight') }),
      ] },
      { value: 'api', label: t('admin.monitoring.api'), charts: [
        requests, latency, chart(t('admin.monitoring.connections'), '', {
          dbActive: t('admin.monitoring.active'), dbMax: t('admin.monitoring.max'),
        }),
        chart(t('admin.monitoring.sse'), '', { sseActive: t('admin.monitoring.active') }),
      ] },
      { value: 'tasks', label: t('admin.monitoring.tasks'), charts: [asyncTasks, pending] },
    ]
  })
}

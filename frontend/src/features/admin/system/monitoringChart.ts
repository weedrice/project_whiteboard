import type { MonitoringSnapshot } from '@/types/adminMonitoring'

export interface ChartDefinition {
  title: string
  unit: string
  metrics: { key: string; label: string }[]
}

// Position samples on a fixed grid. Never draw a line through missing scrapes.
export function chartPath(values: (number | null)[], maximum: number, last: number) {
  const commands: string[] = []
  let connected = false
  for (const [i, value] of values.entries()) {
    if (value == null || !Number.isFinite(value)) {
      connected = false
      continue
    }
    const x = (i * 400 / Math.max(1, last)).toFixed(2)
    const y = (120 - value / maximum * 120).toFixed(2)
    // A zero-length line with round caps keeps isolated samples visible.
    commands.push(connected ? `L${x},${y}` : `M${x},${y}h0`)
    connected = true
  }
  return commands.join(' ')
}

const kst = new Intl.DateTimeFormat('en-GB', {
  month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit',
  timeZone: 'Asia/Seoul', hourCycle: 'h23',
})

export function monitoringTime(seconds: number) {
  const [day, month, hour, minute, second] = kst.formatToParts(seconds * 1000)
    .filter(part => part.type !== 'literal').map(part => part.value)
  return `${month}/${day} ${hour}:${minute}:${second}`
}

export function metricSamples(snapshot: MonitoringSnapshot, key: string) {
  const scale = key.endsWith('Bytes') ? 1 / 1_048_576 : key.endsWith('Seconds') ? 1000 : 1
  return (snapshot.series[key] ?? []).map(value =>
    value != null && Number.isFinite(value) ? value * scale : null)
}

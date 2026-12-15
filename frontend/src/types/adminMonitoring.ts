export type MonitoringRange = '1h' | '6h' | '24h' | '3d' | '7d'

export interface MonitoringSnapshot {
  range: MonitoringRange
  /** Unix seconds (inclusive), sampled every step seconds. */
  start: number
  end: number
  step: number
  partial: boolean
  series: Record<string, (number | null)[] | undefined>
  alerts: {
    name: string
    severity: string
    start: number
    end: number | null
  }[]
}

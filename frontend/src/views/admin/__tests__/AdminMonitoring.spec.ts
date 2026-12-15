import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi } from '@/api/admin'
import { chartPath, metricSamples, monitoringTime } from '@/features/admin/system/monitoringChart'
import { configureAuthQueryScope } from '@/queryAuthScope'
import { apiSuccessDataResponse } from '@/test/apiResponseFixtures'
import type { MonitoringSnapshot } from '@/types/adminMonitoring'
import AdminMonitoring from '../AdminMonitoring.vue'

const auth = reactive({ user: { userId: 7, role: 'SUPER_ADMIN' }, sessionGeneration: 3 })
vi.mock('@/stores/auth', () => ({ useAuthStore: () => auth }))
vi.mock('@/api/admin', () => ({ adminApi: { getMonitoring: vi.fn() } }))

const snapshot: MonitoringSnapshot = {
  range: '24h', start: 0, end: 60, step: 30, partial: true, alerts: [],
  series: {
    backendUp: [1, 1, 0], hostUp: [1, 1, null], prometheusUp: [1, 1, 1],
    heapUsedBytes: [0, null, 1048576], heapMaxBytes: [2097152, 2097152, 2097152],
    httpP95Seconds: [0.5, null, 0], mcpCallsPerSecond: [1, 0, null],
  },
}
const fetch = vi.mocked(adminApi.getMonitoring)
function render() {
  const queryClient = new QueryClient()
  return mount(AdminMonitoring, { global: { plugins: [[VueQueryPlugin, { queryClient }]] } })
}

describe('AdminMonitoring', () => {
  beforeEach(() => {
    auth.user.role = 'SUPER_ADMIN'
    configureAuthQueryScope(() => auth.sessionGeneration, () => auth.user.userId)
    fetch.mockReset().mockResolvedValue(apiSuccessDataResponse<typeof adminApi.getMonitoring>(snapshot))
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
    configureAuthQueryScope(() => 0)
  })

  it('preserves gaps, isolated samples, units and Korean local time', () => {
    const heap = metricSamples(snapshot, 'heapUsedBytes')
    expect(heap).toEqual([0, null, 1])
    expect(chartPath(heap, 1, 2).match(/M/g)).toHaveLength(2)
    expect(chartPath(heap, 1, 2)).not.toContain('L')
    expect(metricSamples(snapshot, 'httpP95Seconds')).toEqual([500, null, 0])
    expect(metricSamples(snapshot, 'mcpCallsPerSecond')).toEqual([1, 0, null])
    expect(monitoringTime(0)).toBe('01/01 09:00:00')
  })

  it('distinguishes failed scrapes from missing samples and clears data on role loss', async () => {
    vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
    const wrapper = render()
    await flushPromises()
    expect(fetch).toHaveBeenCalledWith('24h', expect.objectContaining({ signal: expect.anything() }))
    expect(wrapper.findAll('dl').at(0)?.findAll('dd').map(d => d.text())).toEqual([
      '확인 불가', '수집 실패', '확인 불가', '정상',
    ])
    expect(wrapper.text()).toContain('일부 지표')
    expect(wrapper.text()).toContain('50%')
    expect(wrapper.text()).not.toContain('조회 기간에 발생한 경고가 없습니다.')
    auth.user.role = 'ADMIN'
    await nextTick()
    expect(wrapper.find('dl').exists()).toBe(false)
    await wrapper.get('button').trigger('click')
    expect(fetch).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('polls only when visible and never overlaps a slow request', async () => {
    vi.useFakeTimers()
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(true)
    const wrapper = render()
    await vi.advanceTimersByTimeAsync(60_000)
    expect(fetch).not.toHaveBeenCalled()
    hidden.mockReturnValue(false)
    document.dispatchEvent(new Event('visibilitychange'))
    await vi.advanceTimersByTimeAsync(100)
    expect(fetch).toHaveBeenCalledTimes(1)
    fetch.mockImplementationOnce(() => new Promise(() => {}))
    await vi.advanceTimersByTimeAsync(90_000)
    expect(fetch).toHaveBeenCalledTimes(2)
    const config = fetch.mock.calls[1]?.[1]
    wrapper.unmount()
    expect(config?.signal?.aborted).toBe(true)
  })

  it('shows a retry state on a failed refresh without stale readings', async () => {
    vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
    const wrapper = render()
    await flushPromises()
    expect(wrapper.find('dl').exists()).toBe(true)
    fetch.mockRejectedValueOnce(new Error('unavailable'))
    await wrapper.get('button').trigger('click')
    await flushPromises()
    expect(wrapper.find('dl').exists()).toBe(false)
    await wrapper.get('button').trigger('click')
    await flushPromises()
    expect(wrapper.find('dl').exists()).toBe(true)
    wrapper.unmount()
  })
})

import AxeBuilder from '@axe-core/playwright'
import { expect, test } from '@playwright/test'
import { installMockApi, mockUser } from './fixtures/mockApi'

for (const width of [390, 1280]) {
  test(`admin monitoring presents history, missing samples and keyboard chart details at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 840 })
    await installMockApi(page, { authenticated: true })
    await page.route('**/api/v1/users/me', route => route.fulfill({
      json: { success: true, data: { ...mockUser, userId: 1, role: 'SUPER_ADMIN' } },
    }))
    const requested: string[] = []
    await page.route('**/api/v1/admin/monitoring**', route => {
      const range = new URL(route.request().url()).searchParams.get('range')!
      requested.push(range)
      const start = 1797238800
      const step = range === '1h' ? 30 : 720
      const samples = (f: (i: number) => number | null) => Array.from({ length: 121 }, (_, i) => f(i))
      const mib = 1024 ** 2
      return route.fulfill({ json: {
        success: true,
        data: {
          range, start, end: start + 120 * step, step, partial: false,
          series: {
            hostUp: samples(() => 1), backendUp: samples(() => 1), prometheusUp: samples(() => 1),
            memAvailableBytes: samples(i => (450 + Math.sin(i / 8) * 40) * mib),
            memTotalBytes: samples(() => 1910 * mib), swapUsedBytes: samples(() => 190 * mib),
            heapUsedBytes: samples(i => i === 119 ? null : (180 + i % 20 * 14) * mib),
            heapMaxBytes: samples(() => 478 * mib), heapAfterGcBytes: samples(() => 180 * mib),
            httpRps: samples(i => i % 15 / 12), http5xxRps: samples(() => 0),
            httpP95Seconds: samples(i => (i % 15 + 4) / 100),
            httpP99Seconds: samples(i => (i % 12 + 18) / 100),
            notificationPending: samples(() => 0), feedPending: samples(() => 0),
          },
          alerts: [
            { name: 'NoviIsJvmHeapHigh', severity: 'warning', start, end: start + 360 },
            { name: 'NoviIsBackendDown', severity: 'critical', start: start + 600, end: null },
          ],
        },
      } })
    })
    await page.goto('/admin/monitoring')
    await expect(page.getByRole('heading', { level: 1, name: '시스템 모니터링' })).toBeVisible()
    await expect(page.getByText('확인 불가')).toBeVisible()
    await expect(page.getByText('NoviIsJvmHeapHigh')).toBeVisible()
    await expect(page.getByText(/6분/)).toBeVisible()
    await expect(page.getByText('발생 중')).toBeVisible()
    const heap = page.getByRole('slider', { name: 'JVM 힙' })
    await expect(page.getByText('37.7%')).toBeVisible()
    await heap.hover({ position: { x: 0, y: 12 } })
    await expect(heap).toHaveAttribute('aria-valuenow', '0')
    await heap.press('End')
    await heap.press('ArrowLeft')
    await expect(heap).toHaveAttribute('aria-valuetext', /사용량 데이터 없음/)
    await heap.press('End')
    await expect(heap).toHaveAttribute('aria-valuetext', /사용량 180 MiB/)
    await page.getByRole('button', { name: '1시간', exact: true }).click()
    await expect.poll(() => requested.at(-1)).toBe('1h')
    expect(requested[0]).toBe('24h')
    await expect(page.getByText(/30초 간격/)).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    const results = await new AxeBuilder({ page }).include('#app').analyze()
    expect(results.violations.filter(v => v.impact === 'serious' || v.impact === 'critical')).toEqual([])
    await page.getByRole('group', { name: '지표 선택' }).getByRole('button', { name: 'MCP' }).click()
    await expect(page.getByRole('heading', { name: /상주 메모리/ })).toBeVisible()
    await expect(page.getByRole('slider')).toHaveCount(0)
  })
}

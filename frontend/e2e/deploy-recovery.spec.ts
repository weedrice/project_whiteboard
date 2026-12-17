import { expect, test } from '@playwright/test'
import { installMockApi } from './fixtures/mockApi'

// This suite intercepts the HTTP requests made before a worker controls the
// tab. pwa.spec.ts separately exercises a real installed service worker.
const htmlFallback = { status: 200, contentType: 'text/html', body: '<!doctype html><title>Old asset</title>' }

test('retries the current URL once when a deployment removes the entry module', async ({ page }) => {
  await installMockApi(page)
  let requests = 0
  await page.route('**/js/index-*.js', (route) => {
    requests += 1
    return requests === 1 ? route.fulfill(htmlFallback) : route.continue()
  })

  await page.goto('/?view=feed', { waitUntil: 'commit' })
  await expect(page.locator('#app[data-v-app]')).toBeAttached()
  await expect(page).toHaveURL(/\/\?view=feed$/)
  expect(requests).toBe(2)
  await expect.poll(() => page.evaluate(() => sessionStorage.getItem('noviis-boot-retried'))).toBeNull()
})

test('a persistent mixed release stops at a visible retry and recovers after the files return', async ({ page }) => {
  await installMockApi(page)
  let documents = 0
  page.on('request', (request) => {
    if (request.isNavigationRequest()) documents += 1
  })
  await page.route('**/js/index-*.js', (route) => route.fulfill(htmlFallback))
  await page.route('**/assets/components-*.css', (route) => route.fulfill({ ...htmlFallback, status: 404 }))
  await page.goto('/', { waitUntil: 'commit' })
  const retry = page.getByRole('alert').getByRole('button')
  await expect(retry).toBeVisible()
  expect(documents).toBe(2)
  await page.unroute('**/js/index-*.js')
  await page.unroute('**/assets/components-*.css')
  await retry.click()
  await expect(page.locator('#app[data-v-app]')).toBeAttached()
  expect(documents).toBe(3)
})

test('a blocked retry marker cannot cause a reload loop', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(window, 'sessionStorage', { get() { throw new Error('storage disabled') } })
  })
  let requests = 0
  await page.route('**/js/index-*.js', (route) => {
    requests += 1
    return route.fulfill(htmlFallback)
  })
  await page.goto('/')
  await expect(page.getByRole('alert').getByRole('button')).toBeVisible()
  expect(requests).toBe(1)
})

test('a repeatedly missing lazy chunk reaches the bundled error page after one reload', async ({ page }) => {
  await installMockApi(page)
  let documents = 0
  page.on('request', (request) => {
    if (request.isNavigationRequest()) documents += 1
  })
  await page.route('**/js/AllBoardsPage-*.js', (route) => route.fulfill(htmlFallback))
  await page.goto('/boards/', { waitUntil: 'commit' })
  await expect(page).toHaveURL(/\/error\?status=500$/)
  await expect(page.locator('#app h1').first()).toBeVisible()
  expect(documents).toBe(2)
  await page.unroute('**/js/AllBoardsPage-*.js')
  await page.getByRole('button', { name: /다시 시도|Retry|Try again/i }).first().click()
  await expect(page).toHaveURL(/\/boards\/$/)
  await expect(page.locator('#app[data-v-app]')).toBeAttached()
})

test('a failed menu navigation opens the intended page after the version change', async ({ page }) => {
  await installMockApi(page)
  let documents = 0
  page.on('request', (request) => {
    if (request.isNavigationRequest()) documents += 1
  })
  await page.route('**/js/AllBoardsPage-*.js', (route) =>
    documents === 1 ? route.fulfill(htmlFallback) : route.continue())
  await page.goto('/')
  await page.locator('main a[href="/boards/"]').first().click()
  await expect(page).toHaveURL(/\/boards\/?$/)
  await expect(page.locator('#app[data-v-app]')).toBeAttached()
  expect(documents).toBe(2)
})

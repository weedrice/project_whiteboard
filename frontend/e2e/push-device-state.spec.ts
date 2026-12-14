import { expect, test, type Page } from '@playwright/test'
import { installMockApi, mockSettings } from './fixtures/mockApi'

async function installBrowserPush(page: Page) {
  await page.addInitScript(() => {
    let subscribed = true
    const subscription = {
      endpoint: 'https://push.example/device-b',
      options: { applicationServerKey: new Uint8Array([1, 2, 3]).buffer },
      toJSON: () => ({ keys: { p256dh: 'test-key', auth: 'test-auth' } }),
      unsubscribe: async () => {
        subscribed = false
        return true
      },
    }
    Object.defineProperty(navigator.serviceWorker, 'getRegistration', {
      configurable: true,
      value: async () => ({ active: {}, pushManager: { getSubscription: async () => subscribed ? subscription : null } }),
    })
    Object.defineProperty(Notification, 'permission', { configurable: true, get: () => 'granted' })
    Object.defineProperty(Notification, 'requestPermission', { configurable: true, value: async () => 'granted' })
  })
}

test('after a failed settings prefetch, the settings page restores this browser before checking membership', async ({ page }) => {
  await installMockApi(page, { authenticated: true })
  await installBrowserPush(page)
  const settings = Promise.withResolvers<void>()
  let prefetch = true
  let restored = false
  const membershipChecks: boolean[] = []
  await page.route('**/api/v1/users/me/settings', async route => {
    // The route guard normally populates the settings cache before the form mounts.
    if (prefetch) {
      prefetch = false
      return route.fulfill({ status: 408, json: { success: false, error: { message: 'Request timeout' } } })
    }
    await settings.promise
    await route.fulfill({ json: { success: true, data: { ...mockSettings, pushEnabled: true } } })
  })
  await page.route('**/api/v1/push/public-key', route => route.fulfill({
    json: { success: true, data: { enabled: true, publicKey: 'AQID' } },
  }))
  await page.route('**/api/v1/users/me/push-subscriptions/restore', route => {
    restored = true
    return route.fulfill({ json: { success: true, data: true } })
  })
  await page.route('**/api/v1/users/me/push-subscriptions/status', route => {
    membershipChecks.push(restored)
    return route.fulfill({ json: { success: true, data: restored } })
  })
  const publicKey = page.waitForResponse('**/api/v1/push/public-key')
  await page.goto('/mypage/settings#notifications')
  await publicKey
  settings.resolve()
  await expect(page.getByText('이 브라우저에서 푸시 알림을 받고 있습니다.')).toBeVisible()
  await expect(page.getByRole('button', { name: '브라우저 푸시 복구' })).toBeDisabled()
  expect(membershipChecks).toEqual([true])
})

for (const initiallyRegistered of [false, true]) {
  test(initiallyRegistered
    ? 'repairs after refreshed settings report that another device removed all subscriptions'
    : 'repairs this browser when only another device remains registered', async ({ page }) => {
    await installMockApi(page, { authenticated: true })
    await installBrowserPush(page)
    let currentEndpointRegistered = initiallyRegistered
    let accountEnabled = true
    let settingsUpdates = 0
    let settingsReadsAfterRemoval = 0
    let statusLookups = 0
    let settings = { ...mockSettings }
    const registrations: Array<{ endpoint: string }> = []
    await page.route('**/api/v1/users/me/settings', (route) => {
      if (route.request().method() === 'PUT') {
        settings = { ...settings, ...route.request().postDataJSON() }
        settingsUpdates++
      } else if (!accountEnabled) {
        settingsReadsAfterRemoval++
      }
      return route.fulfill({
        status: 200, contentType: 'application/json',
        body: JSON.stringify({ success: true, data: { ...settings, pushEnabled: accountEnabled } }),
      })
    })
    await page.route('**/api/v1/push/public-key', (route) => route.fulfill({
      status: 200, contentType: 'application/json', body: JSON.stringify({ success: true, data: { enabled: true, publicKey: 'AQID' } }),
    }))
    await page.route('**/api/v1/users/me/push-subscriptions**', (route) => {
      const payload = route.request().postDataJSON() as { endpoint: string }
      expect(payload.endpoint).toBe('https://push.example/device-b')
      const path = new URL(route.request().url()).pathname
      if (path.endsWith('/restore')) {
        return route.fulfill({
          status: 200, contentType: 'application/json', body: JSON.stringify({ success: true, data: false }),
        })
      }
      const statusLookup = path.endsWith('/status')
      if (statusLookup) statusLookups++
      if (!statusLookup) {
        registrations.push(payload)
        currentEndpointRegistered = true
        accountEnabled = true
      }
      return route.fulfill({
        status: statusLookup ? 200 : 201, contentType: 'application/json',
        body: JSON.stringify({ success: true, data: statusLookup ? currentEndpointRegistered : { subscriptionId: 2, endpoint: payload.endpoint } }),
      })
    })

    await page.goto('/mypage/settings#notifications')
    const repair = page.getByRole('button', { name: '브라우저 푸시 복구', exact: true })
    if (initiallyRegistered) {
      await expect(repair).toBeDisabled()
      await expect.poll(() => statusLookups).toBe(1)
      currentEndpointRegistered = false
      accountEnabled = false
      await page.locator('#settings-general-tab').click()
      await page.locator('#general select').first().selectOption(settings.theme === 'LIGHT' ? 'DARK' : 'LIGHT')
      await page.locator('#general').getByRole('button').click()
      await expect.poll(() => settingsUpdates).toBe(1)
      await expect.poll(() => settingsReadsAfterRemoval).toBeGreaterThan(0)
      await page.locator('#settings-notifications-tab').click()
      expect(statusLookups).toBe(1)
      await expect(repair).toBeEnabled()

      // Re-registering only the other device must not revive this device's old status.
      accountEnabled = true
      await page.locator('#settings-general-tab').click()
      await page.locator('#general select').first().selectOption(settings.theme === 'LIGHT' ? 'DARK' : 'LIGHT')
      const refreshedSettings = page.waitForResponse((response) =>
        response.request().method() === 'GET' && new URL(response.url()).pathname === '/api/v1/users/me/settings')
      await page.locator('#general').getByRole('button').click()
      await expect.poll(() => settingsUpdates).toBe(2)
      const response = await refreshedSettings
      await response.finished()
      expect((await response.json()).data.pushEnabled).toBe(true)
      await expect(page.locator('#general').getByRole('status')).toHaveText('설정이 저장되었습니다.')
      await page.locator('#settings-notifications-tab').click()
      expect(statusLookups).toBe(1)
    }
    await expect(repair).toBeEnabled()
    await repair.click()
    await expect.poll(() => registrations.length).toBe(1)
    await expect(repair).toBeDisabled()
  })
}

for (const inactiveFamily of [true, false]) {
  test(inactiveFamily
    ? 'restores the existing push keys after a terminal refresh and same-account login in the open tab'
    : 'detaches the browser when its cookie is lost but the server still has an active push binding', async ({ page }) => {
    const state = await installMockApi(page, { authenticated: true })
    await installBrowserPush(page)
    let paused = false
    let resumed = false
    let subscriptionsCreated = 0
    let recoveryChecks = 0
    await page.route('**/api/v1/push/subscription-recovery-status', route => {
      expect(route.request().headers().authorization).toBeUndefined()
      expect(route.request().postDataJSON().keys).toEqual({ p256dh: 'test-key', auth: 'test-auth' })
      recoveryChecks++
      return route.fulfill({ json: { success: true, data: paused } })
    })
    await page.route('**/api/v1/users/me/settings', route => route.fulfill({
      status: state.authenticated ? 200 : 401,
      json: state.authenticated
        ? { success: true, data: { ...mockSettings, pushEnabled: true } }
        : { success: false, error: { code: 'C004' } },
    }))
    await page.route('**/api/v1/push/public-key', route => route.fulfill({
      json: { success: true, data: { enabled: true, publicKey: 'AQID' } },
    }))
    await page.route('**/api/v1/users/me/push-subscriptions**', route => {
      const request = route.request()
      const path = new URL(request.url()).pathname
      if (path.endsWith('/restore')) {
        const canResume = paused && request.headers().authorization === 'Bearer access-login'
        if (canResume) {
          expect(request.postDataJSON()).toMatchObject({
            endpoint: 'https://push.example/device-b', keys: { p256dh: 'test-key', auth: 'test-auth' },
          })
          resumed = true
          paused = false
        }
        return route.fulfill({ json: { success: true, data: canResume } })
      }
      if (path.endsWith('/status')) return route.fulfill({ json: { success: true, data: !paused } })
      if (request.method() === 'POST') subscriptionsCreated++
      return route.fulfill({ json: { success: true, data: null } })
    })

    await page.goto('/mypage/settings#notifications')
    const repair = page.getByRole('button', { name: '브라우저 푸시 복구', exact: true })
    await expect(repair).toBeDisabled()
    await page.locator('#settings-general-tab').click()
    await page.locator('#general select').first().selectOption('DARK')
    paused = inactiveFamily
    state.authenticated = false
    await page.locator('#general').getByRole('button').click()
    await expect(page).toHaveURL(/\/login[?]/)
    await expect.poll(() => recoveryChecks).toBeGreaterThan(0)
    await expect.poll(() => page.evaluate(async () => {
      const registration = await navigator.serviceWorker.getRegistration()
      return Boolean(await registration?.pushManager.getSubscription())
    })).toBe(inactiveFamily)
    await page.locator('#login-id').fill('tester')
    await page.locator('#password').fill('password')
    await page.locator('form button[type="submit"]').click()
    await expect(page).not.toHaveURL(/\/login[?]/)
    await expect.poll(() => resumed).toBe(inactiveFamily)
    expect(subscriptionsCreated).toBe(0)
  })
}

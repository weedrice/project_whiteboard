import { expect, test } from '@playwright/test'
import { installMockApi, login, mockUser } from './fixtures/mockApi'

test('login succeeds and a protected route redirects unauthenticated users', async ({ page }) => {
  await installMockApi(page)
  await page.goto('/mypage/settings')
  await expect(page).toHaveURL(/\/login\?redirect=/)

  await page.locator('#login-id').fill('tester')
  await page.locator('#password').fill('password')
  await page.locator('form button[type="submit"]').click()
  await expect(page).toHaveURL(/\/mypage\/settings/)
})

test('a 401 refreshes once and retries the original request', async ({ page }) => {
  // The storage key is removed immediately, so check the event seen by a second tab.
  const observer = await page.context().newPage()
  await observer.route('**/refresh-observer', route => route.fulfill({ contentType: 'text/html', body: '<body></body>' }))
  await observer.goto('/refresh-observer')
  await observer.evaluate(() => {
    window.addEventListener('storage', event => {
      if (event.key !== 'noviisAuthRefreshEvent' || !event.newValue) return
      const signal = JSON.parse(event.newValue)
      if (signal.type === 'refresh-result') document.body.textContent = Object.keys(signal).sort().join(',')
    })
  })
  const state = await installMockApi(page, { homeUnauthorizedOnce: true })
  await login(page)

  await expect(page.getByRole('heading', { level: 1 })).toBeAttached()
  await expect.poll(() => state.homeCount).toBe(2)
  await expect.poll(() => state.refreshCount).toBeGreaterThanOrEqual(1)
  await expect(observer.locator('body')).toHaveText('at,nonce,sessionId,sourceId,type')
})

for (const verified of [true, false]) {
  test(`changing the recovery email requires the current password (email verified: ${verified})`, async ({ page }) => {
    await installMockApi(page, { authenticated: true })
    const profile = { ...mockUser, isEmailVerified: verified, emailVerified: verified }
    const newEmail = 'new-address@example.com'
    const emptyPage = { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true }
    await page.route(/\/api\/v1\/users\/me\/(posts|comments)\?/, route =>
      route.fulfill({ json: { success: true, data: emptyPage } }))
    await page.route('**/api/v1/users/me/agents', route =>
      route.fulfill({ json: { success: true, data: { agents: [] } } }))
    await page.route('**/api/v1/users/me', route => route.fulfill({ json: { success: true, data: profile } }))
    const sendResponse = Promise.withResolvers<void>()
    await page.route('**/api/v1/auth/email/send-verification', async route => {
      await sendResponse.promise
      await route.fulfill({ json: { success: true } })
    })
    await page.route('**/api/v1/auth/email/verify', route => route.fulfill({
      json: { success: true, data: { verificationTicket: 'new-mailbox-proof' } },
    }))
    await page.route('**/api/v1/users/me/email-verification', async route => {
      expect(route.request().postDataJSON()).toEqual({
        email: newEmail, verificationTicket: 'new-mailbox-proof', currentPassword: 'test-password',
      })
      Object.assign(profile, { email: newEmail, isEmailVerified: true, emailVerified: true })
      await route.fulfill({ json: { success: true } })
    })

    await page.goto('/mypage')
    await page.getByRole('button', { name: verified ? '이메일 변경' : '미인증' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByRole('heading', { name: verified ? '이메일 변경' : '이메일 인증이 필요합니다.' })).toBeVisible()
    const sendCode = dialog.getByRole('button', { name: '인증 코드 발송' })
    if (verified) await expect(sendCode).toBeDisabled()
    const email = dialog.locator('#email-verification-email')
    await email.fill(newEmail)
    await sendCode.click()
    await expect(email).toBeDisabled()
    sendResponse.resolve()
    await dialog.locator('#email-verification-code').fill('123456')
    const confirm = dialog.getByRole('button', { name: '인증하기' })
    await expect(confirm).toBeDisabled()
    await dialog.locator('#email-verification-current-password').fill('test-password')
    await confirm.click()
    await expect(dialog).toBeHidden()
    await expect(page.getByText(newEmail, { exact: false })).toBeVisible()
  })
}

test('OAuth callback hydrates the user or returns to login on failure', async ({ page }) => {
  const state = await installMockApi(page, { authenticated: true })
  await page.goto('/auth/oauth/callback?accessToken=must-be-cleared')
  await expect(page).toHaveURL('/')
  expect(new URL(page.url()).search).toBe('')
  expect(state.refreshCount).toBe(1)

  state.authenticated = false
  await page.goto('/auth/oauth/callback')
  await expect(page).toHaveURL('/login')
})

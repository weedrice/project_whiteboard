import { expect, test } from '@playwright/test'
import { installMockApi, mockUser } from './fixtures/mockApi'

test('an existing NSFW schedule needs an explicit decision after the space disables NSFW', async ({ page }) => {
  await installMockApi(page, { authenticated: true, boardAllowsNsfw: false })
  const scheduled = {
    scheduledPostId: 44, userId: mockUser.userId, boardUrl: 'general', categoryId: 1, status: 'SCHEDULED',
    title: 'Scheduled post', contents: '<p>Scheduled body</p>', isNsfw: true, scheduledAt: '2099-07-20T12:00',
  }
  const writes: unknown[] = []
  await page.route('**/api/v1/scheduled-posts/44', route => {
    if (route.request().method() === 'PUT') writes.push(route.request().postDataJSON())
    return route.fulfill({ json: { success: true, data: scheduled } })
  })
  await page.goto('/scheduled-posts/44/edit')
  await expect(page.locator('#title')).toHaveValue(scheduled.title)
  await page.locator('#title').fill('Changed title')
  const save = page.getByRole('button', { name: '예약 수정', exact: true })
  await expect(page.locator('.nv-compose-page').getByText(/NSFW/)).toHaveCount(0)
  const warning = page.getByRole('alert').filter({ hasText: '민감한 콘텐츠 표시' })
  await expect(warning).toBeVisible()
  await expect(save).toBeDisabled()
  expect(writes).toHaveLength(0)
  await warning.getByRole('button', { name: '표시 해제' }).click()
  await expect(warning).toHaveCount(0)
  expect(writes).toHaveLength(0)
  await save.click()
  await expect.poll(() => writes).toEqual([expect.objectContaining({ title: 'Changed title', isNsfw: false })])
})

test('editing just the title preserves an existing NSFW mark on a board that disables new marks', async ({ page }) => {
  const state = await installMockApi(page, { authenticated: true, boardAllowsNsfw: false, postIsNsfw: true })
  await page.goto('/board/general/post/1/edit')
  const title = page.locator('#title')
  await expect(title).toHaveValue('Accessible post')
  await page.getByRole('button', { name: '게시글 설정' }).click()
  await expect(page.locator('.nv-compose-page').getByText(/NSFW/)).toHaveCount(0)
  await title.fill('Updated title')
  await page.locator('.nv-compose-header button').last().click()
  await expect.poll(() => state.writes.find(write => write.method === 'PUT')?.payload)
    .toMatchObject({ title: 'Updated title', isNsfw: true })
})

test('original read failure stays blocked and a later edit preserves the original body', async ({ page }) => {
  const state = await installMockApi(page, { authenticated: true, postContents: '<p>Keep the original body</p>' })
  let failDetail = true
  await page.route(/\/api\/v1\/posts\/1(?:\?.*)?$/, async route => {
    if (route.request().method() === 'GET' && failDetail) {
      await route.fulfill({
        status: 503, contentType: 'application/json',
        body: JSON.stringify({ success: false, error: { code: 'INTERNAL_SERVER_ERROR', message: 'Temporarily unavailable' } }),
      })
    } else await route.fallback()
  })
  await page.goto('/board/general/post/1/edit')
  const composer = page.locator('.nv-compose-page')
  // The route author guard rejects the initial failure before mounting the form.
  // Component-level failures and retry are covered by PostFormLoading.spec.ts.
  await expect(page).toHaveURL(/\/error\?status=500/)
  await expect(page.locator('#title')).toHaveCount(0)
  await page.keyboard.press('Control+Enter')
  expect(state.writes).toHaveLength(0)
  expect(state.draftSaveCount).toBe(0)
  expect(state.draftRecoveryCount).toBe(0)

  failDetail = false
  await page.goto('/board/general/post/1/edit')
  await expect(page.locator('#title')).toHaveValue('Accessible post')
  await expect(page.locator('.ProseMirror')).toContainText('Keep the original body')
  await expect(composer.locator('.nv-compose-header button').last()).toBeEnabled()
  await page.locator('#title').fill('Safe edit after retry')
  await composer.locator('.nv-compose-header button').last().click()
  await expect.poll(() => state.writes.filter(write => write.method === 'PUT').length).toBe(1)
  expect(state.writes.find(write => write.method === 'PUT')?.payload).toMatchObject({
    title: 'Safe edit after retry', contents: '<p>Keep the original body</p>',
  })
})

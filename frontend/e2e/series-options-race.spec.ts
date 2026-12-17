import { expect, test } from '@playwright/test'
import { installMockApi } from './fixtures/mockApi'

test('keeps the category, title and editor in view with settings closed on a narrow phone', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 844 })
  await installMockApi(page, { authenticated: true })
  await page.goto('/board/general/write')
  const editor = page.getByRole('textbox', { name: '내용', exact: true })
  await expect(editor).toBeInViewport()
  await expect(page.locator('#series')).toBeHidden()
  const category = await page.locator('#category').boundingBox()
  const title = await page.locator('#title').boundingBox()
  const settings = await page.getByRole('button', { name: '게시글 설정' }).boundingBox()
  expect(Math.abs(settings!.y - category!.y)).toBeLessThan(4)
  expect(category!.y + category!.height).toBeLessThanOrEqual(title!.y)
  expect(title!.y + title!.height).toBeLessThanOrEqual((await editor.boundingBox())!.y)
  const actions = await page.locator('.nv-compose-header button').evaluateAll(buttons =>
    buttons.map(button => button.getBoundingClientRect().top))
  expect(actions).toHaveLength(3)
  expect(Math.max(...actions) - Math.min(...actions)).toBeLessThan(4)
})

for (const width of [390, 1280]) {
  test(`preserves existing series when a creation completes before the initial list at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 1000 })
    await installMockApi(page, { authenticated: true })
    let releaseList!: () => void
    const listGate = new Promise<void>(resolve => { releaseList = resolve })
    let listRequested = false
    let listCompleted = false
    let createdTitle: string | undefined
    await page.route('**/api/v1/users/me/post-series', async route => {
      if (route.request().method() === 'GET') {
        listRequested = true
        await listGate
        await route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify({ success: true, data: [{ seriesId: 1, title: 'Existing series' }] }),
        })
        listCompleted = true
        return
      }
      if (route.request().method() === 'POST') {
        createdTitle = route.request().postDataJSON().title
        await route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify({ success: true, data: { seriesId: 2, title: createdTitle } }),
        })
        return
      }
      await route.fallback()
    })

    try {
      await page.goto('/board/general/write')
      await expect.poll(() => listRequested).toBe(true)
      const toggle = page.getByRole('button', { name: '게시글 설정' })
      const newSeriesInput = page.locator('#new-series')
      const seriesSelect = page.locator('#series')
      await expect(toggle).toHaveAttribute('aria-expanded', 'false')
      await expect(newSeriesInput).toBeHidden()
      await toggle.click()
      await expect(page.locator('.nv-compose-page').getByText(/NSFW/)).toHaveCount(0)
      await expect(newSeriesInput).toBeVisible()
      await newSeriesInput.fill('Created while loading')
      await newSeriesInput.press('Enter')
      await expect(seriesSelect).toHaveValue('2')
      expect(createdTitle).toBe('Created while loading')
      expect(listCompleted).toBe(false)

      releaseList()
      await expect(seriesSelect.locator('option')).toHaveText([
        '시리즈 없음', 'Existing series', 'Created while loading',
      ])
      await expect(seriesSelect).toHaveValue('2')
      await seriesSelect.selectOption('1')
      await expect(seriesSelect).toHaveValue('1')
      await expect(seriesSelect.locator('option[value="2"]')).toHaveCount(1)
      await page.locator('#spoiler').check()
      await page.locator('#secret').check()
      await toggle.click()
      const summary = page.locator('.nv-compose-settings-summary')
      await expect(summary).toContainText('Existing series')
      await expect(summary).toContainText('비밀글')
      await expect(summary).toContainText('스포일러')
      await page.setViewportSize({ width: width === 390 ? 1280 : 390, height: 1000 })
      await toggle.click()
      await expect(seriesSelect).toHaveValue('1')
      await expect(page.locator('#secret')).toBeChecked()
      await expect(page.locator('#spoiler')).toBeChecked()
    } finally {
      releaseList()
    }
  })
}

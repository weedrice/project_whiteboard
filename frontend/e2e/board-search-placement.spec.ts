import { expect, test } from '@playwright/test'
import { installMockApi } from './fixtures/mockApi'

for (const width of [320, 390, 639, 640, 768, 819, 820, 1280]) {
  test(`board search and writing use responsive placement at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 844 })
    await installMockApi(page, { authenticated: true })
    const requests: URL[] = []
    await page.route('**/api/v1/**', async (route) => {
      const url = new URL(route.request().url())
      if (!['/api/v1/boards/general/posts', '/api/v1/search/posts'].includes(url.pathname)) return route.fallback()
      requests.push(url)
      const pageIndex = Number(url.searchParams.get('page') ?? 0)
      const filtered = url.searchParams.get('q') === 'needle'
      const content = Array.from({ length: filtered ? 1 : 20 }, (_, index) => ({
        postId: pageIndex * 20 + index + 1, title: filtered ? 'Needle result' : `Board post ${pageIndex * 20 + index + 1}`,
        boardUrl: 'general', boardName: 'General', rowNum: 1057, likeCount: 37, viewCount: 1203, commentCount: 3,
        category: { categoryId: 2, name: '일본어' }, hasImage: true,
        author: { userId: 7, displayName: 'Tester' }, createdAt: '2026-10-01T09:00:00',
      }))
      await route.fulfill({ json: { success: true, data: {
        content, number: pageIndex, size: 20, totalElements: filtered ? 1 : 100,
        totalPages: filtered ? 1 : 5, first: pageIndex === 0, last: filtered || pageIndex === 4,
      } } })
    })
    await page.goto('/board/general/')
    const firstPost = page.locator(width < 640 ? '.nv-post-card' : 'tbody tr').first()
    await expect(firstPost).toContainText('Board post 1')
    await expect(page.locator('.nv-board-header-panel h1')).toHaveCSS('font-size', width < 640 ? '20px' : '24px')
    await expect(page.locator('.nv-board-filter-chip').first()).toHaveCSS('font-size', '13px')
    const search = page.locator('#board-search-input')
    await expect(search).toHaveCount(1)
    await search.scrollIntoViewIfNeeded()
    await expect(search).toBeInViewport()
    const searchBox = await search.boundingBox()
    const postBox = await firstPost.boundingBox()
    const write = page.locator('.nv-board-search-write-btn')
    await expect(write).toHaveCount(1)
    await expect(write).toHaveAttribute('href', '/board/general/write')
    await expect(write).toHaveAccessibleName('글쓰기')
    const density = page.locator('.nv-board-density-control')
    await expect(density).toHaveCount(1)
    const compact = density.getByRole('button', { name: '컴팩트', exact: true })
    const writeBox = await write.boundingBox()
    if (width < 640) {
      await expect(page.locator('.nv-board-header-panel .nv-board-write-btn')).toHaveCount(0)
      expect(searchBox!.y + searchBox!.height).toBeLessThan(postBox!.y)
      expect(writeBox!.y + writeBox!.height).toBeLessThan(postBox!.y)
      const submitBox = await page.locator('.nv-board-search-btn').boundingBox()
      const scopeBox = await page.locator('#board-search-type').boundingBox()
      const sortBox = await page.getByRole('combobox', { name: '정렬', exact: true }).boundingBox()
      expect(scopeBox!.y).toBeCloseTo(searchBox!.y, 0)
      expect(submitBox!.y).toBeCloseTo(searchBox!.y, 0)
      expect(submitBox!.x + submitBox!.width).toBeLessThanOrEqual(width)
      expect(sortBox!.y).toBeCloseTo(writeBox!.y, 0)
      const railBox = await page.locator('.nv-board-filter-rail').boundingBox()
      const densityBox = await density.boundingBox()
      expect(railBox!.width).toBeGreaterThanOrEqual(postBox!.width - 24)
      expect(sortBox!.x + sortBox!.width).toBeLessThanOrEqual(densityBox!.x)
      expect(densityBox!.x + densityBox!.width).toBeLessThanOrEqual(writeBox!.x)
      expect(writeBox!.x + writeBox!.width).toBeLessThanOrEqual(postBox!.x + postBox!.width)
      const title = firstPost.locator('.nv-post-title-text')
      await expect(title).toHaveCSS('font-size', '15px')
      const titleBox = await title.boundingBox()
      const badgeBox = await firstPost.locator('.nv-post-badge-category').boundingBox()
      const time = firstPost.locator('time')
      const timeBox = await time.boundingBox()
      const postLink = firstPost.getByRole('link', { name: '일본어 Board post 1', exact: true })
      await expect(postLink).toHaveAccessibleDescription(await time.innerText())
      expect(titleBox!.y).toBeGreaterThan(Math.max(badgeBox!.y, timeBox!.y))
      expect(titleBox!.width).toBeGreaterThanOrEqual(postBox!.width - 33)
      await expect(title).toBeInViewport()
    } else {
      const table = page.locator('#board-post-list table')
      const region = page.locator('#board-post-list .nv-base-table [role="region"]')
      expect(await region.evaluate(element => element.scrollWidth - element.clientWidth)).toBe(0)
      const date = firstPost.locator('td').last()
      if (width < 1024) await expect(date).toHaveCSS('font-size', '13px')
      expect(await date.evaluate(element => element.scrollWidth - element.clientWidth)).toBe(0)
      const tableBox = await table.boundingBox()
      const titleBox = await firstPost.locator('td:has(.nv-post-title-cell)').boundingBox()
      expect(titleBox!.width / tableBox!.width).toBeGreaterThan(width >= 1024 ? 0.45 : 0.3)
      const lastPostBox = await page.locator('tbody tr').last().boundingBox()
      expect(searchBox!.y).toBeGreaterThan(lastPostBox!.y + lastPostBox!.height)
      expect(writeBox!.y).toBeGreaterThan(lastPostBox!.y + lastPostBox!.height)
    }
    expect(requests.every((url) => Number(url.searchParams.get('page') ?? 0) === 0)).toBe(true)
    await compact.click()
    await expect(compact).toHaveAttribute('aria-pressed', 'true')
    if (width < 640) await expect(firstPost.locator('.nv-post-title-text')).toHaveCSS('font-size', '14px')
    await search.fill('needle')
    await search.press('Enter')
    await expect(firstPost).toContainText('Needle result')
    await expect.poll(() => requests.at(-1)?.searchParams.get('q')).toBe('needle')
    await expect(search).toHaveValue('needle')
    await search.fill('unsent query')
    const resizedWidth = width < 640 ? 1280 : 390
    await page.setViewportSize({ width: resizedWidth, height: 844 })
    await expect(search).toHaveCount(1)
    await expect(search).toHaveValue('unsent query')
    await expect(write).toHaveCount(1)
    await expect(compact).toHaveAttribute('aria-pressed', 'true')
    const resizedPost = page.locator(resizedWidth < 640 ? '.nv-post-card' : 'tbody tr').first()
    await expect(resizedPost).toContainText('Needle result')
    await expect.poll(() => search.evaluate((input) => {
      const list = document.querySelector('#board-post-list .nv-post-card, #board-post-list tbody tr')
      return list ? Boolean(input.compareDocumentPosition(list) & Node.DOCUMENT_POSITION_FOLLOWING) : null
    })).toBe(resizedWidth < 640)
  })
}

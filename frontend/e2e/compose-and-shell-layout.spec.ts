import { expect, test } from '@playwright/test'
import { installMockApi } from './fixtures/mockApi'

test('global search and footer adapt without splitting legal links or isolating separators', async ({ page }) => {
  await installMockApi(page, { authenticated: true })
  await page.setViewportSize({ width: 320, height: 844 })
  await page.goto('/terms')
  await expect(page.locator('main h1')).toBeVisible()
  for (const width of [320, 390, 640, 767, 768, 1280]) {
    await page.setViewportSize({ width, height: 844 })
    const header = page.locator('.nv-topnav')
    if (width < 640) {
      await header.getByRole('button', { name: '전체 검색' }).click()
      await expect(header.getByRole('combobox', { name: '전체 검색' })).toBeFocused()
      await header.getByRole('button', { name: '취소' }).click()
    } else {
      await expect(header.getByRole('combobox', { name: '전체 검색' })).toBeVisible()
    }

    const footer = page.locator('.nv-footer')
    await footer.scrollIntoViewIfNeeded()
    await expect(footer.locator('nav a')).toHaveCount(3)
    for (const link of await footer.locator('nav a').all()) {
      await expect(link).toBeInViewport()
      await expect(link).toHaveCSS('font-size', '13px')
      expect(await link.evaluate(el => {
        const range = document.createRange()
        range.selectNodeContents(el)
        const rect = el.getBoundingClientRect()
        return range.getClientRects().length === 1 && rect.left >= 0 && rect.right <= window.innerWidth
      })).toBe(true)
    }
    if (width < 768) {
      await expect(footer.locator('.nv-footer-separator:visible, .nv-footer-commit:visible')).toHaveCount(0)
      const nav = await page.locator('.nv-mobile-nav').boundingBox()
      const lastLine = await footer.locator('.nv-footer-copy').boundingBox()
      expect(lastLine!.y + lastLine!.height).toBeLessThanOrEqual(nav!.y + 1)
    } else {
      await expect(footer.locator('.nv-footer-commit')).toBeVisible()
    }
  }
})

test('phone toolbar keeps the writing surface visible and retains the draft across tool changes', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 844 })
  await installMockApi(page, { authenticated: true })
  await page.goto('/board/general/write')
  const editor = page.getByRole('textbox', { name: '내용', exact: true })
  const toolbar = page.locator('.tiptap-quick-tools')
  const more = toolbar.getByRole('button', { name: '더보기' })
  const focus = toolbar.getByRole('button', { name: '집중 모드', exact: true })
  await expect(more).toHaveAttribute('aria-expanded', 'false')
  await expect(focus).toBeInViewport()
  await expect(editor).toBeInViewport()
  const editorBox = await editor.boundingBox()
  expect(editorBox!.y + 3 * 24).toBeLessThan(844)
  expect(await toolbar.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true)
  const hint = page.getByText('내용을 입력해 주세요.', { exact: true })
  await expect(hint).toBeVisible()
  await expect(hint).toHaveCSS('font-size', '14px')
  await editor.fill('작성 중인 문장')
  await expect(editor).toHaveCSS('font-size', '14px')
  await expect(hint).toBeHidden()
  await more.focus()
  await more.press('Enter')
  await expect(page.getByRole('button', { name: '찾기·바꾸기', exact: true })).toBeVisible()
  await more.press('Space')
  await expect(more).toHaveAttribute('aria-expanded', 'false')
  await focus.click()
  await expect(page.getByRole('dialog', { name: '집중 모드' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(editor).toHaveText('작성 중인 문장')
  await expect(page.locator('.nv-mobile-nav')).toBeHidden()
  expect(await page.locator('footer').evaluate(el => parseFloat(getComputedStyle(el).paddingBottom))).toBeLessThan(20)
})

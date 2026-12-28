import { expect, test } from '@playwright/test'
import { installMockApi, mockUser } from './fixtures/mockApi'

for (const [day, season, hasAccessory] of [
  ['2026-01-15', 'new-year', false],
  ['2026-03-15', 'spring', true],
  ['2026-07-15', 'summer', true],
  ['2026-10-31', 'halloween', true],
  ['2026-12-15', 'winter', false],
  ['2026-12-25', 'winter', true],
] as const) {
  test(`${season} decorations preserve the home link and respect reduced motion on ${day}`, async ({ page }) => {
    await page.clock.setFixedTime(new Date(`${day}T12:00:00+09:00`))
    await installMockApi(page, { authenticated: false })
    await page.emulateMedia({ reducedMotion: 'no-preference' })
    await page.goto('/terms')
    const home = page.getByRole('link', { name: '노비스 홈', exact: true })
    const accessory = home.locator('.logo-accessory')
    const particles = home.locator('.logo-particles')
    const layers = hasAccessory ? [particles, accessory] : [particles]
    for (const width of [320, 1280]) {
      await page.setViewportSize({ width, height: 900 })
      for (const layer of layers) {
        await expect(layer).toBeVisible()
        await expect(layer).toHaveAttribute('data-season', season)
        await expect(layer).toHaveAttribute('aria-hidden', 'true')
        await expect(layer).toHaveCSS('pointer-events', 'none')
      }
      if (!hasAccessory) await expect(accessory).toHaveCount(0)
      await expect(home.locator('img:visible')).toHaveCSS('height', '32px')
      await expect(home).toHaveCSS('height', '44px')
    }
    const animation = season === 'new-year' || season === 'summer'
      ? () => particles.locator(':scope > i:first-child').evaluate(el => getComputedStyle(el).animationName)
      : () => particles.evaluate(el => getComputedStyle(el, '::before').animationName)
    await expect.poll(animation).not.toBe('none')
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await expect.poll(animation).toBe('none')
    for (const layer of layers) await expect(layer).toBeVisible()
    await home.click()
    await expect(page).toHaveURL(/\/$/)
  })
}

for (const authenticated of [false, true]) {
  for (const width of [320, 390, 639, 640, 700, 767, 768, 1280]) {
    test(`space navigation remains available at ${width}px (${authenticated ? 'member' : 'guest'})`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 })
      const postContents = '<p>Post body</p><h2>Section title</h2>' + '<p>Post body</p>'.repeat(39)
      await installMockApi(page, { authenticated, postContents })
      if (authenticated) {
        await page.route('**/api/v1/users/me', (route) => route.fulfill({ json: {
          success: true, data: { ...mockUser, displayName: '스페이스를둘러보는긴이름사용자' },
        } }))
      }
      await page.goto('/board/general/post/1')
      const postTitle = page.getByRole('heading', { name: 'Accessible post' })
      await expect(postTitle).toBeVisible()
      await expect(postTitle).toHaveCSS('font-size', width < 640 ? '20px' : '24px')
      await expect(page.getByRole('heading', { name: 'Section title' })).toHaveCSS('font-size', width < 640 ? '17px' : '20px')
      await expect(page.locator('.nv-board-header-panel')).toHaveCount(0)
      await expect(page.locator('.nv-post-back-btn')).toHaveText('General')
      const shortcuts = page.getByRole('navigation', { name: '빠른 작업' })
      await expect(shortcuts).toBeHidden()
      const firstParagraph = page.locator('.nv-post-article p').first()
      await expect(firstParagraph).toBeInViewport({ ratio: 1 })
      await expect(firstParagraph).toHaveCSS('font-size', width < 640 ? '14px' : '16px')
      if (width === 1280) {
        expect((await firstParagraph.boundingBox())!.width).toBeLessThanOrEqual(768)
      }

      const homeLogo = page.getByRole('link', { name: '노비스 홈', exact: true }).locator('img:visible')
      await expect(homeLogo).toHaveCount(1)
      await expect(homeLogo).toHaveJSProperty('naturalWidth', width < 768 ? 322 : 380)
      await expect(homeLogo).toHaveCSS('height', '32px')

      const bottomNav = page.locator('.nv-mobile-nav')
      const desktopSpaces = page.locator('#all-board-dropdown-trigger')
      await page.evaluate(() => window.scrollTo(0, 640))
      await expect(shortcuts).toBeVisible()
      await expect(page.locator('.nv-post-header')).not.toBeInViewport()
      if (width < 768) {
        await expect(bottomNav.getByRole('link', { name: '스페이스', exact: true })).toBeVisible()
        await expect(desktopSpaces).toBeHidden()
        const quickActions = await shortcuts.boundingBox()
        const bottomBox = await bottomNav.boundingBox()
        expect(quickActions).not.toBeNull()
        expect(bottomBox).not.toBeNull()
        expect(quickActions!.y + quickActions!.height).toBeLessThanOrEqual(bottomBox!.y + 1)
        await bottomNav.getByRole('link', { name: '스페이스', exact: true }).click()
        await expect(page).toHaveURL(/\/boards\/?$/)
      } else {
        await expect(bottomNav).toBeHidden()
        await shortcuts.getByRole('button', { name: '상단으로' }).click()
        await expect(shortcuts).toBeHidden()
        await expect(desktopSpaces).toBeVisible()
        await desktopSpaces.click()
        await expect(page.getByRole('menuitem', { name: /General/ })).toBeVisible()
      }
      expect(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
    })
  }
}

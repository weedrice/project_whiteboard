import { expect, test } from '@playwright/test'
import { installMockApi, mockUser } from './fixtures/mockApi'

test('December decorations preserve the home link and respect reduced motion', async ({ page }) => {
  await page.clock.setFixedTime(new Date('2026-12-15T12:00:00+09:00'))
  await installMockApi(page, { authenticated: false })
  await page.emulateMedia({ reducedMotion: 'no-preference' })
  await page.goto('/terms')
  const home = page.getByRole('link', { name: '노비스 홈', exact: true })
  const hat = home.locator('.winter-hat')
  const snow = home.locator('.winter-snow')
  for (const width of [320, 1280]) {
    await page.setViewportSize({ width, height: 900 })
    await expect(hat).toBeVisible()
    await expect(hat).toHaveCSS('pointer-events', 'none')
    await expect(snow).toHaveCSS('pointer-events', 'none')
    await expect(snow).toHaveAttribute('aria-hidden', 'true')
    await expect(home.locator('img:visible')).toHaveCSS('height', '32px')
    await expect(home).toHaveCSS('height', '44px')
  }
  const animation = () => snow.evaluate(el => getComputedStyle(el, '::before').animationName)
  await expect.poll(animation).toContain('snowfall')
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await expect.poll(animation).toBe('none')
  await expect(hat).toBeVisible()
  await home.click()
  await expect(page).toHaveURL(/\/$/)
})

for (const authenticated of [false, true]) {
  for (const width of [320, 390, 639, 640, 700, 767, 768, 1280]) {
    test(`space navigation remains available at ${width}px (${authenticated ? 'member' : 'guest'})`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 })
      await installMockApi(page, { authenticated })
      if (authenticated) {
        await page.route('**/api/v1/users/me', (route) => route.fulfill({ json: {
          success: true, data: { ...mockUser, displayName: '스페이스를둘러보는긴이름사용자' },
        } }))
      }
      await page.goto('/board/general/post/1')
      await expect(page.getByRole('heading', { name: 'Accessible post' })).toBeVisible()

      const homeLogo = page.getByRole('link', { name: '노비스 홈', exact: true }).locator('img:visible')
      await expect(homeLogo).toHaveCount(1)
      await expect(homeLogo).toHaveJSProperty('naturalWidth', width < 768 ? 322 : 380)
      await expect(homeLogo).toHaveCSS('height', '32px')

      const bottomNav = page.locator('.nv-mobile-nav')
      const desktopSpaces = page.locator('#all-board-dropdown-trigger')
      if (width < 768) {
        await expect(bottomNav.getByRole('link', { name: '스페이스', exact: true })).toBeVisible()
        await expect(desktopSpaces).toBeHidden()
        const quickActions = await page.locator('.nv-post-mobile-actions').boundingBox()
        const bottomBox = await bottomNav.boundingBox()
        expect(quickActions).not.toBeNull()
        expect(bottomBox).not.toBeNull()
        expect(quickActions!.y + quickActions!.height).toBeLessThanOrEqual(bottomBox!.y + 1)
        await bottomNav.getByRole('link', { name: '스페이스', exact: true }).click()
        await expect(page).toHaveURL(/\/boards\/?$/)
      } else {
        await expect(bottomNav).toBeHidden()
        await expect(desktopSpaces).toBeVisible()
        await desktopSpaces.click()
        await expect(page.getByRole('menuitem', { name: /General/ })).toBeVisible()
      }
      expect(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
    })
  }
}

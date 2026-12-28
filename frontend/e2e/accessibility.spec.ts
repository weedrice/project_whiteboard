import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'
import { installMockApi, login, mockUser } from './fixtures/mockApi'
import { encodeSandboxedPostHtml } from '../src/utils/postHtmlSandbox'

async function expectNoSeriousAccessibilityViolations(page: Page) {
  const results = await new AxeBuilder({ page }).analyze()
  const violations = results.violations.filter((violation) =>
    violation.impact === 'serious' || violation.impact === 'critical')
  expect(violations, JSON.stringify(violations, null, 2)).toEqual([])
}

const dialogViewports = [
  { name: 'mobile', size: { width: 390, height: 844 } },
  { name: 'desktop', size: { width: 1280, height: 800 } },
] as const

// Below 640px the shell replaces this dropdown with mobile navigation.
for (const viewport of [
  { name: 'compact', size: { width: 700, height: 844 } },
  { name: 'desktop', size: { width: 1280, height: 800 } },
]) {
  for (const hasProfileImage of [false, true]) {
    test(`user menu preserves its visible name (${viewport.name}, avatar ${hasProfileImage ? 'image' : 'initial'})`, async ({ page }) => {
      await page.setViewportSize(viewport.size)
      await installMockApi(page, { authenticated: true })
      await page.route('**/api/v1/users/me', route => route.fulfill({
        json: {
          success: true,
          data: { ...mockUser, profileImageUrl: hasProfileImage ? '/images/default-emoticon.png' : null },
        },
      }))
      await page.goto('/')
      const trigger = page.locator('#user-dropdown-trigger')
      await expect(trigger).toBeVisible()
      await expect(trigger).toHaveAccessibleName(/Tester 사용자 메뉴$/)
      if (hasProfileImage) {
        await expect(trigger.locator('img')).toBeVisible()
        await expect.poll(() => trigger.locator('img').evaluate(image => (image as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
      }
      const results = await new AxeBuilder({ page }).include('#user-dropdown-trigger').analyze()
      expect(results.violations).toEqual([])
      await trigger.click()
      await expect(trigger).toHaveAttribute('aria-expanded', 'true')
    })
  }
}

test('login and home have no serious or critical axe violations', async ({ page }) => {
  await installMockApi(page)
  await page.goto('/login')
  await expectNoSeriousAccessibilityViolations(page)
  await page.goto('/')
  const stats = page.getByRole('group', { name: '사이트 통계' }).getByRole('article')
  await expect(stats).toHaveCount(6)
  await expect(stats).toContainText([
    /오늘 게시글\s*1/, /활성 스페이스\s*1/, /신규 회원\s*0/, /댓글\s*0/,
    /오늘 게시글 조회수\s*12/, /오늘 받은 좋아요\s*3/,
  ])
  await expectNoSeriousAccessibilityViolations(page)
})

test('post detail has no serious or critical axe violations', async ({ page }) => {
  await installMockApi(page)
  await page.goto('/board/general/post/1')
  await expect(page.getByRole('heading', { name: 'Accessible post' })).toBeVisible()
  const copyButton = page.locator('.nv-post-header').getByRole('button', { name: 'URL 복사' })
  await expect(copyButton).toBeVisible()
  await expect(copyButton).toHaveText('')
  const likeButton = page.locator('.nv-post-action-btn[aria-pressed]').first()
  await expect(likeButton).toHaveAccessibleName(`추천 ${(await likeButton.innerText()).trim()}`)
  await expectNoSeriousAccessibilityViolations(page)
})

test('settings and post editor have no serious or critical axe violations', async ({ page }) => {
  await installMockApi(page)
  await login(page)
  await page.goto('/mypage/settings')
  const userMenu = page.locator('#user-dropdown-trigger')
  await expect(userMenu).toHaveAccessibleName(/.+ 사용자 메뉴$/)
  await expectNoSeriousAccessibilityViolations(page)
  await page.goto('/board/general/write')
  await expect(page.locator('#title')).toBeVisible()
  const editor = page.getByRole('textbox', { name: '내용', exact: true })
  await expect(editor).toBeVisible()
  await expect(editor).toHaveAttribute('aria-multiline', 'true')
  await expectNoSeriousAccessibilityViolations(page)
})

test('post editor with a selected preserved HTML block is axe-clean', async ({ page }) => {
  const preserved = encodeSandboxedPostHtml(
    '<style>.card{display:grid}</style><section class="card">접근성 HTML 블록</section>',
  )
  await installMockApi(page, { postContents: preserved })
  await login(page)
  await page.goto('/board/general/post/1/edit')

  const htmlBlock = page.locator('.raw-html-block')
  await expect(htmlBlock).toBeVisible()
  await htmlBlock.locator('.raw-html-block__header').click()
  await expect(page.locator('.tiptap-toolbar-context')).toBeVisible()
  await expectNoSeriousAccessibilityViolations(page)
})

test('opened notification dialog is axe-clean and restores its trigger on Escape', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 })
  await installMockApi(page)
  await login(page)
  const trigger = page.locator('button[aria-controls="notification-dropdown-panel"]')
  await trigger.click()

  await expect(page.locator('#notification-dropdown-panel [role="dialog"]')).toBeVisible()
  await expectNoSeriousAccessibilityViolations(page)
  await page.keyboard.press('Escape')

  await expect(page.locator('#notification-dropdown-panel')).toBeHidden()
  await expect(trigger).toBeFocused()
})

for (const viewport of dialogViewports) {
  test(`opened editor popover uses the shared dialog surface and is axe-clean (${viewport.name})`, async ({ page }) => {
    await page.setViewportSize(viewport.size)
    await installMockApi(page)
    await login(page)
    await page.goto('/board/general/write')

    if (viewport.name === 'mobile') await page.getByRole('button', { name: '더보기', exact: true }).click()
    const trigger = page.locator('button[aria-controls="editor-table-dialog"]')
    await trigger.click()

    const dialog = page.locator('#editor-table-dialog')
    await expect(dialog).toBeVisible()
    await expect(dialog).toHaveClass(/nv-dialog-surface--popover/)
    await expect(dialog.locator('#editor-table-rows')).toHaveCSS('font-size', viewport.name === 'mobile' ? '16px' : '14px')
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')

    await expect(dialog).toBeHidden()
    await expect(trigger).toBeFocused()
  })

  test(`image lightbox uses the media dialog variant and is axe-clean (${viewport.name})`, async ({ page }) => {
    await page.setViewportSize(viewport.size)
    await installMockApi(page, {
      postContents: '<p><img src="/images/default-emoticon.png" alt="Preview image"></p>',
    })
    await page.goto('/board/general/post/1')

    const trigger = page.locator('img[alt="Preview image"]')
    await trigger.click()

    const dialog = page.getByRole('dialog', { name: 'Accessible post' })
    await expect(dialog).toBeVisible()
    await expect(dialog).toHaveClass(/nv-dialog-overlay--media/)
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')

    await expect(dialog).toBeHidden()
    await expect(trigger).toBeFocused()
  })
}

test('opened mobile write sheet is axe-clean, traps focus, and restores its trigger', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await installMockApi(page)
  await login(page)
  const trigger = page.locator('button[aria-controls="mobile-write-sheet"]')
  await trigger.click()

  const dialog = page.locator('#mobile-write-sheet')
  await expect(dialog).toBeVisible()
  await expect(dialog).toBeFocused()
  await expectNoSeriousAccessibilityViolations(page)

  await page.keyboard.press('Shift+Tab')
  await expect(dialog.locator('button').last()).toBeFocused()
  await page.keyboard.press('Escape')

  await expect(dialog).toBeHidden()
  await expect(trigger).toBeFocused()
})

for (const viewport of dialogViewports) {
  test(`message and report dialogs use the standard modal contract and are axe-clean (${viewport.name})`, async ({ page }) => {
    await page.setViewportSize(viewport.size)
    await installMockApi(page, {
      postAuthor: { userId: 8, loginId: 'writer', displayName: '작성자', profileImageUrl: null },
    })
    await login(page)
    await page.goto('/board/general/post/1')

    const authorMenu = page.getByRole('button', { name: '작성자' })
    await authorMenu.click()
    await page.getByRole('menuitem', { name: '쪽지 보내기' }).click()

    const messageDialog = page.getByRole('dialog', { name: '쪽지 보내기' })
    await expect(messageDialog).toBeVisible()
    await expect(messageDialog.locator('.modal-body > .nv-dialog-stack')).toBeVisible()
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')
    await expect(messageDialog).toBeHidden()

    await authorMenu.click()
    await page.getByRole('menuitem', { name: '신고하기' }).click()

    const reportDialog = page.getByRole('dialog', { name: '사용자 신고' })
    await expect(reportDialog).toBeVisible()
    await expect(reportDialog.locator('.modal-footer > button')).toHaveCount(2)
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')
    await expect(reportDialog).toBeHidden()
  })

  test(`video and emoticon popovers share the topmost dialog contract (${viewport.name})`, async ({ page }) => {
    await page.setViewportSize(viewport.size)
    await installMockApi(page)
    await login(page)
    await page.goto('/board/general/write')

    if (viewport.name === 'mobile') await page.getByRole('button', { name: '더보기', exact: true }).click()
    const videoTrigger = page.getByRole('button', { name: '동영상' })
    await videoTrigger.click()
    const videoDialog = page.getByRole('dialog', { name: '동영상 URL' })
    await expect(videoDialog).toHaveAttribute('aria-modal', 'true')
    await expect(videoDialog).toHaveClass(/nv-dialog-surface--popover/)
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')
    await expect(videoDialog).toBeHidden()

    const emoticonTrigger = page.getByRole('button', { name: '이모티콘' })
    await emoticonTrigger.click()
    const emoticonDialog = page.getByRole('dialog', { name: '노비콘' })
    await expect(emoticonDialog).toHaveAttribute('aria-modal', 'true')
    await expect(emoticonDialog).toHaveClass(/nv-dialog-surface--popover/)
    await expectNoSeriousAccessibilityViolations(page)
    await page.keyboard.press('Escape')
    await expect(emoticonDialog).toBeHidden()
  })
}

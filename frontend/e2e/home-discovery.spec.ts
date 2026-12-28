import { expect, test } from '@playwright/test'
import { installMockApi } from './fixtures/mockApi'

const post = (postId: number, title: string) => ({
  postId, title, boardUrl: 'general', boardName: '언어공부', authorName: 'Tester',
  summary: '표현마다 조금씩 달라지는 의미를 예문과 함께 살펴봅니다.',
  createdAt: '2026-01-01T09:00:00', viewCount: 3, likeCount: 2, commentCount: 1,
  thumbnailUrl: '/images/default-emoticon.png', category: { categoryId: 1, name: '일본어' },
})

for (const width of [320, 390, 1280]) {
  test(`home shows a readable story before stats even during quiet periods at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: width === 320 ? 640 : 844 })
    await installMockApi(page)
    const latest = post(3, '일본어 복합동사의 의미와 쓰임을 일상 속 예문으로 익히기')
    const curated = {
      ...post(1, '지금 읽을 만한 글'),
      contentsExcerpt: `<p><img src="/images/default-emoticon.png"></p><p>${latest.summary.repeat(8)}</p>`,
    }
    await page.route('**/api/v1/home/landing**', route => {
      const period = new URL(route.request().url()).searchParams.get('period')
      return route.fulfill({ json: { success: true, data: {
        curatedPosts: period === '30d' ? [curated, post(2, '인기 글 미리보기')] : [],
        latestPosts: [latest, post(4, '스페이스에 올라온 이야기'), curated],
        boards: Array.from({ length: 7 }, (_, i) => ({
          boardId: i + 1, boardName: `언어공부 ${i + 1}`, boardUrl: `study-${i + 1}`, postCount: 10,
        })),
        stats: { postCount: 70, activeBoardCount: 7, onlineCount: 1, postsToday: 0, commentsToday: 0,
          newMembersLast24Hours: 0, postsTodayDeltaPercent: null, postLikesToday: 0, postViewsToday: 3 },
      } } })
    })

    await page.goto('/')
    const hero = page.locator('.nv-home-card-featured')
    const recent = page.locator('.nv-home-activity-panel')
    const stats = page.getByRole('group', { name: '사이트 통계' })
    const featuredTitle = hero.getByRole('heading', { name: latest.title })
    await expect(featuredTitle).toBeInViewport({ ratio: 1 })
    await expect(featuredTitle).toHaveCSS('font-size', width < 640 ? '20px' : '24px')
    await expect(hero).toContainText('최신 글')
    await expect(recent).not.toContainText(latest.title)
    await expect(recent.getByRole('link')).toHaveCount(2)
    await expect(hero.locator('.nv-home-media img')).toHaveCSS('object-fit', 'contain')
    expect((await stats.boundingBox())!.y).toBeGreaterThan((await recent.boundingBox())!.y)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)

    await page.getByRole('button', { name: '30일' }).click()
    await expect(hero.getByRole('heading', { name: curated.title })).toBeInViewport()
    await expect(hero).not.toContainText('최신 글')
    await expect(recent).not.toContainText(curated.title)
    const excerpt = hero.locator('.nv-home-card-body')
    const textStart = await excerpt.locator('p:not(:empty)').first().boundingBox()
    expect(textStart!.y).toBeCloseTo((await excerpt.boundingBox())!.y, 0)
    const trending = page.locator('.nv-home-card-trending')
    await expect(trending).toContainText('인기 글 미리보기')
    const image = trending.locator('.nv-home-media img')
    await expect(image).toHaveCSS('object-fit', 'contain')
    const box = await image.boundingBox()
    expect(box!.width).toBeGreaterThan(box!.height)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
  })
}

import { mkdtemp, readFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { afterEach, describe, expect, it } from 'vitest'
import { Resvg } from '@resvg/resvg-js'
import {
    buildPostOgMeta,
    loadOgLogo,
    renderSiteOgImage,
    resolveSiteOgImage,
} from '../og-image.mjs'
import { extractMetaContent } from '../html-meta.mjs'
import { validatePng, validatePrerenderHtml } from '../prerender-output-validation.mjs'
import { buildPreRenderedListingSnippet, buildPreRenderedSnippet, injectIntoTemplate } from '../prerender-html.mjs'
import { OG_TEXT_SIZE } from '../static-typography-tokens.mjs'

const tempDirs = []

afterEach(async () => {
    await Promise.all(tempDirs.splice(0).map((path) => rm(path, { recursive: true, force: true })))
})

describe('static community OG images', () => {
    it('keeps generated-image typography in one named scale', () => {
        expect(OG_TEXT_SIZE).toEqual({
            title: 56,
            titleCompact: 46,
            tagline: 21,
            siteUrl: 22,
        })
    })

    it('uses the same SVG as the light desktop header', async () => {
        const logo = await readFile('src/assets/noviis.svg')
        await expect(loadOgLogo()).resolves.toBe(`data:image/svg+xml;base64,${logo.toString('base64')}`)
    })

    it('renders the brand image to a 1200x630 PNG', async () => {
        const png = await renderSiteOgImage()

        expect(() => validatePng(png)).not.toThrow()
        // Decode the real production PNG rather than only checking its dimensions:
        // layout engine changes can move the footer below a valid 1200x630 canvas.
        const pixels = new Resvg(`<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="630"><image width="1200" height="630" href="data:image/png;base64,${png.toString('base64')}"/></svg>`).render().pixels
        const darkPixels = (left, top, right, bottom) => {
            let count = 0
            for (let y = top; y < bottom; y++) {
                for (let x = left; x < right; x++) {
                    const offset = (y * 1200 + x) * 4
                    if (pixels[offset + 3] > 0 && pixels[offset] < 160 && pixels[offset + 1] < 160 && pixels[offset + 2] < 160) count++
                }
            }
            return count
        }
        expect(darkPixels(190, 70, 460, 170), 'wordmark must be visible').toBeGreaterThan(1000)
        expect(darkPixels(70, 525, 450, 580), 'Korean footer must remain inside the image').toBeGreaterThan(100)
        expect(darkPixels(1000, 525, 1130, 580), 'site domain must remain inside the image').toBeGreaterThan(50)
        expect(darkPixels(0, 590, 1200, 630), 'footer must keep its bottom margin').toBe(0)
    }, 30_000)

    it('writes one content-independent brand image', async () => {
        const dir = await mkdtemp(join(tmpdir(), 'noviis-og-'))
        tempDirs.push(dir)
        const image = await resolveSiteOgImage({ siteUrl: 'https://noviis.kr', distDir: dir })
        const png = await readFile(image.outputPath)
        validatePng(png)

        expect(image.generated).toBe(true)
        expect(image.url).toContain('/img/og/community-brand-v3.png')
        const html = buildPostOgMeta(image)
        expect(html).not.toContain('/files/first.webp')
        expect(validatePrerenderHtml(html)).toEqual(new URL(image.url))
        expect(extractMetaContent(html, 'og:image:alt')).toContain('공유 이미지')
        expect(extractMetaContent(html, 'twitter:card')).toBe('summary_large_image')
    }, 30_000)

    it('injects generated OG and Twitter metadata into pre-rendered post HTML', () => {
        const image = {
            url: 'https://noviis.kr/img/og/post-17-hash.png',
            alt: '한글 <제목> & 공유 이미지',
            generated: true,
        }
        const renderData = buildPreRenderedSnippet('https://noviis.kr/board/free/post/17/', image)
        const html = injectIntoTemplate('<html><head><title>NoviIs</title></head><body><div id="app"></div></body></html>', renderData)

        expect(extractMetaContent(html, 'og:image')).toBe(image.url)
        expect(extractMetaContent(html, 'og:image:alt')).toBe(image.alt)
        expect(extractMetaContent(html, 'twitter:image')).toBe(image.url)
        expect(extractMetaContent(html, 'twitter:card')).toBe('summary_large_image')
        expect(html).toContain('class="text-3xl font-bold"')
        expect(html).not.toContain('font-size:')
    })

    it('injects canonical metadata and crawlable links into listing HTML', () => {
        const renderData = buildPreRenderedListingSnippet({
            isAllBoards: false,
            canonicalUrl: 'https://noviis.kr/board/free/',
            urls: ['https://noviis.kr/board/free/post/1/']
        })
        const html = injectIntoTemplate('<html><head><title>NoviIs</title></head><body><div id="app"></div></body></html>', renderData)

        expect(html).toContain('<link rel="canonical" href="https://noviis.kr/board/free/">')
        expect(html).toContain('data-prerendered="true"')
        expect(html).toContain('href="https://noviis.kr/board/free/post/1/"')
        expect(html).toContain('CollectionPage')
    })

    it('distinguishes post and space previews using the same URL labels as the listing links', () => {
        const image = { url: 'https://noviis.kr/img/og/community-brand-v3.png', alt: 'NoviIs' }
        const spaceUrl = 'https://noviis.kr/board/free/'
        const urls = [17, 18].map((id) => `${spaceUrl}post/${id}/`)
        const [first, second] = urls.map((url) => buildPreRenderedSnippet(url, image))
        expect(first.title).toContain('free 스페이스 게시글 #17')
        expect(second.title).toContain('free 스페이스 게시글 #18')
        expect(first.description).not.toBe(second.description)
        expect(extractMetaContent(first.extraHead, 'og:title')).toBe(first.title)
        expect(extractMetaContent(first.extraHead, 'og:description')).toBe(first.description)
        expect(first.body).toContain(`href="${spaceUrl}"`)
        expect(first.body).toContain('href="https://noviis.kr/boards/"')

        const listing = buildPreRenderedListingSnippet({ canonicalUrl: spaceUrl, isAllBoards: false, urls })
        const parsed = new DOMParser().parseFromString(listing.extraHead + listing.body, 'text/html')
        const labels = [...parsed.querySelectorAll('li a')].map((link) => link.textContent)
        expect(labels).toEqual(['게시글 #17', '게시글 #18'])
        const data = JSON.parse(parsed.querySelector('script[type="application/ld+json"]').textContent)
        expect(data.mainEntity.itemListElement.map((item) => item.name)).toEqual(labels)
    })

    it('renders Unicode and special URL characters as text in HTML and JSON-LD', () => {
        const slug = '한글 $& "</script><b>테스트</b>'
        const spaceUrl = `https://noviis.kr/board/${encodeURIComponent(slug)}/`
        const postUrl = `${spaceUrl}post/42/`
        const template = '<html><head><title>App</title><meta name="description" content="Default"></head><body><div id="app"></div></body></html>'
        const post = buildPreRenderedSnippet(postUrl, { url: 'https://noviis.kr/og.png', alt: 'NoviIs' })
        const doc = new DOMParser().parseFromString(injectIntoTemplate(template, post), 'text/html')
        expect(doc.title).toContain(slug)
        expect(doc.querySelector('meta[name="description"]').content).toBe(post.description)
        expect(doc.querySelector('h1').textContent).toContain(slug)
        expect(doc.querySelector('link[rel="canonical"]').href).toBe(postUrl)
        expect(doc.querySelector('b')).toBeNull()
        expect(JSON.parse(doc.querySelector('script').textContent).name).toContain(slug)

        const spaces = buildPreRenderedListingSnippet({
            canonicalUrl: 'https://noviis.kr/boards/', isAllBoards: true, urls: [spaceUrl],
        })
        const listing = new DOMParser().parseFromString(injectIntoTemplate(template, spaces), 'text/html')
        expect(listing.querySelector('li a').textContent).toBe(`${slug} 스페이스`)
        expect(listing.querySelector('li a').href).toBe(spaceUrl)
        expect(JSON.parse(listing.querySelector('script').textContent).mainEntity.itemListElement[0].name).toContain(slug)
    })

    it.each([
        'https://example.org/board/free/post/17/',
        'https://noviis.kr/board/free/post/17/?private=token',
        'https://noviis.kr/board/free/post/not-a-number/',
        'javascript:alert(1)',
    ])('rejects noncanonical listing links: %s', (url) => {
        expect(() => buildPreRenderedListingSnippet({
            canonicalUrl: 'https://noviis.kr/board/free/', isAllBoards: false, urls: [url],
        })).toThrow()
    })

    it('uses only generic page metadata and never claims a static article author or date', () => {
        const image = {
            url: 'https://noviis.kr/img/og/community-brand-v3.png',
            alt: 'NoviIs 공유 이미지',
            generated: true,
        }
        const renderData = buildPreRenderedSnippet('https://noviis.kr/board/free/post/17/', image)
        const html = injectIntoTemplate('<html><head><title>NoviIs</title></head><body><div id="app"></div></body></html>', renderData)
        const structuredData = JSON.parse(html.match(/<script type="application\/ld\+json">(.*?)<\/script>/s)[1])

        expect(structuredData['@type']).toBe('WebPage')
        expect(structuredData).not.toHaveProperty('author')
        expect(structuredData).not.toHaveProperty('datePublished')
        expect(html).toContain('현재 공개 상태')
    })
})

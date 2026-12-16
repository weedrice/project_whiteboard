import { escapeHtml } from './html-meta.mjs'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import satori from 'satori'
import { Resvg } from '@resvg/resvg-js'
import { OG_TEXT_SIZE } from './static-typography-tokens.mjs'

export const OG_IMAGE_WIDTH = 1200
export const OG_IMAGE_HEIGHT = 630
export const OG_TEMPLATE_VERSION = 'community-brand-v3'
const SITE_OG_TITLE = '생각을 나누는 커뮤니티'

const fontPath = resolve(process.cwd(), 'scripts', 'assets', 'fonts', 'NotoSansKR-Regular.otf')
const logoPath = resolve(import.meta.dirname, '../src/assets/noviis.svg')
let fontDataPromise
let logoDataUrlPromise

const text = (value, style = {}) => ({
    type: 'div',
    props: {
        style: { display: 'flex', ...style },
        children: String(value ?? ''),
    },
})

export async function loadOgFont() {
    fontDataPromise ??= readFile(fontPath)
    return fontDataPromise
}

export async function loadOgLogo() {
    logoDataUrlPromise ??= readFile(logoPath)
        .then((logo) => `data:image/svg+xml;base64,${logo.toString('base64')}`)
    return logoDataUrlPromise
}

// One brand image for every public artifact; post visibility can change after build.
export async function renderSiteOgImage(fontData, logoDataUrl) {
    const [resolvedFontData, resolvedLogoDataUrl] = await Promise.all([
        fontData ?? loadOgFont(),
        logoDataUrl ?? loadOgLogo(),
    ])
    const title = SITE_OG_TITLE
    const tree = {
        type: 'div',
        props: {
            style: {
                alignItems: 'stretch',
                boxSizing: 'border-box',
                background: '#f5f0e6',
                color: '#1d2433',
                display: 'flex',
                flexDirection: 'column',
                fontFamily: 'Noto Sans KR',
                height: '100%',
                justifyContent: 'space-between',
                padding: '70px 78px 62px',
                width: '100%',
            },
            children: [
                {
                    type: 'img',
                    props: {
                        alt: 'noviis',
                        src: resolvedLogoDataUrl,
                        width: 380,
                        height: 100,
                    },
                },
                text(title, {
                    display: 'block',
                    fontSize: title.length > 54 ? OG_TEXT_SIZE.titleCompact : OG_TEXT_SIZE.title,
                    fontWeight: 700,
                    letterSpacing: '-0.035em',
                    lineClamp: 3,
                    lineHeight: 1.25,
                    maxWidth: '1044px',
                    overflow: 'hidden',
                }),
                {
                    type: 'div',
                    props: {
                        style: {
                            alignItems: 'center',
                            borderTop: '2px solid #d5cdbd',
                            display: 'flex',
                            justifyContent: 'space-between',
                            paddingTop: '26px',
                        },
                        children: [
                            text('노비스', {
                                color: '#646772',
                                fontSize: OG_TEXT_SIZE.tagline,
                                fontWeight: 500,
                            }),
                            text('noviis.kr', {
                                color: '#646772',
                                fontSize: OG_TEXT_SIZE.siteUrl,
                                fontWeight: 500,
                            }),
                        ],
                    },
                },
            ],
        },
    }

    const svg = await satori(tree, {
        width: OG_IMAGE_WIDTH,
        height: OG_IMAGE_HEIGHT,
        fonts: [{
            name: 'Noto Sans KR',
            data: resolvedFontData,
            weight: 400,
            style: 'normal',
        }],
    })
    return Buffer.from(new Resvg(svg, {
        fitTo: { mode: 'width', value: OG_IMAGE_WIDTH },
    }).render().asPng())
}

export async function resolveSiteOgImage({ siteUrl, distDir }) {
    const title = SITE_OG_TITLE
    const filename = `${OG_TEMPLATE_VERSION}.png`
    const outputPath = resolve(distDir, 'img', 'og', filename)
    const png = await renderSiteOgImage()
    await mkdir(dirname(outputPath), { recursive: true })
    await writeFile(outputPath, png)
    return {
        url: new URL(`/img/og/${filename}`, `${String(siteUrl).replace(/\/+$/, '')}/`).toString(),
        alt: `${title} 공유 이미지`,
        generated: true,
        outputPath,
    }
}

export function buildPostOgMeta(ogImage) {
    const imageUrl = escapeHtml(ogImage.url)
    const imageAlt = escapeHtml(ogImage.alt)
    const tags = [
        `<meta property="og:image" content="${imageUrl}">`,
        `<meta property="og:image:alt" content="${imageAlt}">`,
        '<meta name="twitter:card" content="summary_large_image">',
        `<meta name="twitter:image" content="${imageUrl}">`,
        `<meta name="twitter:image:alt" content="${imageAlt}">`,
    ]
    if (ogImage.generated) {
        tags.splice(2, 0,
            '<meta property="og:image:type" content="image/png">',
            `<meta property="og:image:width" content="${OG_IMAGE_WIDTH}">`,
            `<meta property="og:image:height" content="${OG_IMAGE_HEIGHT}">`)
    }
    return tags.join('\n            ')
}

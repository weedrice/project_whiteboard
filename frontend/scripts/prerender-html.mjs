import { escapeHtml } from './html-meta.mjs'
import { buildPostOgMeta } from './og-image.mjs'
import { boardBaseMessages as board } from '../src/locales/board/base.ts'

// Public files outlive API visibility changes. Only the URL can supply a label.
function boardLink(value, origin) {
    const url = new URL(value)
    const match = url.pathname.match(/^\/board\/([^/]+)\/(?:post\/(\d+)\/)?$/)
    if (!match || url.origin !== origin || !['https:', 'http:'].includes(url.protocol)
        || url.username || url.password || url.search || url.hash) {
        throw new Error('Invalid public board or post URL')
    }
    const [, slug, postId] = match
    const space = `${decodeURIComponent(slug)} ${board.seo.spaceTitleFallback}`
    const post = postId ? `${board.seo.postTitleFallback} #${postId}` : ''
    return { url: url.href, space, post }
}

function link(url, label) {
    return `<a href="${escapeHtml(url)}" class="nv-hover-link underline">${escapeHtml(label)}</a>`
}

export function buildPreRenderedSnippet(canonicalUrl, ogImage) {
    const { origin } = new URL(canonicalUrl)
    const { space, post } = boardLink(canonicalUrl, origin)
    if (!post) throw new Error('Expected a post URL')
    const heading = `${space} ${post}`
    const title = `${heading} | NoviIs`
    const description = `${space}의 ${post}입니다. 현재 공개 상태를 확인한 뒤 본문을 표시합니다.`
    const boardUrl = new URL('../../', canonicalUrl).href
    const ldJson = JSON.stringify({
        '@context': 'https://schema.org',
        '@type': 'WebPage',
        name: heading,
        description,
        url: canonicalUrl,
    }).replace(/</g, '\\u003c')

    return {
        title,
        description,
        extraHead: [
            `<link rel="canonical" href="${escapeHtml(canonicalUrl)}">`,
            `<meta property="og:title" content="${escapeHtml(title)}">`,
            `<meta property="og:description" content="${escapeHtml(description)}">`,
            '<meta property="og:type" content="website">',
            `<meta property="og:url" content="${escapeHtml(canonicalUrl)}">`,
            buildPostOgMeta(ogImage),
            `<script type="application/ld+json">${ldJson}</script>`
        ].join('\n    '),
        body: `
<article data-prerendered="true" style="max-width:760px;margin:0 auto;padding:24px 16px;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;line-height:1.6;color:#111827;">
  <nav>${link(`${origin}/boards/`, board.list.title)} &rsaquo; ${link(boardUrl, space)}</nav>
  <h1 class="text-3xl font-bold" style="margin:0 0 12px;">${escapeHtml(heading)}</h1>
  <p>${escapeHtml(description)}</p>
</article>`.trim()
    }
}

export function buildPreRenderedListingSnippet({ canonicalUrl, isAllBoards, urls }) {
    const { origin } = new URL(canonicalUrl)
    const heading = isAllBoards ? board.list.title : boardLink(canonicalUrl, origin).space
    const title = `${heading} | NoviIs`
    const description = isAllBoards
        ? board.seo.allBoardsDescription
        : `${heading}의 게시글 목록입니다. 현재 공개 상태를 확인한 뒤 게시글을 표시합니다.`
    const safeItems = (Array.isArray(urls) ? urls : []).map((value) => {
        const { url, space, post } = boardLink(value, origin)
        if (isAllBoards ? post : !post) throw new Error('Invalid listing item URL')
        return { url, title: isAllBoards ? space : post }
    })
    const ldJson = JSON.stringify({
        '@context': 'https://schema.org',
        '@type': 'CollectionPage',
        name: heading,
        description,
        url: canonicalUrl,
        mainEntity: {
            '@type': 'ItemList',
            itemListElement: safeItems.map((item, index) => ({
                '@type': 'ListItem',
                position: index + 1,
                name: item.title,
                url: item.url
            }))
        }
    }).replace(/</g, '\\u003c')

    const itemMarkup = safeItems.length > 0
        ? `<ul style="padding-left:20px;">${safeItems.map((item) => `
    <li style="margin:0 0 12px;">
      ${link(item.url, item.title)}
    </li>`).join('')}
  </ul>`
        : '<p>아직 공개된 항목이 없습니다.</p>'

    return {
        title,
        description,
        extraHead: [
            `<link rel="canonical" href="${escapeHtml(canonicalUrl)}">`,
            `<meta property="og:title" content="${escapeHtml(title)}">`,
            `<meta property="og:description" content="${escapeHtml(description)}">`,
            '<meta property="og:type" content="website">',
            `<meta property="og:url" content="${escapeHtml(canonicalUrl)}">`,
            `<script type="application/ld+json">${ldJson}</script>`
        ].join('\n    '),
        body: `
<main data-prerendered="true" style="max-width:960px;margin:0 auto;padding:24px 16px;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;line-height:1.6;color:#111827;">
  ${isAllBoards ? '' : link(`${origin}/boards/`, board.list.title)}
  <h1 class="text-3xl font-bold" style="margin:0 0 12px;">${escapeHtml(heading)}</h1>
  <p style="color:#4b5563;margin:0 0 20px;">${escapeHtml(description)}</p>
  ${itemMarkup}
</main>`.trim()
    }
}

export function injectIntoTemplate(indexHtml, renderData) {
    let html = indexHtml

    // Callback replacements keep literal dollar sequences in URL labels intact.
    html = html.replace(/<title>.*?<\/title>/i, () => `<title>${escapeHtml(renderData.title)}</title>`)

    if (/<meta\s+name=["']description["']\s+content=["'][^"']*["']\s*\/?>/i.test(html)) {
        html = html.replace(
            /<meta\s+name=["']description["']\s+content=["'][^"']*["']\s*\/?>/i,
            () => `<meta name="description" content="${escapeHtml(renderData.description)}">`
        )
    } else {
        html = html.replace('</head>', () => `    <meta name="description" content="${escapeHtml(renderData.description)}">\n</head>`)
    }

    html = html.replace('</head>', () => `    ${renderData.extraHead}\n</head>`)
    html = html.replace('<div id="app"></div>', () => `<div id="app">${renderData.body}</div>`)

    return html
}

export const STATIC_ASSET_CACHE_NAME = 'noviis-static-v1'

export function cacheableStaticAssetResponse(response: Response | undefined, requestUrl: string): Response | null {
  if (!response || response.status !== 200) return null

  const pathname = new URL(requestUrl).pathname
  const contentType = response.headers.get('Content-Type')?.split(';', 1)[0]?.trim().toLowerCase()
  if (pathname === '/index.html' || pathname === '/offline.html') {
    return contentType === 'text/html' ? response : null
  }
  if (contentType === 'text/html' || contentType === 'application/xhtml+xml') return null
  if (pathname.endsWith('.js') && contentType !== 'text/javascript' && contentType !== 'application/javascript') return null
  if (pathname.endsWith('.css') && contentType !== 'text/css') return null

  return response
}

export async function purgeInvalidStaticAssetCache(storage: CacheStorage): Promise<void> {
  if (!await storage.has(STATIC_ASSET_CACHE_NAME)) return

  const cache = await storage.open(STATIC_ASSET_CACHE_NAME)
  const requests = await cache.keys()
  await Promise.all(requests.map(async (request) => {
    const response = await cache.match(request)
    if (response && !cacheableStaticAssetResponse(response, request.url)) await cache.delete(request)
  }))
}

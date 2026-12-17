/// <reference lib="webworker" />

import { clientsClaim, type WorkboxPlugin } from 'workbox-core'
import { NavigationRoute, registerRoute } from 'workbox-routing'
import { CacheFirst, NetworkOnly } from 'workbox-strategies'
import { ExpirationPlugin } from 'workbox-expiration'
import { addPlugins, addRoute, cleanupOutdatedCaches, createHandlerBoundToURL, precache } from 'workbox-precaching'
import { resolvePushImageUrl, resolvePushNavigationUrl } from '@/utils/pushNotificationUrl'
import {
  normalizePushNotificationPayload,
  type PushNotificationPayload,
} from '@/utils/pushNotificationPayload'
import { focusOrOpenPushNotificationTarget } from '@/utils/pushNotificationClient'
import { STATIC_ASSET_CACHE_NAME, cacheableStaticAssetResponse, purgeInvalidStaticAssetCache } from '@/utils/staticAssetCache'

declare const self: ServiceWorkerGlobalScope & {
  __WB_MANIFEST: Array<{ url: string, revision: string | null }>
}

clientsClaim()

// Workbox normally accepts a 200 HTML fallback for a missing module. Reject it
// during installation and on cache hits, including entries from older workers.
const assetPolicy: WorkboxPlugin = {
  cacheWillUpdate: async ({ request, response }) => cacheableStaticAssetResponse(response, request.url),
  cachedResponseWillBeUsed: async ({ request, cachedResponse }) =>
    cacheableStaticAssetResponse(cachedResponse, request.url) ?? undefined,
}
cleanupOutdatedCaches()
addPlugins([assetPolicy])
precache(self.__WB_MANIFEST)

self.addEventListener('activate', (event) => {
  // Keep healthy offline assets. The read guard also protects clients if cleanup fails.
  event.waitUntil(purgeInvalidStaticAssetCache(caches).catch(() => undefined))
})

self.addEventListener('message', (event) => {
  if (event.data?.type === 'SKIP_WAITING') {
    void self.skipWaiting()
  }
})

registerRoute(({ url }) => url.pathname.startsWith('/api/'), new NetworkOnly())
registerRoute(({ url }) => url.pathname.startsWith('/oauth2/'), new NetworkOnly())
registerRoute(({ url }) => url.pathname.startsWith('/login/oauth2/'), new NetworkOnly())

const appShellHandler = createHandlerBoundToURL('/index.html')
const offlinePageHandler = createHandlerBoundToURL('/offline.html')
const navigationRoute = new NavigationRoute(async (options) => {
  try {
    return await fetch(options.request, { cache: 'no-store' })
  } catch {
    // Keep the installed app entry point usable offline, but do not render an
    // empty SPA shell for a direct path that has never been visited.
    const pathname = new URL(options.request.url).pathname
    return pathname === '/' || pathname === '/index.html'
      ? appShellHandler(options)
      : offlinePageHandler(options)
  }
}, {
  denylist: [/^\/api\//, /^\/oauth2\//, /^\/login\/oauth2\//, /^\/robots\.txt$/, /^\/sitemap.*\.xml$/],
})
registerRoute(navigationRoute)

const recoveryHandler = createHandlerBoundToURL('/app-recovery.js')
registerRoute('/app-recovery.js', async (options) => {
  try {
    const response = await fetch(options.request, { cache: 'no-store' })
    if (cacheableStaticAssetResponse(response, options.request.url)) return response
  } catch {
    // Use the installed copy with the offline app shell.
  }
  return recoveryHandler(options)
})

// Register the precache route after navigation: its default directoryIndex
// matches "/" to the installed index.html, even while online.
addRoute()

registerRoute(
  ({ url }) => url.origin === self.location.origin
    && /^\/(?:js|assets|img|fonts)\/.*-[A-Za-z0-9_-]{8,}\.[A-Za-z0-9]+$/.test(url.pathname),
  new CacheFirst({
    cacheName: STATIC_ASSET_CACHE_NAME,
    plugins: [
      assetPolicy,
      new ExpirationPlugin({ maxEntries: 150, maxAgeSeconds: 30 * 24 * 60 * 60 }),
    ],
  }),
)

self.addEventListener('push', (event) => {
  const payload = readPushPayload(event)
  const title = payload.title || 'NoviIs'
  const options: NotificationOptions = {
    body: payload.body,
    icon: resolvePushImageUrl(payload.icon, self.location.origin),
    badge: resolvePushImageUrl(payload.badge, self.location.origin),
    tag: payload.tag,
    data: {
      url: payload.url || '/',
    },
  }

  event.waitUntil(self.registration.showNotification(title, options))
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const targetUrl = resolvePushNavigationUrl(event.notification.data?.url, self.location.origin)

  event.waitUntil((async () => {
    const windowClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
    await focusOrOpenPushNotificationTarget(
      windowClients,
      targetUrl,
      (url) => self.clients.openWindow(url),
    )
  })())
})

function readPushPayload(event: PushEvent): PushNotificationPayload {
  if (!event.data) {
    return {}
  }

  try {
    return normalizePushNotificationPayload(event.data.json())
  } catch {
    return {
      body: event.data.text(),
    }
  }
}

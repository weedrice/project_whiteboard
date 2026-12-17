import type { Router } from 'vue-router'
import logger from '@/utils/logger'
import { recoverChunkLoad } from '@/pwa'
import { SessionStorage } from '@/utils/storage'

const CHUNK_RELOAD_KEY = 'chunk-reload-attempted'

const isChunkLoadError = (error: Error) => (
    error.message.includes('Failed to fetch dynamically imported module')
    || error.message.includes('Importing a module script failed')
    || error.message.includes('error loading dynamically imported module')
    || error.message.includes('Unable to preload CSS')
    || error.name === 'ChunkLoadError'
)

export const installChunkLoadRecovery = (router: Router) => {
    router.afterEach((_to, _from, failure) => {
        if (!failure && SessionStorage.getString(CHUNK_RELOAD_KEY)) {
            SessionStorage.remove(CHUNK_RELOAD_KEY)
        }
    })

    router.onError((error, to, from) => {
        if (isChunkLoadError(error)) {
            const alreadyRetried = SessionStorage.getString(CHUNK_RELOAD_KEY) === '1'
            if (!alreadyRetried) {
                SessionStorage.setString(CHUNK_RELOAD_KEY, '1')
                // Do not auto-reload without a durable loop guard.
                if (SessionStorage.getString(CHUNK_RELOAD_KEY) === '1') {
                    // A delayed update must not send the user back after they moved on.
                    recoverChunkLoad(() => router.currentRoute.value === from ? to.fullPath : undefined)
                    return
                }
            }
            void router.push({
                name: 'error',
                state: { chunkRetry: to.fullPath },
                query: {
                    status: '500',
                },
            })
            return
        }

        logger.error('Router Error:', error)
        router.push({
            name: 'error',
            query: {
                status: '500',
            },
        })
    })
}

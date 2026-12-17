import { computed, onUnmounted, type Ref } from 'vue'
import type { RouteLocationNormalizedLoaded } from 'vue-router'
import { useToastStore } from '@/stores/toast'
import type { Post } from '@/types'
import { getWindowOrigin } from '@/utils/browserEnv'
import { normalizePostDetailPath } from '@/utils/urlPath'
import logger from '@/utils/logger'

interface UsePostDetailShareOptions {
  route: RouteLocationNormalizedLoaded
  post: Ref<Post | null | undefined>
  t: (key: string) => string
}

export function usePostDetailShare({
  route,
  post,
  t,
}: UsePostDetailShareOptions) {
  const toastStore = useToastStore()
  let isDisposed = false

  function isAbortError(error: unknown) {
    return error instanceof DOMException
      ? error.name === 'AbortError'
      : !!error && typeof error === 'object' && 'name' in error && error.name === 'AbortError'
  }

  const currentUrl = computed(() => {
    const origin = getWindowOrigin('')
    return origin ? `${origin}${normalizePostDetailPath(route.path)}${route.hash}` : ''
  })

  function handleCopyUrl() {
    if (!currentUrl.value) return
    if (typeof navigator === 'undefined' || typeof navigator.clipboard?.writeText !== 'function') {
      toastStore.addToast(t('common.messages.processFailed'), 'error')
      return
    }

    navigator.clipboard.writeText(currentUrl.value).then(() => {
      if (isDisposed) return

      toastStore.addToast(t('common.messages.urlCopied'), 'success')
    }).catch((err) => {
      if (isDisposed) return

      logger.error('Failed to copy URL:', err)
      toastStore.addToast(t('common.messages.processFailed'), 'error')
    })
  }

  function handleShare() {
    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function' && post.value) {
      navigator.share({
        title: post.value.title,
        url: currentUrl.value
      }).catch((err) => {
        if (isDisposed || isAbortError(err)) {
          return
        }

        logger.error('Share failed:', err)
        toastStore.addToast(t('common.messages.processFailed'), 'error')
      })
      return
    }

    handleCopyUrl()
  }

  onUnmounted(() => {
    isDisposed = true
  })

  return {
    handleCopyUrl,
    handleShare,
  }
}

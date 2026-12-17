import { registerSW } from 'virtual:pwa-register'
import type { Pinia } from 'pinia'
import { useToastStore } from '@/stores/toast'
import { whenPwaReloadSafe } from '@/pwaReloadGuard'
import { reloadPage } from '@/utils/pageReload'
import { readonly, ref } from 'vue'

type Translate = (key: string) => string
type StopPwaUpdateChecks = () => void

export const PWA_UPDATE_CHECK_INTERVAL_MS = 60 * 60 * 1000
const RECOVERY_TIMEOUT_MS = 8000
export type PwaUpdateStatus = 'idle' | 'checking' | 'deferred' | 'applying' | 'failed'

const updateStatus = ref<PwaUpdateStatus>('idle')
let retryUpdate: (() => Promise<void>) | null = null
type RecoveryTarget = () => string | undefined
let recoverNavigation: ((target?: RecoveryTarget) => void) | null = null

export const pwaUpdateStatus = readonly(updateStatus)
export const retryPwaUpdate = () => retryUpdate?.() ?? Promise.resolve()

// May also run during the first navigation, before PWA registration completes.
export function recoverChunkLoad(target?: RecoveryTarget) {
  if (recoverNavigation) recoverNavigation(target)
  else whenPwaReloadSafe(() => reloadPage(target?.()))
}

function startPwaUpdateChecks(
  registration: ServiceWorkerRegistration,
  onFailure: () => void,
): StopPwaUpdateChecks {
  const checkForUpdate = async () => {
    if (document.visibilityState !== 'visible' || !navigator.onLine) return
    updateStatus.value = 'checking'
    try {
      await registration.update()
      if (updateStatus.value === 'checking') updateStatus.value = 'idle'
    } catch {
      onFailure()
    }
  }

  const handleVisibilityChange = () => {
    if (document.visibilityState === 'visible') checkForUpdate()
  }

  const intervalId = window.setInterval(checkForUpdate, PWA_UPDATE_CHECK_INTERVAL_MS)
  document.addEventListener('visibilitychange', handleVisibilityChange)

  return () => {
    window.clearInterval(intervalId)
    document.removeEventListener('visibilitychange', handleVisibilityChange)
  }
}

export function registerPwaAutoUpdate(pinia: Pinia, t: Translate): StopPwaUpdateChecks {
  const toastStore = useToastStore(pinia)
  updateStatus.value = 'idle'
  let stopUpdateChecks: StopPwaUpdateChecks = () => undefined
  let swRegistration: ServiceWorkerRegistration | undefined
  let needsReload = false
  let reloadRequested = false
  let stopped = false
  let recoveryTimer: number | undefined
  let recoveryTarget: RecoveryTarget | undefined
  const workers = navigator.serviceWorker
  let controller = workers?.controller

  const markFailed = () => {
    updateStatus.value = 'failed'
    toastStore.addToast(t('common.pwa.updateFailed'), 'error', 8000)
  }

  const applyUpdate = async () => {
    if (stopped || reloadRequested) return
    updateStatus.value = 'applying'
    try {
      // A different tab can activate the worker while this tab defers its update.
      if (needsReload) {
        reloadRequested = true
        window.clearTimeout(recoveryTimer)
        reloadPage(recoveryTarget?.())
        return
      }
      await updateServiceWorker(true)
    } catch {
      markFailed()
    }
  }

  const applyUpdateWhenSafe = () => {
    let activation = Promise.resolve()
    const appliedImmediately = whenPwaReloadSafe(() => {
      activation = applyUpdate()
    })
    if (!appliedImmediately && updateStatus.value !== 'deferred') {
      updateStatus.value = 'deferred'
      toastStore.addToast(t('common.pwa.updateDeferred'), 'info', 8000)
    }
    return activation
  }

  const requestReload = () => {
    if (stopped || reloadRequested) return
    needsReload = true
    void applyUpdateWhenSafe()
  }

  // A different tab can take over without a Workbox waiting event in this tab.
  // controllerchange may precede completion of the worker's activate handlers.
  const onControlled = () => {
    const worker = workers?.controller
    if (worker?.state === 'activating') {
      worker.addEventListener('statechange', requestReload, { once: true })
      return
    }
    requestReload()
  }
  const onControllerChange = () => {
    const previous = controller
    controller = workers.controller
    if (controller && (previous || recoveryTimer !== undefined)) onControlled()
  }
  workers?.addEventListener('controllerchange', onControllerChange)

  const checkBeforeReload = async () => {
    try {
      const registration = swRegistration ?? await workers?.getRegistration()
      if (stopped || reloadRequested) return
      if (registration && !registration.installing && !registration.waiting) {
        await registration.update()
      }
      if (stopped || reloadRequested) return
      if (registration?.waiting) {
        await applyUpdateWhenSafe()
        return
      }
      // Workbox will request activation when installation completes.
      if (registration?.installing || workers?.controller?.state === 'activating') return
    } catch {
      // A failed update check must not prevent the one bounded navigation retry.
    }
    requestReload()
  }
  recoverNavigation = (target) => {
    if (reloadRequested || recoveryTimer !== undefined) return
    recoveryTarget = target
    if (!workers || !navigator.onLine) {
      requestReload()
      return
    }
    recoveryTimer = window.setTimeout(requestReload, RECOVERY_TIMEOUT_MS)
    void checkBeforeReload()
  }

  retryUpdate = async () => {
    if (!navigator.onLine) {
      markFailed()
      return
    }
    if (updateStatus.value === 'failed' && swRegistration) {
      updateStatus.value = 'checking'
      try {
        await swRegistration.update()
      } catch {
        markFailed()
        return
      }
    }
    await applyUpdateWhenSafe()
  }

  const updateServiceWorker = registerSW({
    immediate: true,
    onNeedRefresh() {
      void applyUpdateWhenSafe()
    },
    onNeedReload: onControlled,
    onOfflineReady() {
      toastStore.addToast(t('common.pwa.offlineReady'), 'success')
    },
    onRegisteredSW(_swUrl, registered) {
      if (stopped) return
      stopUpdateChecks()
      if (registered) {
        // Retain the registration so a failed check can be retried by the user.
        swRegistration = registered
      }
      stopUpdateChecks = registered ? startPwaUpdateChecks(registered, markFailed) : () => undefined
    },
  })

  return () => {
    stopped = true
    window.clearTimeout(recoveryTimer)
    workers?.removeEventListener('controllerchange', onControllerChange)
    recoverNavigation = null
    retryUpdate = null
    updateStatus.value = 'idle'
    stopUpdateChecks()
  }
}

// Loaded before the module graph. This file must work without Vue, CSS or a worker.
(() => {
  const key = 'noviis-boot-retried'
  let failed = false

  function showRetry() {
    if (document.querySelector('#app[data-v-app]')) return
    const messages = {
      ko: ['페이지를 불러오지 못했습니다. 연결을 확인하고 다시 시도해 주세요.', '새로고침'],
      en: ['The page could not load. Check your connection and try again.', 'Reload'],
      ja: ['ページを読み込めませんでした。接続を確認して再試行してください。', '再読み込み'],
    }
    const lang = navigator.language.split('-')[0]
    const [message, label] = messages[lang] || messages.ko
    const notice = document.createElement('main')
    notice.lang = messages[lang] ? lang : 'ko'
    notice.setAttribute('role', 'alert')
    notice.className = 'mx-auto max-w-lg p-6'
    const text = document.createElement('p')
    text.textContent = message
    const button = document.createElement('button')
    button.className = 'mt-4 cursor-pointer rounded border px-4 py-2 hover:underline focus-visible:underline'
    button.textContent = label
    button.addEventListener('click', () => location.reload())
    notice.append(text, button)
    document.body.prepend(notice)
  }

  function onError({ target }) {
    if (failed || document.querySelector('#app[data-v-app]')) return
    const entry = target instanceof HTMLScriptElement && target.type === 'module' && target.src
    const style = target instanceof HTMLLinkElement && target.rel === 'stylesheet' && target.href
    if (!entry && !style) return
    const url = new URL(entry || style)
    if (url.origin !== location.origin ||
        !/^\/(?:js\/index-[\w-]+\.js|assets\/(?:index|components)-[\w-]+\.css)$/.test(url.pathname)) return

    failed = true
    try {
      // If storage is blocked, fail visibly instead of entering an endless reload.
      if (navigator.onLine && !sessionStorage.getItem(key) && !sessionStorage.getItem('chunk-reload-attempted')) {
        sessionStorage.setItem(key, '1')
        location.reload()
        return
      }
    } catch { /* Manual retry remains available. */ }
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', showRetry, { once: true })
    } else {
      showRetry()
    }
  }

  window.addEventListener('error', onError, true)
  window.addEventListener('load', () => {
    window.removeEventListener('error', onError, true)
    if (!failed) {
      try { sessionStorage.removeItem(key) } catch { /* Storage is optional. */ }
    }
  }, { once: true })
})()

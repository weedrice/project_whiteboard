export function reloadPage(target?: string) {
    if (typeof window === 'undefined') return
    // Only replay a same-origin Vue route. Never treat a URL from history as
    // an external redirect or use a hash-only navigation to recover a module.
    const { location } = window
    if (typeof target === 'string' && /^\/(?![\\/])/.test(target)) {
        const url = new URL(target, location.origin)
        if (url.origin === location.origin &&
            (url.pathname !== location.pathname || url.search !== location.search)) {
            location.replace(url.href)
            return
        }
    }
    window.location.reload()
}

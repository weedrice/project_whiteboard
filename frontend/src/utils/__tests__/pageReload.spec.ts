import { afterEach, describe, expect, it, vi } from 'vitest'
import { reloadPage } from '../pageReload'

describe('reloadPage', () => {
    afterEach(() => {
        vi.unstubAllGlobals()
    })

    it('does not throw when window is unavailable', () => {
        vi.stubGlobal('window', undefined)

        expect(() => reloadPage()).not.toThrow()
    })

    it('replays only changed internal routes and reloads instead of following external URLs', () => {
        const location = { origin: 'https://example.test', pathname: '/', search: '', reload: vi.fn(), replace: vi.fn() }
        vi.stubGlobal('window', { location })
        reloadPage('/boards/?page=2#top')
        expect(location.replace).toHaveBeenCalledExactlyOnceWith('https://example.test/boards/?page=2#top')
        for (const path of ['/', '/#same', '//other.test', '/\\other.test', 'https://other.test/']) reloadPage(path)
        expect(location.replace).toHaveBeenCalledTimes(1)
        expect(location.reload).toHaveBeenCalledTimes(5)
    })
})

import { mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, ref } from 'vue'
import GlobalSearchBar from '../GlobalSearchBar.vue'
import type { BoardListItem } from '@/types'

const boards: BoardListItem[] = [
    {
        boardId: 1,
        boardName: 'Vue',
        boardUrl: 'vue',
        description: 'Vue board',
        sortOrder: 1,
        subscriberCount: 3,
        postCount: 10,
        isSubscribed: false,
        isActive: true,
        isPublic: true,
        subscriptionAccessible: true,
    },
]

const routerPush = vi.fn()
const invalidateQueries = vi.fn()
const mobileViewport = ref(false)
const boardIsError = ref(false)
const boardIsFetching = ref(false)
const refetchBoards = vi.fn()

vi.mock('vue-router', () => ({
    useRoute: () => ({
        name: 'home',
        query: {},
    }),
    useRouter: () => ({
        push: routerPush,
    }),
}))

vi.mock('@tanstack/vue-query', () => ({
    useQueryClient: () => ({
        invalidateQueries,
    }),
}))

vi.mock('@/stores/auth', () => ({
    useAuthStore: () => ({ sessionGeneration: 0 }),
}))

vi.mock('vue-i18n', () => ({
    useI18n: () => ({
        t: (key: string, params?: Record<string, string>) => (
            key === 'search.doSearch' ? `검색: ${params?.query}` : key
        ),
    }),
}))

vi.mock('@/features/board/useBoard', () => ({
    useBoard: () => ({
        useBoards: () => ({
            data: ref(boards),
            isError: boardIsError,
            isFetching: boardIsFetching,
            refetch: refetchBoards,
        }),
    }),
}))

vi.mock('@/composables/useDebounce', () => ({
    useDebounce: <T>(value: T) => value,
}))

vi.mock('@/composables/useMediaQuery', () => ({
    useMobileViewport: () => mobileViewport,
}))

const mountSearchBar = () => mount(GlobalSearchBar, {
    attachTo: document.body,
    global: {
        mocks: {
            $t: (key: string, params?: Record<string, string>) => (
                key === 'search.doSearch' ? `검색: ${params?.query}` : key
            ),
        },
        stubs: {
            Search: true,
            X: true,
        },
    },
})

describe('GlobalSearchBar', () => {
    beforeEach(() => {
        routerPush.mockClear()
        invalidateQueries.mockClear()
        mobileViewport.value = false
        boardIsError.value = false
        boardIsFetching.value = false
        refetchBoards.mockClear()
    })

    afterEach(() => {
        document.body.innerHTML = ''
    })

    it('reserves a 44px collapsed search target on mobile', () => {
        mobileViewport.value = true
        const wrapper = mountSearchBar()

        expect(wrapper.get('.nv-global-search-toggle').classes()).toEqual(
            expect.arrayContaining(['h-11', 'w-11', 'flex-shrink-0']),
        )
        expect(Array.from(wrapper.get('.nv-global-search-toggle').element.parentElement?.classList ?? [])).toEqual(
            expect.arrayContaining(['w-11', 'sm:w-10']),
        )
    })

    it('connects search input combobox attributes to board results', async () => {
        const wrapper = mountSearchBar()
        const input = wrapper.get('input')

        expect(input.attributes()).toMatchObject({
            id: 'global-search-input',
            role: 'combobox',
            'aria-expanded': 'false',
            'aria-controls': 'global-search-board-results',
            autocomplete: 'off',
        })
        expect(wrapper.get('label').classes()).toContain('sr-only')
        expect(wrapper.get('label').text()).toBe('search.globalPlaceholder')

        await input.setValue('Vue')
        await input.trigger('focus')

        const listbox = wrapper.get('#global-search-board-results')
        const option = wrapper.get('#global-search-board-results-vue')

        expect(input.attributes('aria-expanded')).toBe('true')
        expect(listbox.attributes('role')).toBe('listbox')
        expect(listbox.attributes('aria-label')).toBe('search.boardResultsLabel')
        expect(option.attributes('role')).toBe('option')
        expect(option.attributes('aria-selected')).toBe('false')

        await option.trigger('mouseenter')

        expect(wrapper.get('input').attributes('aria-activedescendant')).toBe('global-search-board-results-vue')
        expect(wrapper.get('#global-search-board-results-vue').attributes('aria-selected')).toBe('true')
    })

    it('renders mobile results through teleport after expanding search', async () => {
        mobileViewport.value = true
        const wrapper = mountSearchBar()

        await wrapper.get('button[aria-label="search.globalPlaceholder"]').trigger('click')
        await nextTick()

        const input = wrapper.get('input')
        await input.setValue('Vue')
        await input.trigger('focus')

        const dropdown = document.body.querySelector('.nv-global-search-dropdown')
        const listbox = document.body.querySelector('#global-search-board-results')

        expect(dropdown).not.toBeNull()
        expect(dropdown?.classList.contains('fixed')).toBe(true)
        expect(dropdown?.classList.contains('nv-global-search-mobile-results')).toBe(true)
        expect(listbox?.getAttribute('role')).toBe('listbox')
        expect(document.body.querySelector('#global-search-board-results-vue')?.getAttribute('role')).toBe('option')
    })

    it('keeps teleported mobile results open on retry and still closes on outside click', async () => {
        mobileViewport.value = true
        boardIsError.value = true
        const wrapper = mountSearchBar()
        try {
            await wrapper.get('button[aria-label="search.globalPlaceholder"]').trigger('click')
            const input = wrapper.get('input')
            await input.setValue('Vue')
            await input.trigger('focus')

            const retryButton = document.body.querySelector<HTMLButtonElement>('.nv-global-search-mobile-results [role="alert"] button')
            expect(retryButton).not.toBeNull()
            retryButton!.click()
            await nextTick()

            expect(refetchBoards).toHaveBeenCalledOnce()
            expect(wrapper.get('input').element.value).toBe('Vue')
            expect(wrapper.get('input').attributes('aria-expanded')).toBe('true')
            boardIsError.value = false
            await nextTick()
            expect(document.body.querySelector('#global-search-board-results-vue')).not.toBeNull()

            document.body.click()
            await nextTick()
            expect(wrapper.find('input').exists()).toBe(false)
            expect(document.body.querySelector('.nv-global-search-mobile-results')).toBeNull()
        } finally {
            wrapper.unmount()
        }
    })

    it('restores focus to the mobile search trigger when Escape collapses search', async () => {
        mobileViewport.value = true
        const wrapper = mountSearchBar()

        await wrapper.get('button[aria-label="search.globalPlaceholder"]').trigger('click')
        await nextTick()

        await wrapper.get('input').trigger('keydown', { key: 'Escape' })
        await nextTick()

        const searchTrigger = wrapper.get('button[aria-label="search.globalPlaceholder"]')
        expect(document.activeElement).toBe(searchTrigger.element)
    })

    it('collapses expanded mobile search on outside click while input remains focused', async () => {
        mobileViewport.value = true
        const wrapper = mountSearchBar()

        await wrapper.get('button[aria-label="search.globalPlaceholder"]').trigger('click')
        await nextTick()

        const input = wrapper.get('input')
        await input.setValue('Vue')
        await input.trigger('focus')
        ;(input.element as HTMLInputElement).focus()

        expect(document.body.querySelector('.nv-global-search-dropdown')).not.toBeNull()

        document.body.dispatchEvent(new MouseEvent('click', { bubbles: true }))
        await nextTick()

        expect(document.body.querySelector('.nv-global-search-dropdown')).toBeNull()
        expect(wrapper.find('input').exists()).toBe(false)
        expect(wrapper.find('button[aria-label="search.globalPlaceholder"]').exists()).toBe(true)
    })

    it('submits search with Enter when no board option is selected', async () => {
        const wrapper = mountSearchBar()
        const input = wrapper.get('input')

        await input.setValue('Vue')
        await input.trigger('focus')
        await input.trigger('keydown', { key: 'Enter' })

        expect(routerPush).toHaveBeenCalledWith({
            name: 'search',
            query: { q: 'Vue' },
        })
    })

    it.each([
        { key: ' ', selected: false },
        { key: ' ', selected: true },
        { key: 'Home', selected: false },
        { key: 'Home', selected: true },
        { key: 'End', selected: false },
        { key: 'End', selected: true },
    ])('keeps $key native with autocomplete selected=$selected', async ({ key, selected }) => {
        const wrapper = mountSearchBar()
        const input = wrapper.get('input')
        await input.setValue('Vue')
        await input.trigger('focus')
        if (selected) await input.trigger('keydown', { key: 'ArrowDown' })

        const event = new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true })
        input.element.dispatchEvent(event)
        await nextTick()

        expect(event.defaultPrevented).toBe(false)
        expect(routerPush).not.toHaveBeenCalled()
        expect(input.element.value).toBe('Vue')
        expect(wrapper.get('#global-search-board-results-vue').attributes('aria-selected'))
            .toBe(String(selected))
        wrapper.unmount()
    })

    it.each(['ArrowDown', 'ArrowUp'])('still selects an autocomplete result with %s and Enter', async (key) => {
        const wrapper = mountSearchBar()
        const input = wrapper.get('input')
        await input.setValue('Vue')
        await input.trigger('focus')
        await input.trigger('keydown', { key })
        await input.trigger('keydown', { key: 'Enter' })

        expect(routerPush).toHaveBeenCalledWith('/board/vue/')
        wrapper.unmount()
    })

    it.each([
        { key: 'Enter', selected: false, mobile: false },
        { key: 'Enter', selected: true, mobile: false },
        { key: 'Escape', selected: false, mobile: false },
        { key: 'Escape', selected: false, mobile: true },
        { key: 'ArrowDown', selected: false, mobile: false },
        { key: 'ArrowUp', selected: false, mobile: false },
    ].flatMap((scenario) => [
        { ...scenario, marker: 'isComposing', isComposing: true, keyCode: 0 },
        { ...scenario, marker: 'keyCode 229', isComposing: false, keyCode: 229 },
    ]))('leaves IME $key to $marker (selected=$selected, mobile=$mobile)', async ({
        key, selected, mobile, isComposing, keyCode,
    }) => {
        mobileViewport.value = mobile
        const wrapper = mountSearchBar()
        if (mobile) {
            await wrapper.get('button[aria-label="search.globalPlaceholder"]').trigger('click')
            await nextTick()
        }
        const input = wrapper.get('input')
        await input.setValue('Vue')
        input.element.focus()
        if (selected) await input.trigger('keydown', { key: 'ArrowDown' })
        const activeDescendant = input.attributes('aria-activedescendant')

        const event = new KeyboardEvent('keydown', {
            key, isComposing, keyCode, bubbles: true, cancelable: true,
        })
        input.element.dispatchEvent(event)
        await nextTick()

        expect(event.defaultPrevented).toBe(false)
        expect(routerPush).not.toHaveBeenCalled()
        expect(document.activeElement).toBe(input.element)
        expect(wrapper.find('input').exists()).toBe(true)
        expect(input.attributes('aria-expanded')).toBe('true')
        expect(input.attributes('aria-activedescendant')).toBe(activeDescendant)
        wrapper.unmount()
    })

    it('shows a retryable board autocomplete error instead of an empty result', async () => {
        boardIsError.value = true
        const wrapper = mountSearchBar()
        const input = wrapper.get('input')
        await input.setValue('Vue')
        await input.trigger('focus')

        const alert = wrapper.get('[role="alert"]')
        expect(alert.text()).toContain('common.messages.loadFailed')
        await alert.get('button').trigger('click')
        expect(refetchBoards).toHaveBeenCalledOnce()
    })
})

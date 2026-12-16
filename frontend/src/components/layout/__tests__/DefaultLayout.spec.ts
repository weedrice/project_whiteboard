import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import { defineComponent, h, nextTick, reactive, ref } from 'vue'
import logoLight from '@/assets/noviis.svg'
import logoDark from '@/assets/noviis-dark.svg'
import logoKoLight from '@/assets/noviis-ko.svg'
import logoKoDark from '@/assets/noviis-ko-dark.svg'

const routeState = ref({ name: 'home' as string | null, fullPath: '/' })
const locale = ref('ko')
const themeStore = reactive({ isDark: false })
const routerPush = vi.fn()
const toggleThemePreference = vi.hoisted(() => vi.fn())
const authMocks = vi.hoisted(() => {
    const logout = vi.fn()
    return {
        logout,
        authStore: {
            isAuthenticated: false,
            user: null as null | Record<string, unknown>,
            logout,
        },
    }
})
const keyboardStore = vi.hoisted(() => ({
    isShortcutsModalOpen: false,
    closeDropdown: vi.fn(),
    setOpenDropdown: vi.fn(),
    closeShortcutsModal: vi.fn(),
    toggleShortcutsModal: vi.fn(),
}))
const notificationMocks = vi.hoisted(() => ({
    connectToSse: vi.fn(),
    closeSse: vi.fn(),
    unreadCount: { __v_isRef: true as const, value: 0 },
}))

vi.mock('vue-router', () => ({
    createRouter: vi.fn(() => ({
        beforeEach: vi.fn(),
        afterEach: vi.fn(),
        onError: vi.fn(),
    })),
    createWebHistory: vi.fn(() => ({})),
    useRoute: () => routeState.value,
    useRouter: () => ({ push: routerPush }),
    RouterLink: defineComponent({
        props: { to: { type: [String, Object], required: false } },
        setup(_props, { slots }) {
            return () => h('a', slots.default?.())
        },
    }),
    RouterView: defineComponent({
        setup() {
            return () => h('div', 'router-view')
        },
    }),
}))

vi.mock('lucide-vue-next', () => ({
    AtSign: defineComponent({ setup: () => () => h('i') }),
    Award: defineComponent({ setup: () => () => h('i') }),
    Bell: defineComponent({ setup: () => () => h('i') }),
    Heart: defineComponent({ setup: () => () => h('i') }),
    Mail: defineComponent({ setup: () => () => h('i') }),
    Megaphone: defineComponent({ setup: () => () => h('i') }),
    MessageCircle: defineComponent({ setup: () => () => h('i') }),
    Reply: defineComponent({ setup: () => () => h('i') }),
    ShieldAlert: defineComponent({ setup: () => () => h('i') }),
}))

vi.mock('@/stores/auth', () => ({
    useAuthStore: () => authMocks.authStore,
}))

vi.mock('@/stores/theme', () => ({
    useThemeStore: () => themeStore,
}))

vi.mock('@/composables/useThemePreference', () => ({
    useThemePreference: () => ({
        toggleTheme: toggleThemePreference,
    }),
}))

vi.mock('@/stores/keyboard', () => ({
    useKeyboardStore: () => keyboardStore,
}))

vi.mock('vue-i18n', async (importOriginal) => {
    const actual = await importOriginal<typeof import('vue-i18n')>()
    return {
        ...actual,
        useI18n: () => ({
            locale,
            t: (key: string, values?: Record<string, string>) => {
                if (key === 'layout.a11y.openNotifications') return 'Open notifications'
                if (key === 'layout.a11y.goToNotifications') return 'Go to notifications'
                if (key === 'notification.unreadNotifications') return `${values?.count} unread notifications`
                if (key === 'layout.a11y.homeLink') return `${values?.appName ?? 'Noviis'} home`
                if (key === 'common.skipToContent') return 'Skip to content'
                if (key === 'common.appName') return 'Noviis'
                return key
            },
        }),
    }
})

vi.mock('@/features/notifications/queries/useNotification', () => ({
    useNotification: () => ({
        useUnreadCount: () => ({ data: notificationMocks.unreadCount }),
        connectToSse: notificationMocks.connectToSse,
        closeSse: notificationMocks.closeSse,
    }),
}))

vi.mock('@/features/notifications/stream/useNotificationStream', async () => {
    const { onUnmounted } = await vi.importActual<typeof import('vue')>('vue')

    return {
        useNotificationStream: (isAuthenticated: () => boolean) => {
            if (isAuthenticated()) {
                notificationMocks.connectToSse()
            } else {
                notificationMocks.closeSse()
            }
            onUnmounted(notificationMocks.closeSse)
            return { unreadCount: notificationMocks.unreadCount }
        },
    }
})

vi.mock('@/components/user/BadgeAwardCelebration.vue', () => ({
    default: defineComponent({
        name: 'BadgeAwardCelebration',
        setup: () => () => h('div', { 'data-testid': 'badge-award-celebration' }),
    }),
}))

vi.mock('@/utils/keyboard', async (importOriginal) => ({
    ...await importOriginal<typeof import('@/utils/keyboard')>(),
    isInputFocused: () => false,
}))

import DefaultLayout from '../DefaultLayout.vue'

const MobileBottomNavStub = defineComponent({
    name: 'MobileBottomNav',
    props: {
        hidden: { type: Boolean, default: false },
    },
    setup(props) {
        return () => h('div', { 'data-testid': 'mobile-bottom-nav', 'data-hidden': String(props.hidden) })
    },
})

describe('DefaultLayout', () => {
    beforeEach(() => {
        vi.clearAllMocks()
        locale.value = 'ko'
        themeStore.isDark = false
        toggleThemePreference.mockClear()
        authMocks.authStore.isAuthenticated = false
        authMocks.authStore.user = null
        keyboardStore.isShortcutsModalOpen = false
        notificationMocks.unreadCount.value = 0
        routeState.value = { name: 'home', fullPath: '/' }
        Object.defineProperty(window, 'matchMedia', {
            writable: true,
            value: vi.fn().mockImplementation(() => ({
                matches: true,
                addEventListener: vi.fn(),
                removeEventListener: vi.fn(),
            })),
        })
    })

    it('hides and restores the mobile bottom nav in response to editor focus events', async () => {
        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: {
                    $t: (key: string) => key,
                },
            },
        })

        expect(wrapper.get('[data-testid="mobile-bottom-nav"]').attributes('data-hidden')).toBe('false')

        window.dispatchEvent(new CustomEvent('noviis:editor-focus-change', { detail: true }))
        await nextTick()
        expect(wrapper.get('[data-testid="mobile-bottom-nav"]').attributes('data-hidden')).toBe('true')

        window.dispatchEvent(new CustomEvent('noviis:editor-focus-change', { detail: false }))
        await nextTick()
        expect(wrapper.get('[data-testid="mobile-bottom-nav"]').attributes('data-hidden')).toBe('false')

        wrapper.unmount()
    })

    it('keeps the home logo at full width and selects the mobile language and theme', async () => {
        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    RouterLink: RouterLinkStub,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: {
                    $t: (key: string) => key,
                },
            },
        })

        const homeLink = wrapper.get('a[aria-label="Noviis home"]')
        const desktopLogo = homeLink.get('img[alt="common.appName"]')
        const mobileLogo = homeLink.get('img[alt=""]')

        expect(homeLink.classes()).toContain('shrink-0')
        expect(desktopLogo.classes()).toEqual(expect.arrayContaining(['shrink-0', 'object-contain', 'hidden', 'md:block']))
        expect(mobileLogo.classes()).toContain('md:hidden')
        expect(desktopLogo.attributes('src')).toBe(logoLight)
        expect(mobileLogo.attributes('src')).toBe(logoKoLight)

        themeStore.isDark = true
        await nextTick()
        expect(desktopLogo.attributes('src')).toBe(logoDark)
        expect(mobileLogo.attributes('src')).toBe(logoKoDark)

        for (const language of ['en', 'ja']) {
            locale.value = language
            await nextTick()
            expect(homeLink.findAll('img')).toHaveLength(1)
            expect(homeLink.get('img').attributes('src')).toBe(logoDark)
            expect(homeLink.get('img').classes()).not.toContain('hidden')
        }
        wrapper.unmount()
    })

    it('does not own the app-wide notification stream lifecycle', () => {
        authMocks.authStore.isAuthenticated = true

        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: {
                    $t: (key: string) => key,
                },
            },
        })

        expect(notificationMocks.connectToSse).not.toHaveBeenCalled()

        wrapper.unmount()

        expect(notificationMocks.closeSse).not.toHaveBeenCalled()
    })

    it('keeps global keyboard shortcuts wired through the extracted handler', async () => {
        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: {
                    $t: (key: string) => key,
                },
            },
        })

        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'k', ctrlKey: true }))
        await nextTick()

        expect(routerPush).toHaveBeenCalledWith('/search')

        wrapper.unmount()
        routerPush.mockClear()

        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'h' }))
        await nextTick()

        expect(routerPush).not.toHaveBeenCalled()
    })

    it('announces notification dropdown expanded state and panel relationship', async () => {
        authMocks.authStore.isAuthenticated = true
        authMocks.authStore.user = { displayName: 'Tester' }

        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: {
                    $t: (key: string) => key,
                },
            },
        })

        const notificationButton = wrapper.get('button[aria-label="Open notifications"]')
        expect(notificationButton.attributes('aria-expanded')).toBe('false')
        expect(notificationButton.attributes('aria-controls')).toBe('notification-dropdown-panel')

        await notificationButton.trigger('click')

        expect(notificationButton.attributes('aria-expanded')).toBe('true')
        expect(wrapper.find('#notification-dropdown-panel').exists()).toBe(true)
    })

    it('moves focus into the opened notification dialog and restores it on Escape', async () => {
        authMocks.authStore.isAuthenticated = true
        authMocks.authStore.user = { displayName: 'Tester' }
        const NotificationDropdownStub = defineComponent({
            setup: () => () => h('div', { role: 'dialog' }, [h('button', 'First notification action')]),
        })
        const host = document.createElement('div')
        document.body.appendChild(host)
        const wrapper = mount(DefaultLayout, {
            attachTo: host,
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: NotificationDropdownStub,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: { $t: (key: string) => key },
            },
        })

        const trigger = wrapper.get('button[aria-controls="notification-dropdown-panel"]')
        ;(trigger.element as HTMLButtonElement).focus()
        await trigger.trigger('click')
        await nextTick()

        expect(document.activeElement?.textContent).toContain('First notification action')

        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
        await nextTick()

        expect(wrapper.find('#notification-dropdown-panel').exists()).toBe(false)
        expect(document.activeElement).toBe(trigger.element)
        wrapper.unmount()
        host.remove()
    })

    it('closes shell dropdowns on navigation without restoring focus to the old trigger', async () => {
        authMocks.authStore.isAuthenticated = true
        authMocks.authStore.user = { displayName: 'Tester' }
        const NotificationDropdownStub = defineComponent({
            setup: () => () => h('div', [h('button', 'Notification action')]),
        })
        const wrapper = mount(DefaultLayout, {
            attachTo: document.body,
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: NotificationDropdownStub,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: { $t: (key: string) => key },
            },
        })
        const trigger = wrapper.get('button[aria-controls="notification-dropdown-panel"]')
        await trigger.trigger('click')
        await nextTick()
        expect(document.activeElement?.textContent).toContain('Notification action')

        routeState.value.name = 'boards'
        routeState.value.fullPath = '/boards'
        await nextTick()

        expect(wrapper.find('#notification-dropdown-panel').exists()).toBe(false)
        expect(document.activeElement).not.toBe(trigger.element)
        wrapper.unmount()
    })

    it('includes the unread count in notification controls and the live status', () => {
        authMocks.authStore.isAuthenticated = true
        authMocks.authStore.user = { displayName: 'Tester' }
        notificationMocks.unreadCount.value = 3

        const wrapper = mount(DefaultLayout, {
            global: {
                stubs: {
                    'router-link': true,
                    'router-view': true,
                    NotificationDropdown: true,
                    UserDropdown: true,
                    BoardDropdown: true,
                    Footer: true,
                    GlobalSearchBar: true,
                    KeyboardShortcutsModal: true,
                    RecentBoardsBar: true,
                    MobileBottomNav: MobileBottomNavStub,
                },
                mocks: { $t: (key: string) => key },
            },
        })

        expect(wrapper.get('button[aria-controls="notification-dropdown-panel"]').attributes('aria-label'))
            .toBe('Open notifications. 3 unread notifications')
        expect(wrapper.get('[role="status"]').text()).toBe('3 unread notifications')
    })
})

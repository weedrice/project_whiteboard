<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  ChevronDown,
  LayoutDashboard,
  Activity,
  Users,
  ShieldAlert,
  Settings,
  UserCog,
  FileText,
  Bug,
  MessageSquare,
  ListTree,
  Store,
} from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'

const route = useRoute()
const { t } = useI18n()

const skipToMainContent = (event: Event) => {
  event.preventDefault()
  const mainContent = document.getElementById('admin-main-content')
  if (!mainContent) return

  mainContent.focus()
  mainContent.scrollIntoView({ block: 'start' })
}
const isMobileMenuOpen = ref(false)

const navigation = computed(() => [
  { name: t('admin.menu.dashboard'), href: '/admin/dashboard', icon: LayoutDashboard },
  { name: t('admin.monitoring.title'), href: '/admin/monitoring', icon: Activity },
  { name: t('admin.menu.users'), href: '/admin/users', icon: Users },
  { name: t('admin.menu.boards'), href: '/admin/boards', icon: LayoutDashboard },
  { name: t('admin.menu.shop'), href: '/admin/shop', icon: Store },
  { name: t('admin.menu.inquiries'), href: '/admin/inquiries', icon: MessageSquare },
  { name: t('admin.menu.admins'), href: '/admin/admins', icon: UserCog },
  { name: t('admin.menu.reports'), href: '/admin/reports', icon: FileText },
  { name: t('admin.menu.errorLogs'), href: '/admin/error-logs', icon: Bug },
  { name: t('admin.menu.security'), href: '/admin/security', icon: ShieldAlert },
  { name: t('admin.menu.settings'), href: '/admin/settings', icon: Settings },
  { name: t('admin.menu.commonCodes'), href: '/admin/common-codes', icon: ListTree },
])

const activeNavigationItem = computed(() => (
  navigation.value.find((item) => route.path.startsWith(item.href)) ?? navigation.value[0]
))

watch(
  () => route.fullPath,
  () => {
    isMobileMenuOpen.value = false
  },
)

</script>

<template>
  <div class="min-h-dvh nv-page flex transition-colors duration-200">
    <a
      href="#admin-main-content"
      class="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-[var(--nv-z-popup)] focus:rounded-full focus:bg-[var(--nv-accent)] focus:px-4 focus:py-2 focus:text-sm focus:font-medium focus:text-[var(--nv-on-accent)]"
      @click="skipToMainContent"
    >
      {{ t('common.skipToContent') }}
    </a>
    <!-- Sidebar -->
    <div class="hidden md:flex md:w-64 md:flex-col md:fixed md:inset-y-0">
      <div class="flex-1 flex flex-col min-h-0 nv-admin-sidebar">
        <div class="flex items-center h-16 flex-shrink-0 px-4 nv-admin-sidebar-header">
          <router-link to="/" class="text-xl font-semibold nv-admin-sidebar-title">{{ t('admin.layout.title')
          }}</router-link>
        </div>
        <div class="flex-1 flex flex-col overflow-y-auto">
          <nav class="flex-1 px-2 py-4 space-y-1">
            <router-link v-for="item in navigation" :key="item.name" :to="item.href"
              class="nv-admin-sidebar-link flex items-center px-2 py-2 text-sm font-medium rounded-md"
              :class="{ 'nv-admin-sidebar-link-active': route.path.startsWith(item.href) }">
              <component :is="item.icon" class="nv-admin-sidebar-icon mr-3 flex-shrink-0 h-6 w-6"
                aria-hidden="true" />
              {{ item.name }}
            </router-link>
          </nav>
        </div>

      </div>
    </div>

    <!-- Main content -->
    <div class="min-w-0 flex flex-1 flex-col md:pl-64">
      <header class="md:hidden sticky top-0 z-[var(--nv-z-sticky)] border-b border-[var(--nv-line)] bg-[color-mix(in_srgb,var(--nv-surface)_90%,transparent)] backdrop-blur-[var(--nv-chrome-blur)]">
        <div class="flex h-14 items-center justify-between gap-3 px-4">
          <router-link to="/" class="min-w-0 text-base font-semibold nv-title">
            {{ t('admin.layout.title') }}
          </router-link>
          <button
            type="button"
            class="inline-flex min-w-0 cursor-pointer items-center gap-2 rounded-md border border-[var(--nv-line)] px-3 py-2 text-sm font-medium nv-text transition-colors nv-hover-surface nv-press-surface nv-focus-ring"
            :aria-expanded="isMobileMenuOpen"
            aria-controls="admin-mobile-nav"
            @click="isMobileMenuOpen = !isMobileMenuOpen"
          >
            <component :is="activeNavigationItem.icon" class="h-4 w-4 flex-shrink-0" aria-hidden="true" />
            <span class="truncate">{{ activeNavigationItem.name }}</span>
            <ChevronDown
              class="h-4 w-4 flex-shrink-0 transition-transform"
              :class="{ 'rotate-180': isMobileMenuOpen }"
              aria-hidden="true"
            />
          </button>
        </div>

        <nav
          v-if="isMobileMenuOpen"
          id="admin-mobile-nav"
          class="max-h-[calc(100dvh-3.5rem)] overflow-y-auto border-t border-[var(--nv-line)] px-2 py-2"
          :aria-label="t('admin.layout.title')"
        >
          <router-link
            v-for="item in navigation"
            :key="item.name"
            :to="item.href"
            class="flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium nv-text"
            :class="{ 'nv-admin-sidebar-link-active': route.path.startsWith(item.href) }"
          >
            <component :is="item.icon" class="h-5 w-5 flex-shrink-0" aria-hidden="true" />
            {{ item.name }}
          </router-link>
        </nav>
      </header>

      <main id="admin-main-content" tabindex="-1" class="min-w-0 flex-1 outline-none">
        <div class="min-w-0 py-6">
          <div class="min-w-0 px-4 sm:px-6 md:px-8">
            <router-view></router-view>
          </div>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { vImageState } from '@/directives/imageState'
import type { RouteLocationRaw } from 'vue-router'
import { ShieldCheck, User } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import UserMenu from '@/components/common/widgets/UserMenu.vue'
import type { BoardDetail } from '@/types/board'
import { getOptimizedBoardIconUrl, handleImageError } from '@/utils/image'
import { encodePathSegment } from '@/utils/urlPath'
import { formatInteger } from '@/utils/numberFormat'

withDefaults(defineProps<{
  board: BoardDetail
  canWrite: boolean
  isAuthenticated: boolean
  isSubscribePending: boolean
  buildBoardListRoute: () => RouteLocationRaw
  headingTag?: 'h1' | 'h2'
}>(), {
  headingTag: 'h1',
})

const emit = defineEmits<{
  (e: 'subscribe'): void
}>()

const { t } = useI18n()
</script>

<template>
  <section class="nv-board-panel nv-elevated-surface nv-board-header-panel p-4 sm:p-6">
    <div class="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
      <div class="flex min-w-0 flex-1 items-start gap-3 sm:gap-4">
        <router-link :to="buildBoardListRoute()" class="nv-board-icon-wrap flex-shrink-0">
          <img v-image-state
            v-if="board.iconUrl"
            :src="getOptimizedBoardIconUrl(board.iconUrl, 96)"
            class="nv-board-icon"
            alt=""
            @error="handleImageError($event)"
          />
          <div v-else class="nv-board-icon-fallback">
            <span>{{ board.boardName?.[0] || '#' }}</span>
          </div>
        </router-link>

        <div class="min-w-0 flex-1 space-y-2.5">
          <div class="flex flex-wrap items-center gap-2">
            <router-link :to="buildBoardListRoute()" class="inline-flex min-w-0 max-w-full items-center gap-2">
              <component :is="headingTag" class="nv-page-title-typography truncate tracking-[-0.04em] text-[var(--nv-ink)]">
                {{ board.boardName }}
              </component>
            </router-link>

            <BaseButton
              v-if="isAuthenticated"
              size="sm"
              :variant="board.isSubscribed ? 'secondary' : 'primary'"
              :disabled="isSubscribePending"
              :aria-busy="isSubscribePending ? 'true' : 'false'"
              class="nv-board-subscribe-btn"
              @click="emit('subscribe')"
            >
              {{ board.isSubscribed ? $t('common.unsubscribe') : $t('common.subscribe') }}
            </BaseButton>
          </div>

          <div class="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm text-[var(--nv-ink-soft)]">
            <span class="inline-flex items-center gap-1.5">
              <User class="h-4 w-4" />
              {{ $t('common.subscribers') }} {{ formatInteger(board.subscriberCount) }}
            </span>
            <span class="inline-flex items-center gap-1.5">
              <span class="font-medium text-[var(--nv-ink)]">{{ t('board.detail.defaultAdminName') }}</span>
              <UserMenu
                v-if="board.adminUserId"
                :user-id="board.adminUserId"
                :withdrawn="board.adminWithdrawn"
                :display-name="board.adminDisplayName || t('board.detail.defaultAdminName')"
                size="inherit"
              />
              <span v-else>{{ board.adminDisplayName || t('board.detail.defaultAdminName') }}</span>
            </span>
          </div>

          <p class="max-w-3xl text-sm leading-6 text-[var(--nv-ink-soft)] sm:text-body-compact">
            {{ board.description || t('board.list.noDesc') }}
          </p>
        </div>
      </div>

      <div v-if="board.isAdmin || canWrite" class="flex w-full flex-col gap-2 lg:w-auto lg:min-w-[7rem] lg:items-end lg:self-stretch">
        <div class="flex gap-2 lg:justify-end">
          <router-link
            v-if="board.isAdmin"
            :to="`/board/${encodePathSegment(board.boardUrl)}/edit`"
            class="nv-board-manage-btn"
          >
            <ShieldCheck class="h-4 w-4" />
            {{ $t('common.manage') }}
          </router-link>
        </div>

        <router-link
          v-if="canWrite"
          :to="`/board/${encodePathSegment(board.boardUrl)}/write`"
          class="nv-board-write-btn text-sm lg:mt-auto"
        >
          {{ $t('common.write') }}
        </router-link>
      </div>
    </div>
  </section>
</template>

<style scoped>
.nv-board-panel {
  background: color-mix(in srgb, var(--nv-surface) 94%, transparent);
  border: 1px solid var(--nv-line);
  border-radius: var(--nv-radius-lg);
  box-shadow: var(--nv-shadow-card);
}

.nv-board-header-panel {
  background:
    linear-gradient(180deg, color-mix(in srgb, var(--nv-surface-2) 45%, transparent), transparent),
    color-mix(in srgb, var(--nv-surface) 96%, transparent);
  border-bottom: 0;
  border-bottom-left-radius: 0;
  border-bottom-right-radius: 0;
}

.nv-board-icon-wrap {
  border-radius: var(--nv-radius-lg);
  display: inline-flex;
}

.nv-board-icon,
.nv-board-icon-fallback {
  border-radius: var(--nv-radius-lg);
  height: 5.5rem;
  width: 5.5rem;
}

.nv-board-icon {
  border: 1px solid var(--nv-line);
  object-fit: cover;
}

.nv-board-icon-fallback {
  align-items: center;
  background: var(--nv-accent-bg);
  color: var(--nv-accent);
  display: inline-flex;
  font-size: var(--text-display);
  font-weight: 700;
  justify-content: center;
}

.nv-board-manage-btn,
.nv-board-subscribe-btn,
.nv-board-write-btn {
  align-items: center;
  border-radius: var(--nv-radius-sm);
  display: inline-flex;
  font-weight: 500;
  justify-content: center;
  transition: background-color 0.2s ease, border-color 0.2s ease, color 0.2s ease, box-shadow 0.2s ease;
}

.nv-board-manage-btn,
.nv-board-subscribe-btn {
  font-size: var(--text-compact);
}

.nv-board-subscribe-btn {
  min-height: 1.95rem;
  padding: 0.35rem 0.65rem;
}

.nv-board-manage-btn {
  background: var(--nv-surface);
  border: 1px solid var(--nv-line);
  color: var(--nv-ink);
  gap: 0.375rem;
  min-height: 1.95rem;
  padding: 0.35rem 0.65rem;
}

.nv-board-manage-btn:hover {
  background: var(--nv-surface-2);
}

.nv-board-write-btn {
  background: var(--nv-accent);
  border: 1px solid var(--nv-accent);
  color: var(--nv-on-accent);
  height: 2.2rem;
  justify-content: center;
  min-height: 2.2rem;
  min-width: 4.75rem;
  padding: 0 0.8rem;
}

.nv-board-write-btn:hover {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 12%, transparent), color-mix(in srgb, var(--nv-hover-tint) 12%, transparent));
}

.nv-board-subscribe-btn.btn-secondary:not(:disabled):hover {
  background: var(--nv-surface-2);
}

.nv-board-subscribe-btn.btn-primary:not(:disabled):hover {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 12%, transparent), color-mix(in srgb, var(--nv-hover-tint) 12%, transparent));
}

.nv-board-subscribe-btn:not(:disabled),
.nv-board-write-btn {
  cursor: pointer;
}

.nv-board-subscribe-btn:not(:disabled):active,
.nv-board-write-btn:active {
  background-image: linear-gradient(color-mix(in srgb, var(--nv-hover-tint) 20%, transparent), color-mix(in srgb, var(--nv-hover-tint) 20%, transparent));
}

.nv-board-subscribe-btn:focus-visible,
.nv-board-write-btn:focus-visible {
  box-shadow: 0 0 0 2px var(--nv-surface), 0 0 0 4px var(--nv-focus);
  outline: none;
}

.nv-board-subscribe-btn:disabled {
  cursor: not-allowed;
}

@media (max-width: 639px) {
  .nv-board-manage-btn,
  .nv-board-subscribe-btn,
  .nv-board-write-btn {
    min-height: 2.75rem;
  }

  .nv-board-panel {
    border-radius: var(--nv-radius-md);
  }

  .nv-board-icon,
  .nv-board-icon-fallback {
    border-radius: var(--nv-radius-md);
    height: 4.5rem;
    width: 4.5rem;
  }
}
</style>

<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import PostContentView from '@/components/board/PostContentView.vue'
import PostViewportEffect from '@/components/board/PostViewportEffect.vue'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseModal from '@/components/common/ui/BaseModal.vue'

defineProps<{
  isOpen: boolean
  boardLabel?: string
  postTitle: string
  tags: string[]
  content: string
  hideBoardLabel?: boolean
  hideTags?: boolean
}>()

const emit = defineEmits<{
  close: []
}>()

const { t } = useI18n()
</script>

<template>
  <BaseModal
    :is-open="isOpen"
    :title="t('board.writePost.preview.title')"
    layout="immersive"
    size="full"
    mobile-full
    body-class="min-h-0 overflow-y-auto sm:max-h-[calc(90dvh-10rem)]"
    @close="emit('close')"
  >
    <div class="space-y-4">
      <div>
        <p
          v-if="!hideBoardLabel"
          class="text-xs font-medium uppercase tracking-[0.18em] text-[var(--nv-muted)]"
        >
          {{ boardLabel }}
        </p>
        <h3 class="nv-page-title-typography mt-2 text-balance wrap-anywhere tracking-tight text-[var(--nv-ink)] [&:lang(ko)]:break-keep">
          {{ postTitle || t('board.writePost.preview.untitledPost') }}
        </h3>
      </div>
      <div v-if="!hideTags && tags.length" class="flex flex-wrap gap-2">
        <span
          v-for="tag in tags"
          :key="tag"
          class="rounded-full border border-[var(--nv-line)] px-3 py-1 text-xs text-[var(--nv-ink-soft)]"
        >
          #{{ tag }}
        </span>
      </div>
      <PostContentView
        class="nv-rich-content nv-post-prose prose prose-sm max-w-none sm:prose-base dark:prose-invert"
        :content="content"
        :sandbox-title="postTitle || t('board.writePost.preview.untitledPost')"
        :sandbox-min-height="420"
        sandbox-loading="eager"
      />
      <PostViewportEffect v-if="isOpen" :content="content" preview />
    </div>
    <template #footer>
      <BaseButton type="button" variant="secondary" size="sm" @click="emit('close')">
        {{ t('common.close') }}
      </BaseButton>
    </template>
  </BaseModal>
</template>

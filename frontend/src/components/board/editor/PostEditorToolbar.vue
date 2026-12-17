<script setup lang="ts">
import type { Editor } from '@tiptap/core'
import { isPostEditorFormattingDisabled } from '@/features/board/posts/editor/postEditorFormatting'
import { computed, ref } from 'vue'
import { useMobileViewport } from '@/composables/useMediaQuery'
import PostEditorTextTools from './PostEditorTextTools.vue'
import { codeLanguageLabel } from './postEditorOptions'
import {
  Code2,
  Ellipsis,
  Maximize2,
  Minimize2,
  ChevronUp,
  Image as ImageIcon,
  Link2,
  List as ListIcon,
  ListOrdered,
  SeparatorHorizontal,
  Smile,
  Table2,
  TextAlignCenter,
  TextAlignEnd,
  TextAlignJustify,
  TextAlignStart,
  Video as VideoIcon,
} from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import PostEditorImageUploadStatus from '@/components/board/editor/PostEditorImageUploadStatus.vue'
import PostEditorTableTools from '@/components/board/editor/PostEditorTableTools.vue'

const props = withDefaults(defineProps<{
  editor: Editor
  focused?: boolean
  isUploadingImage: boolean
  isReplacingImage?: boolean
  replacingImageName?: string
  hasImageUploadError: boolean
  currentUploadingImageName: string
  imageUploadQueueCount: number
  failedImageCount: number
  failedImageFiles: File[]
  fontSizes: string[]
  lineHeights: string[]
  codeBlockLanguages: readonly string[]
  currentFontSize: string
  currentLineHeight: string
  currentCodeBlockLanguage: string
  currentTextColor: string
  isDefaultColor: boolean
  isDark: boolean
  showSlashMenu: boolean
  showTablePopover: boolean
  showColorPanel: boolean
  activeTextAlign: 'left' | 'center' | 'right' | 'justify' | ''
  isRawHtmlBlockSelected?: boolean
}>(), {
  isRawHtmlBlockSelected: false,
  isReplacingImage: false,
  replacingImageName: '',
})

const emit = defineEmits<{
  (e: 'update:focused', focused: boolean): void
  (e: 'toggle-bold'): void
  (e: 'toggle-italic'): void
  (e: 'toggle-underline'): void
  (e: 'toggle-strike'): void
  (e: 'open-link', trigger: HTMLElement): void
  (e: 'upload-image'): void
  (e: 'open-video'): void
  (e: 'open-emoticon'): void
  (e: 'save-list-selection'): void
  (e: 'bullet-list'): void
  (e: 'ordered-list'): void
  (e: 'font-size', value: string): void
  (e: 'line-height', value: string): void
  (e: 'code-block-language', value: string): void
  (e: 'toggle-code-block'): void
  (e: 'exit-code-block'): void
  (e: 'toggle-color-panel', trigger: HTMLElement): void
  (e: 'align', value: 'left' | 'center' | 'right' | 'justify'): void
  (e: 'toggle-slash-menu', trigger: HTMLElement): void
  (e: 'open-table', trigger: HTMLElement): void
  (e: 'horizontal-rule'): void
  (e: 'retry-image-upload'): void
  (e: 'retry-failed-image-upload', file: File): void
  (e: 'cancel-image-upload'): void
  (e: 'cancel-image-replacement'): void
  (e: 'dismiss-image-upload-error'): void
  (e: 'dismiss-failed-image-upload', file: File): void
}>()

const { t } = useI18n()
const mobile = useMobileViewport()
const expanded = ref(false)
const showTools = computed(() => !mobile.value || expanded.value)
const focusLabel = computed(() => props.focused ? t('board.writePost.advanced.exitFocus') : t('board.writePost.advanced.focus'))
const formattingDisabled = computed(() => isPostEditorFormattingDisabled(props.editor, props.isRawHtmlBlockSelected))
// Inline images can carry links even though text formatting is unavailable for their node selection.
const linkDisabled = computed(() => !props.editor.isEditable || props.isRawHtmlBlockSelected
  || !props.editor.can().setMark('link'))
const languageOptions = computed(() => [...new Set([
  ...props.codeBlockLanguages.filter(Boolean), props.currentCodeBlockLanguage,
])].filter(Boolean))
</script>

<template>
  <div class="tiptap-toolbar flex flex-col gap-2 border-b border-[var(--nv-line)] bg-[var(--nv-surface-2)] p-2">
    <p v-if="isRawHtmlBlockSelected" class="tiptap-toolbar-context" role="status">
      {{ t('board.writePost.rawHtmlBlock.selectionHint') }}
    </p>
    <div v-if="mobile" class="tiptap-quick-tools" role="group" :aria-label="t('board.writePost.toolbar.formattingTools')">
      <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('bold') }" :title="t('board.writePost.toolbar.bold')" :aria-label="t('board.writePost.toolbar.bold')" :aria-pressed="editor.isActive('bold')" :disabled="formattingDisabled || !editor.can().toggleBold()" @mousedown.prevent @click="emit('toggle-bold')">
        <span class="font-bold">B</span>
      </button>
      <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('link') }" :title="t('board.writePost.toolbar.link')" :aria-label="t('board.writePost.toolbar.link')" :aria-pressed="editor.isActive('link')" :disabled="linkDisabled" @mousedown.prevent @click="emit('open-link', $event.currentTarget as HTMLElement)">
        <Link2 class="h-4 w-4" aria-hidden="true" />
      </button>
      <button type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.image')" :aria-label="t('board.writePost.toolbar.image')" :disabled="isUploadingImage" @mousedown.prevent @click="emit('upload-image')">
        <ImageIcon class="h-4 w-4" aria-hidden="true" />
      </button>
      <button type="button" class="tiptap-btn" :aria-label="focusLabel" :title="focusLabel" :aria-pressed="focused" @click="emit('update:focused', !focused)">
        <Minimize2 v-if="focused" :size="18" aria-hidden="true" />
        <Maximize2 v-else :size="18" aria-hidden="true" />
      </button>
      <button
        type="button"
        class="tiptap-btn tiptap-more"
        :class="{ active: expanded }"
        :aria-label="t('board.writePost.toolbar.more')"
        :aria-expanded="expanded"
        @mousedown.prevent
        @click="expanded = !expanded"
      >
        <ChevronUp v-if="expanded" :size="18" aria-hidden="true" />
        <Ellipsis v-else :size="18" aria-hidden="true" />
        <span>{{ t('board.writePost.toolbar.more') }}</span>
      </button>
    </div>
    <slot v-if="showTools" />
    <div v-if="showTools" class="tiptap-toolbar-row tiptap-toolbar-row--scrollable">
      <div class="tiptap-toolbar-group tiptap-toolbar-group--format">
        <PostEditorTextTools :editor="editor" :is-raw-html-block-selected="isRawHtmlBlockSelected" />
        <button v-if="!mobile" type="button" class="tiptap-btn" :class="{ active: editor.isActive('bold') }" :title="t('board.writePost.toolbar.bold')" :aria-label="t('board.writePost.toolbar.bold')" :aria-pressed="editor.isActive('bold')" :disabled="formattingDisabled || !editor.can().toggleBold()" @mousedown.prevent @click="emit('toggle-bold')">
          <span class="font-bold">B</span>
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('italic') }" :title="t('board.writePost.toolbar.italic')" :aria-label="t('board.writePost.toolbar.italic')" :aria-pressed="editor.isActive('italic')" :disabled="formattingDisabled || !editor.can().toggleItalic()" @mousedown.prevent @click="emit('toggle-italic')">
          <span class="italic">I</span>
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('underline') }" :title="t('board.writePost.toolbar.underline')" :aria-label="t('board.writePost.toolbar.underline')" :aria-pressed="editor.isActive('underline')" :disabled="formattingDisabled || !editor.can().toggleUnderline()" @mousedown.prevent @click="emit('toggle-underline')">
          <span class="underline">U</span>
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('strike') }" :title="t('board.writePost.toolbar.strikethrough')" :aria-label="t('board.writePost.toolbar.strikethrough')" :aria-pressed="editor.isActive('strike')" :disabled="formattingDisabled || !editor.can().toggleStrike()" @mousedown.prevent @click="emit('toggle-strike')">
          <span class="line-through">S</span>
        </button>
        <select data-ui-native="specialized" class="tiptap-select text-base sm:text-xs" :value="currentFontSize" :aria-label="t('board.writePost.fontSize')" :disabled="formattingDisabled || !editor.can().setMark('textStyle')" @change="emit('font-size', ($event.target as HTMLSelectElement).value)">
          <option value="">{{ t('board.writePost.fontSize') || 'Font size' }}</option>
          <option v-for="size in fontSizes" :key="size" :value="size">{{ size }}</option>
        </select>
        <select data-ui-native="specialized" class="tiptap-select text-base sm:text-xs" :value="currentLineHeight" :aria-label="t('board.writePost.lineHeight')" :disabled="formattingDisabled || !editor.can().setMark('textStyle')" @change="emit('line-height', ($event.target as HTMLSelectElement).value)">
          <option value="">{{ t('board.writePost.lineHeight') || 'Line height' }}</option>
          <option v-for="height in lineHeights" :key="height" :value="height">{{ height }}</option>
        </select>
        <button type="button" class="tiptap-btn tiptap-color-trigger" :title="t('board.writePost.toolbar.textColor')" :aria-label="t('board.writePost.toolbar.textColor')" aria-haspopup="dialog" :aria-expanded="showColorPanel" aria-controls="editor-color-dialog" :disabled="formattingDisabled || !editor.can().setMark('textStyle')" @mousedown.prevent @click="emit('toggle-color-panel', $event.currentTarget as HTMLElement)">
          <span class="tiptap-color-indicator">
            A
            <span class="tiptap-color-bar" :style="{ backgroundColor: isDefaultColor ? (isDark ? 'var(--nv-editor-default-dark)' : 'var(--nv-editor-default-light)') : currentTextColor }" />
          </span>
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: activeTextAlign === 'left' }" :title="t('board.writePost.alignLeft')" :aria-label="t('board.writePost.alignLeft')" :disabled="formattingDisabled || !editor.can().setTextAlign('left')" @mousedown.prevent @click="emit('align', 'left')">
          <TextAlignStart :size="16" />
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: activeTextAlign === 'center' }" :title="t('board.writePost.alignCenter')" :aria-label="t('board.writePost.alignCenter')" :disabled="formattingDisabled || !editor.can().setTextAlign('center')" @mousedown.prevent @click="emit('align', 'center')">
          <TextAlignCenter :size="16" />
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: activeTextAlign === 'right' }" :title="t('board.writePost.alignRight')" :aria-label="t('board.writePost.alignRight')" :disabled="formattingDisabled || !editor.can().setTextAlign('right')" @mousedown.prevent @click="emit('align', 'right')">
          <TextAlignEnd :size="16" />
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: activeTextAlign === 'justify' }" :title="t('board.writePost.alignJustify')" :aria-label="t('board.writePost.alignJustify')" :disabled="formattingDisabled || !editor.can().setTextAlign('justify')" @mousedown.prevent @click="emit('align', 'justify')">
          <TextAlignJustify :size="16" />
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('bulletList') }" :title="t('board.writePost.toolbar.bulletList')" :aria-label="t('board.writePost.toolbar.bulletList')" :aria-pressed="editor.isActive('bulletList')" :disabled="!editor.isEditable || isRawHtmlBlockSelected || !editor.can().toggleBulletList()" @mousedown.prevent="emit('save-list-selection')" @click="emit('bullet-list')">
          <ListIcon class="h-4 w-4" aria-hidden="true" />
        </button>
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('orderedList') }" :title="t('board.writePost.toolbar.orderedList')" :aria-label="t('board.writePost.toolbar.orderedList')" :aria-pressed="editor.isActive('orderedList')" :disabled="!editor.isEditable || isRawHtmlBlockSelected || !editor.can().toggleOrderedList()" @mousedown.prevent="emit('save-list-selection')" @click="emit('ordered-list')">
          <ListOrdered class="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    </div>

    <div v-if="showTools" class="tiptap-toolbar-row tiptap-toolbar-row--secondary tiptap-toolbar-row--scrollable">
      <div class="tiptap-toolbar-group">
        <button v-if="!mobile" type="button" class="tiptap-btn" :class="{ active: editor.isActive('link') }" :title="t('board.writePost.toolbar.link')" :aria-label="t('board.writePost.toolbar.link')" :aria-pressed="editor.isActive('link')" :disabled="linkDisabled" @mousedown.prevent @click="emit('open-link', $event.currentTarget as HTMLElement)">
          <Link2 class="h-4 w-4" aria-hidden="true" />
        </button>
        <button v-if="!mobile" type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.image')" :aria-label="t('board.writePost.toolbar.image')" :disabled="isUploadingImage" @mousedown.prevent @click="emit('upload-image')">
          <ImageIcon class="h-4 w-4" aria-hidden="true" />
        </button>
        <button type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.video')" :aria-label="t('board.writePost.toolbar.video')" @mousedown.prevent @click="emit('open-video')">
          <VideoIcon class="h-4 w-4" aria-hidden="true" />
        </button>
        <button type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.emoticon')" :aria-label="t('board.writePost.toolbar.emoticon')" @mousedown.prevent @click="emit('open-emoticon')">
          <Smile class="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      <div class="tiptap-toolbar-group">
        <button type="button" class="tiptap-btn" :class="{ active: editor.isActive('codeBlock') }" :title="t('board.writePost.toolbar.codeBlock')" :aria-label="t('board.writePost.toolbar.codeBlock')" :aria-pressed="editor.isActive('codeBlock')" @mousedown.prevent @click="emit('toggle-code-block')">
          <Code2 :size="16" aria-hidden="true" />
        </button>
        <select
          v-if="editor.isActive('codeBlock')"
          data-ui-native="specialized"
          class="tiptap-select text-base sm:text-xs"
          :value="currentCodeBlockLanguage"
          :aria-label="t('board.writePost.codeBlock.language')"
          @change="emit('code-block-language', ($event.target as HTMLSelectElement).value)"
        >
          <option value="">{{ t('board.writePost.codeBlock.auto') }}</option>
          <option v-for="language in languageOptions" :key="language" :value="language">
            {{ ['text', 'plaintext'].includes(language.toLowerCase()) ? t('board.writePost.codeBlock.plainText') : codeLanguageLabel(language) }}
          </option>
        </select>
        <button v-if="editor.isActive('codeBlock')" type="button" class="tiptap-btn tiptap-btn-pill" @mousedown.prevent @click="emit('exit-code-block')">
          {{ t('board.writePost.codeBlock.exit') }}
        </button>
        <button type="button" class="tiptap-btn tiptap-btn-pill" :title="t('board.writePost.toolbar.slashMenu')" aria-haspopup="dialog" :aria-expanded="showSlashMenu" aria-controls="editor-slash-dialog" @mousedown.prevent @click="emit('toggle-slash-menu', $event.currentTarget as HTMLElement)">
          {{ t('board.writePost.toolbar.insertBlock') }}
        </button>
        <button type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.tableDialog')" :aria-label="t('board.writePost.toolbar.tableDialog')" aria-haspopup="dialog" :aria-expanded="showTablePopover" aria-controls="editor-table-dialog" @mousedown.prevent @click="emit('open-table', $event.currentTarget as HTMLElement)">
          <Table2 :size="16" aria-hidden="true" />
        </button>
        <button type="button" class="tiptap-btn" :title="t('board.writePost.toolbar.divider')" :aria-label="t('board.writePost.toolbar.divider')" @mousedown.prevent @click="emit('horizontal-rule')">
          <SeparatorHorizontal :size="16" aria-hidden="true" />
        </button>
      </div>
    </div>

    <PostEditorTableTools :editor="editor" />

    <PostEditorImageUploadStatus
      :is-uploading-image="isUploadingImage"
      :is-replacing-image="isReplacingImage"
      :replacing-image-name="replacingImageName"
      :has-image-upload-error="hasImageUploadError"
      :current-uploading-image-name="currentUploadingImageName"
      :image-upload-queue-count="imageUploadQueueCount"
      :failed-image-count="failedImageCount"
      :failed-image-files="failedImageFiles"
      @retry-image-upload="emit('retry-image-upload')"
      @retry-failed-image-upload="(file) => emit('retry-failed-image-upload', file)"
      @cancel-image-upload="emit('cancel-image-upload')"
      @cancel-image-replacement="emit('cancel-image-replacement')"
      @dismiss-image-upload-error="emit('dismiss-image-upload-error')"
      @dismiss-failed-image-upload="(file) => emit('dismiss-failed-image-upload', file)"
    />
  </div>
</template>

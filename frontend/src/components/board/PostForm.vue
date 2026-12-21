<script setup lang="ts">
import { computed, nextTick, ref, watch, type ComponentPublicInstance } from 'vue'
import { usePostComposerDraft } from '@/features/board/posts/form/usePostComposerDraft'
import { usePostComposerEffects, type ComposerEditor } from '@/features/board/posts/form/usePostComposerEffects'
import { usePostComposerSubmit, type PostFormSubmitResult } from '@/features/board/posts/form/usePostComposerSubmit'
import { usePostEditorViewMode } from '@/features/board/posts/form/usePostEditorViewMode'
import { usePostFormEditHydration } from '@/features/board/posts/form/usePostFormEditHydration'
import { usePostFormCategoryOptions } from '@/features/board/posts/form/usePostFormCategoryOptions'
import { usePostFormResource } from '@/features/board/posts/form/usePostFormResource'
import { usePostSeriesOptions } from '@/features/board/posts/form/usePostSeriesOptions'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/stores/auth'
import type { SegmentedControlOption } from '@/components/common/ui/BaseSegmentedControl.vue'
import BaseButton from '@/components/common/ui/BaseButton.vue'
import BaseSpinner from '@/components/common/ui/BaseSpinner.vue'
import { useToastStore } from '@/stores/toast'
import PostFormHeader from '@/components/board/PostFormHeader.vue'
import PostFormMainSection from '@/components/board/PostFormMainSection.vue'
import PostFormMetadataPanel from '@/components/board/PostFormMetadataPanel.vue'
import PostFormSidePanel from '@/components/board/PostFormSidePanel.vue'
import PostPreviewModal from '@/components/board/PostPreviewModal.vue'
import { getMotionAwareScrollBehavior } from '@/utils/motion'
import { requiresPreservedPostHtml } from '@/utils/postHtmlSandbox'
import { usePostComposerState } from '@/features/board/posts/form/usePostComposerState'
import { usePostComposerUploadOwnership } from '@/features/board/posts/form/usePostComposerUploadOwnership'
import { useFieldValidation } from '@/composables/useFieldValidation'
import { usePwaReloadBlocker } from '@/pwaReloadGuard'
import ErrorState from '@/components/common/ui/ErrorState.vue'
import { toDateTimeLocalInputValue } from '@/utils/date'
import {
  POST_POLL_MAX_OPTIONS,
  POST_POLL_MIN_OPTIONS,
  POST_POLL_OPTION_MAX_LENGTH,
  POST_POLL_QUESTION_MAX_LENGTH,
  POST_TITLE_MAX_LENGTH,
  POST_CONTENT_MAX_LENGTH,
  POST_TAG_MAX_COUNT,
  POST_TAG_MAX_LENGTH,
  POST_FILE_MAX_COUNT,
  type PostFormContentValidationError,
  validatePostDraftContent,
  validatePostDraftPollContract,
  validatePostFormContent,
  type PostFormPollValidationError,
  validatePostFormPoll,
} from '@/utils/postForm'

const props = defineProps<{
  mode: 'create' | 'edit'
  boardUrl?: string
  postId?: string | number
  scheduledPostId?: string | number
  initialDraftId?: string | number | null
  onSubmitted?: (result: PostFormSubmitResult) => void
  redirectOnCreate?: string
  goBackOnCreate?: boolean
  createTitleOverride?: string
  createSuccessToastMessage?: string
  hideCategory?: boolean
  hideTags?: boolean
  hideNotice?: boolean
  hideSpoiler?: boolean
  hideSecret?: boolean
  skipBoardLookup?: boolean
  hideBoardLabel?: boolean
  hidePreview?: boolean
}>()

const emit = defineEmits<{
  cancel: []
}>()

const { t } = useI18n()
const authStore = useAuthStore()
const toastStore = useToastStore()
const scheduledAt = ref('')
const savedScheduledAt = ref('')
const isImageUploadPending = ref(false)

const boardUrl = computed(() => props.boardUrl ?? '')
const postId = computed(() => props.postId ?? '')
const scheduledPostId = computed(() => props.scheduledPostId ?? '')
const preferredDraftId = computed(() => {
  const candidate = props.initialDraftId
  if (candidate == null || candidate === '') return null
  if (typeof candidate === 'string' && !/^[1-9]\d*$/.test(candidate)) return null
  const numericDraftId = Number(candidate)
  return Number.isSafeInteger(numericDraftId) && numericDraftId > 0 ? numericDraftId : null
})
const routeFormIdentity = computed(() => [
  props.mode,
  boardUrl.value || 'unknown',
  scheduledPostId.value ? `scheduled-${scheduledPostId.value}` : (postId.value || 'new'),
  preferredDraftId.value ?? 'default-draft',
].join(':'))
const formIdentity = computed(() => [
  authStore.sessionGeneration,
  authStore.user?.userId ?? 'hydrating',
  routeFormIdentity.value,
].join(':'))

const {
  board,
  categories,
  post,
  scheduledPost,
  isLoading,
  isResourceReady,
  retryResources,
  isSubmitting,
  showNotice,
  canShowNsfw,
  createPost,
  createScheduledPost,
  updateScheduledPost,
  updatePost,
} = usePostFormResource({
  mode: () => props.mode,
  boardUrl,
  postId,
  scheduledPostId,
  skipBoardLookup: () => props.skipBoardLookup,
  hideNotice: () => props.hideNotice,
})

const pageTitle = computed(() =>
  scheduledPostId.value
    ? t('board.writePost.editScheduledTitle')
    : props.mode === 'create'
    ? (props.createTitleOverride || t('board.writePost.createTitle'))
    : t('board.writePost.editTitle'),
)
const boardLabel = computed(() => board.value?.boardName || boardUrl.value)

const submitLabel = computed(() =>
  scheduledPostId.value
    ? (isSubmitting.value ? t('board.writePost.updating') : t('board.writePost.updateSchedule'))
    : scheduledAt.value
    ? (isSubmitting.value ? t('board.writePost.scheduling') : t('board.writePost.actions.schedule'))
    :
  isSubmitting.value
    ? (props.mode === 'create' ? t('board.writePost.submitting') : t('board.writePost.updating'))
    : (props.mode === 'create' ? t('common.submit') : t('board.writePost.update')),
)

function pollValidationMessage(error: PostFormPollValidationError) {
  const params = {
    questionMax: POST_POLL_QUESTION_MAX_LENGTH,
    optionMax: POST_POLL_OPTION_MAX_LENGTH,
    min: POST_POLL_MIN_OPTIONS,
    max: POST_POLL_MAX_OPTIONS,
  }

  switch (error) {
    case 'questionRequired': return t('board.writePost.poll.validation.questionRequired', params)
    case 'questionTooLong': return t('board.writePost.poll.validation.questionTooLong', params)
    case 'optionRequired': return t('board.writePost.poll.validation.optionRequired', params)
    case 'optionCount': return t('board.writePost.poll.validation.optionCount', params)
    case 'optionTooLong': return t('board.writePost.poll.validation.optionTooLong', params)
    case 'closesAtFuture': return t('board.writePost.poll.validation.closesAtFuture', params)
    case 'closesAtAfterSchedule': return t('board.writePost.poll.validation.closesAtAfterSchedule', params)
  }
}

const {
  form,
  isDirty,
  markCurrentSnapshotSaved,
  applyDraftSnapshot,
  buildPayload,
  openPollEditor,
  trackUploadedFile,
  resetFormState,
} = usePostComposerState({
  mode: () => props.mode,
  hideCategory: () => props.hideCategory,
  hideTags: () => props.hideTags,
  hideSpoiler: () => props.hideSpoiler,
  hideSecret: () => props.hideSecret,
  showNotice,
  canShowNsfw,
  includePoll: () => props.mode === 'create' || Boolean(scheduledPostId.value),
})

const scheduledNsfwBlocked = computed(() =>
  Boolean(scheduledPostId.value) && form.value.isNsfw && !board.value?.allowNsfw,
)

const {
  seriesOptions,
  newSeriesTitle,
  isCreatingSeries,
  isPostSeriesError,
  loadPostSeries,
  createSeries: handleCreateSeries,
  cancelCreateSeriesRequest,
  resetSeriesInput,
} = usePostSeriesOptions({
  form,
  formIdentity,
})

const hasUnsavedChanges = computed(() => (
  isDirty.value || (Boolean(scheduledPostId.value) && scheduledAt.value !== savedScheduledAt.value)
))

function markCurrentComposerSaved() {
  markCurrentSnapshotSaved()
  savedScheduledAt.value = scheduledAt.value
}

const durableDraftFileIds = ref<number[]>([])
const {
  ownedUploadedFileIds,
  recordUploadedFile,
  adoptUploadedFiles: adoptUploadedFileOwnership,
  releaseUploadedFiles: releaseUploadedFileOwnership,
} = usePostComposerUploadOwnership({
  identity: formIdentity,
  durableDraftFileIds,
})

function handleEditorFileUploaded(fileId: number) {
  trackUploadedFile(fileId)
  recordUploadedFile(fileId)
}

function contentValidationMessage(error: PostFormContentValidationError) {
  const params = {
    titleMax: POST_TITLE_MAX_LENGTH,
    contentMax: POST_CONTENT_MAX_LENGTH,
    tagMax: POST_TAG_MAX_COUNT,
    tagLengthMax: POST_TAG_MAX_LENGTH,
    fileMax: POST_FILE_MAX_COUNT,
  }
  switch (error) {
    case 'titleRequired': return t('board.writePost.contentValidation.titleRequired', params)
    case 'titleTooLong': return t('board.writePost.contentValidation.titleTooLong', params)
    case 'titleContainsHtml': return t('board.writePost.contentValidation.titleContainsHtml', params)
    case 'contentTooLong': return t('board.writePost.contentValidation.contentTooLong', params)
    case 'tooManyTags': return t('board.writePost.contentValidation.tooManyTags', params)
    case 'tagRequired': return t('board.writePost.contentValidation.tagRequired', params)
    case 'tagTooLong': return t('board.writePost.contentValidation.tagTooLong', params)
    case 'tooManyFiles': return t('board.writePost.contentValidation.tooManyFiles', params)
  }
}

const postValidation = useFieldValidation<'title'>({
  validators: {
    title: (values) => {
      const error = validatePostFormContent({
        title: String(values.title ?? '').trim(), content: '', tags: [], fileIds: [],
      })
      return error ? contentValidationMessage(error) : ''
    },
  },
  fieldIds: { title: 'title' },
})
const postRequiredValues = computed(() => ({ title: form.value.title }))
const submittedContentError = ref<PostFormContentValidationError | null>(null)
const submittedContentMessage = computed(() => submittedContentError.value
  ? contentValidationMessage(submittedContentError.value)
  : '')
const getPostContentError = () => {
  const payload = buildPayload('content')
  return validatePostFormContent({
    title: payload.title,
    content: payload.contents,
    tags: payload.tags,
    fileIds: payload.fileIds,
  })
}
watch(() => form.value.title, () => {
  if (postValidation.touched.title || postValidation.submitted.value) {
    postValidation.validateField('title', postRequiredValues.value)
  }
})
watch(form, () => {
  if (submittedContentError.value) submittedContentError.value = getPostContentError()
}, { deep: true })

async function focusContentError() {
  const identity = formIdentity.value
  await nextTick()
  if (identity !== formIdentity.value || !submittedContentError.value) return
  const errorElement = composePageRef.value?.querySelector<HTMLElement>('#post-content-validation-error')
  errorElement?.focus()
  errorElement?.scrollIntoView({ block: 'center', behavior: getMotionAwareScrollBehavior() })
}
const draftContentIsValid = () => {
  if (!isResourceReady.value || isLoading.value || isImageUploadPending.value) return false
  const payload = buildPayload('draft')
  return validatePostDraftContent({
    title: payload.title,
    content: payload.contents,
    tags: payload.tags,
    fileIds: payload.fileIds,
  }) == null
    && validatePostDraftPollContract(payload.poll) == null
}

const {
  filteredCategories,
  firstCategoryId,
  isCategorySelectable,
} = usePostFormCategoryOptions({
  categories,
  board,
  post,
  selectedCategoryId: computed({
    get: () => form.value.categoryId,
    set: (categoryId) => {
      form.value.categoryId = categoryId
    },
  }),
  userRole: computed(() => authStore.user?.role),
})

const previewContent = computed(() => form.value.content || `<p>${t('board.writePost.preview.emptyContent')}</p>`)
const leaveConfirmMessage = computed(() => t('board.writePost.leaveConfirm'))
const editorViewOptions = computed<SegmentedControlOption[]>(() => [
  { value: 'visual', label: t('board.writePost.visualMode') },
  { value: 'html', label: t('board.writePost.viewHtmlSource') },
])

function getLeaveState() {
  return {
    dirty: hasUnsavedChanges.value,
    submitting: isSubmissionLocked.value,
    message: leaveConfirmMessage.value,
  }
}

function onBeforeUnload(event: BeforeUnloadEvent) {
  const leaveState = getLeaveState()
  if (!leaveState.dirty && !leaveState.submitting) return
  event.preventDefault()
  event.returnValue = leaveState.message
  return leaveState.message
}

function resetFormIdentityState() {
  resetEditHydrationState()
  resetFormState()
  postValidation.clearValidation()
  submittedContentError.value = null
  resetSeriesInput()
  scheduledAt.value = ''
  savedScheduledAt.value = ''
  hasHydratedScheduledPost.value = false
}

watch(
  formIdentity,
  (current, previous) => {
    if (previous === undefined) return
    cancelCreateSeriesRequest()
    resetFormIdentityState()
    void nextTick(() => {
      if (formIdentity.value === current) hydrateScheduledPost(scheduledPost.value)
    })
  },
)

const { resetEditHydrationState } = usePostFormEditHydration({
  mode: () => props.mode,
  post,
  postId,
  applyDraftSnapshot,
  markCurrentSnapshotSaved: markCurrentComposerSaved,
})

const hasHydratedScheduledPost = ref(false)
watch(scheduledPostId, () => {
  hasHydratedScheduledPost.value = false
}, { flush: 'sync' })
function hydrateScheduledPost(value: typeof scheduledPost.value) {
  if (!scheduledPostId.value || !value || hasHydratedScheduledPost.value) return
  if (String(value.scheduledPostId) !== String(scheduledPostId.value)) return
  if (value.userId != null && value.userId !== authStore.user?.userId) return
  if (value.boardUrl !== boardUrl.value) return
  hasHydratedScheduledPost.value = true
  applyDraftSnapshot({
    title: value.title,
    contents: value.contents,
    categoryId: value.categoryId,
    tags: value.tags ?? [],
    isNsfw: value.isNsfw,
    isSpoiler: value.isSpoiler,
    isNotice: value.isNotice,
    isSecret: value.isSecret,
    seriesId: value.seriesId,
    poll: value.poll ?? null,
    fileIds: value.fileIds ?? [],
  })
  // offset이 붙은 값을 그대로 넣으면 datetime-local 입력이 빈칸이 된다.
  scheduledAt.value = toDateTimeLocalInputValue(value.scheduledAt)
  markCurrentComposerSaved()
}
watch(scheduledPost, hydrateScheduledPost, { immediate: true })

const {
  draftEnabled,
  draftPresentation,
  draftId,
  draftConflict,
  draftProtected,
  draftDeleted,
  isSavingDraft,
  saveDraftNow,
  executeDraftAction,
  cleanupPublishedDraft,
  clearScheduledDraftRecovery,
  flushLatestLocalSnapshot,
} = usePostComposerDraft({
  isAuthenticated: computed(() => Boolean(authStore.isAuthenticated) && !scheduledPostId.value),
  userId: computed(() => authStore.user?.userId),
  sessionGeneration: computed(() => authStore.sessionGeneration),
  identity: formIdentity,
  mode: () => props.mode,
  boardUrl,
  postId,
  preferredDraftId,
  isLoading: computed(() => isLoading.value || !isResourceReady.value),
  selectedCategoryId: computed({
    get: () => form.value.categoryId,
    set: (categoryId) => {
      form.value.categoryId = categoryId
    },
  }),
  firstCategoryId,
  isCategorySelectable,
  buildPayload,
  applyDraft: applyDraftSnapshot,
  markCurrentSnapshotSaved,
  ownedUploadedFileIds,
  durableDraftFileIds,
  adoptUploadedFileOwnership,
  releaseUploadedFileOwnership,
  t,
  addToast: toastStore.addToast,
  validateBeforeSave: draftContentIsValid,
})

const effectiveDraftId = computed(() => (
  scheduledPostId.value ? (scheduledPost.value?.draftId ?? null) : draftId.value
))

usePwaReloadBlocker(hasUnsavedChanges)
usePwaReloadBlocker(
  computed(() => isSubmitting.value || isSavingDraft.value),
  { retainWhileBlockedOnDispose: true },
)

const { handleSubmit, isSubmissionLocked } = usePostComposerSubmit({
  identity: formIdentity,
  mode: () => props.mode,
  boardUrl,
  postId,
  scheduledPostId,
  board,
  form,
  hideCategory: () => props.hideCategory,
  draftEnabled,
  draftBlockReason: computed(() => {
    if (draftDeleted.value) return 'deleted' as const
    if (draftConflict.value) return 'conflict' as const
    if (draftProtected.value) return 'protected' as const
    return null
  }),
  draftId: effectiveDraftId,
  saveDraftNow,
  buildPayload,
  markCurrentSnapshotSaved: markCurrentComposerSaved,
  cleanupPublishedDraft,
  clearScheduledDraftRecovery,
  releaseUploadedFileOwnership,
  createPost,
  createScheduledPost,
  updateScheduledPost,
  updatePost,
  onSubmitted: () => props.onSubmitted,
  createSuccessToastMessage: () => props.createSuccessToastMessage,
  scheduledAt,
  t,
  addToast: toastStore.addToast,
  validateBeforeSubmit: () => {
    if (!isResourceReady.value || isLoading.value || scheduledNsfwBlocked.value) return false
    if (isImageUploadPending.value) {
      toastStore.addToast(t('board.writePost.upload.uploading'), 'info')
      return false
    }

    const valid = postValidation.validateAll(postRequiredValues.value)
    if (!valid) {
      submittedContentError.value = null
      return false
    }

    submittedContentError.value = getPostContentError()
    if (submittedContentError.value) {
      void focusContentError()
      return false
    }

    if (props.mode === 'create' || scheduledPostId.value) {
      const pollError = validatePostFormPoll(form.value.poll, Date.now(), scheduledAt.value)
      if (pollError) {
        toastStore.addToast(pollValidationMessage(pollError), 'error')
        return false
      }
    }

    return true
  },
})

const effectiveDraftPresentation = computed(() => ({
  ...draftPresentation.value,
  actions: draftPresentation.value.actions.map((action) => ({
    ...action,
    disabled: action.disabled || !isResourceReady.value || isLoading.value || isSubmitting.value || isSubmissionLocked.value || isImageUploadPending.value,
  })),
}))
function handleCancel() {
  if (isSubmitting.value || isSubmissionLocked.value) return
  emit('cancel')
}

const {
  editorViewMode,
  handleEditorViewModeChange,
} = usePostEditorViewMode(computed({
  get: () => form.value.content,
  set: (content) => {
    form.value.content = content
  },
}))

watch(
  () => form.value.content,
  (content) => {
    if (editorViewMode.value === 'visual' && requiresPreservedPostHtml(content)) {
      handleEditorViewModeChange('visual')
    }
  },
  { flush: 'sync', immediate: true },
)

const {
  tiptapEditorRef,
  editorWrapperRef,
  composePageRef,
  videoPopoverRef,
  showPreview,
  showEmoticonPicker,
  showVideoPopover,
  isVideoPopoverTopDialog,
  videoUrl,
  videoPopoverStyle,
  openVideoPopover,
  closeVideoPopover,
  insertVideoFromPopover,
  handleEmoticonSelect,
  handleFocusIn,
  handleFocusOut,
} = usePostComposerEffects({
  t,
  addToast: toastStore.addToast,
  handleSubmit,
  handleSaveDraft: () => executeDraftAction('save'),
  handleCancel,
  onBeforeUnload,
})

function assignTiptapEditor(value: Element | ComponentPublicInstance | null) {
  tiptapEditorRef.value = value as ComposerEditor | null
}

function assignEditorWrapper(value: Element | ComponentPublicInstance | null) {
  editorWrapperRef.value = value instanceof HTMLElement ? value : null
}

function assignVideoPopover(value: Element | ComponentPublicInstance | null) {
  videoPopoverRef.value = value instanceof HTMLElement ? value : null
}

defineExpose({
  getLeaveState,
  flushDraft: flushLatestLocalSnapshot,
})
</script>

<template>
  <div class="w-full max-w-full overflow-x-clip">
    <div
      ref="composePageRef"
      class="nv-compose-page"
      @focusin="handleFocusIn"
      @focusout="handleFocusOut"
    >
      <PostFormHeader
        :page-title="pageTitle"
        :board-label="boardLabel"
        :hide-board-label="props.hideBoardLabel"
        :hide-preview="props.hidePreview"
        :is-submitting="isSubmitting || isSubmissionLocked"
        :submit-label="submitLabel"
        :submit-disabled="!isResourceReady || isLoading || isImageUploadPending || scheduledNsfwBlocked"
        @cancel="handleCancel"
        @preview="showPreview = true"
        @submit="handleSubmit"
      />

      <div v-if="isLoading" class="py-10 text-center">
        <BaseSpinner size="lg" />
      </div>

      <ErrorState
        v-else-if="!isResourceReady"
        title-tag="h2"
        :message="t('common.messages.loadFailed')"
        show-retry
        @retry="retryResources"
      />

      <ErrorState
        v-else-if="isPostSeriesError"
        class="!max-w-none !py-4"
        title-tag="h2"
        :message="t('common.messages.loadFailed')"
        show-retry
        @retry="loadPostSeries"
      />

      <div
        v-if="isResourceReady && !isLoading && scheduledNsfwBlocked"
        role="alert"
        class="nv-status-warning flex flex-wrap items-center justify-between gap-2 rounded-lg border px-3 py-2 text-sm"
      >
        <span class="min-w-0 flex-auto">{{ t('board.writePost.scheduleNsfwBlocked') }}</span>
        <BaseButton
          type="button"
          size="sm"
          variant="secondary"
          :disabled="isSubmitting || isSubmissionLocked"
          @click="form.isNsfw = false"
        >
          {{ t('board.writePost.clearSensitiveMark') }}
        </BaseButton>
      </div>

      <form
        v-if="!isLoading && isResourceReady"
        class="grid grid-cols-1 gap-3 lg:grid-cols-[minmax(0,1fr)_18.5rem] lg:grid-rows-[auto_1fr] lg:gap-4"
        @submit.prevent="handleSubmit"
      >
        <fieldset
          class="contents"
          :disabled="isSubmitting || isSubmissionLocked"
          :inert="isSubmitting || isSubmissionLocked"
          :aria-busy="isSubmitting || isSubmissionLocked"
        >
          <PostFormMetadataPanel
            :key="formIdentity"
            v-model:category-id="form.categoryId"
            v-model:series-id="form.seriesId"
            v-model:new-series-title="newSeriesTitle"
            v-model:is-notice="form.isNotice"
            v-model:is-spoiler="form.isSpoiler"
            v-model:is-secret="form.isSecret"
            class="lg:col-start-2 lg:row-start-1"
            :categories="filteredCategories"
            :series-options="seriesOptions"
            :is-creating-series="isCreatingSeries"
            :show-notice="showNotice"
            :hide-category="props.hideCategory"
            :hide-spoiler="props.hideSpoiler"
            :hide-secret="props.hideSecret"
            @create-series="handleCreateSeries"
          />

          <PostFormMainSection
            class="lg:col-start-1 lg:row-span-2 lg:row-start-1"
            :title="form.title"
            :title-max-length="POST_TITLE_MAX_LENGTH"
            :content="form.content"
            :title-error="postValidation.visibleError('title')"
            :content-error="submittedContentMessage"
            :poll="form.poll"
            :poll-read-only="props.mode === 'edit' && !scheduledPostId"
            :editor-view-mode="editorViewMode"
            :editor-view-options="editorViewOptions"
            :upload-owner-identity="formIdentity"
            :show-video-popover="showVideoPopover"
            :is-video-popover-top-dialog="isVideoPopoverTopDialog"
            :show-emoticon-picker="showEmoticonPicker"
            :video-url="videoUrl"
            :video-popover-style="videoPopoverStyle"
            :assign-tiptap-editor="assignTiptapEditor"
            :assign-editor-wrapper="assignEditorWrapper"
            :assign-video-popover="assignVideoPopover"
            @update:title="form.title = $event"
            @update:content="form.content = $event"
            @blur-title="postValidation.touchField('title', postRequiredValues)"
            @update:poll="form.poll = $event"
            @update:editor-view-mode="handleEditorViewModeChange"
            @update:show-emoticon-picker="showEmoticonPicker = $event"
            @update:video-url="videoUrl = $event"
            @open-video="openVideoPopover"
            @close-video="closeVideoPopover"
            @insert-video="insertVideoFromPopover"
            @select-emoticon="handleEmoticonSelect"
            @file-uploaded="handleEditorFileUploaded"
            @upload-pending="isImageUploadPending = $event"
            @open-poll="openPollEditor"
          />

          <PostFormSidePanel
            v-model:tags="form.tags"
            class="lg:col-start-2 lg:row-start-2"
            :hide-tags="props.hideTags"
            :draft-presentation="effectiveDraftPresentation"
            :scheduled-at="scheduledAt"
            :show-scheduler="props.mode === 'create' || Boolean(scheduledPostId)"
            @draft-action="executeDraftAction"
            @update:scheduled-at="scheduledAt = $event"
          />
        </fieldset>
      </form>
    </div>

    <PostPreviewModal
      v-if="!props.hidePreview"
      :is-open="showPreview"
      :board-label="board?.boardName || boardUrl"
      :post-title="form.title"
      :tags="form.tags"
      :content="previewContent"
      :hide-board-label="props.hideBoardLabel"
      :hide-tags="props.hideTags"
      @close="showPreview = false"
    />
  </div>
</template>

<style scoped>
.nv-compose-page {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}

.nv-compose-page .text-xs.text-\[var\(--nv-muted\)\] > span.mx-2 {
  /* typography-guard-allow: hides the source separator before replacing it with a slash */
  font-size: 0;
}

.nv-compose-page .text-xs.text-\[var\(--nv-muted\)\] > span.mx-2::before {
  content: '/';
  font-size: var(--text-xs);
}

</style>



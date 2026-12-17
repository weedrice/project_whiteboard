import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'
import { flushPromises } from '@vue/test-utils'
import { Storage } from '@/utils/storage'
import { encodeSandboxedPostHtml, expandSandboxedPostHtml } from '@/utils/postHtmlSandbox'
import { loadStoredDraftSnapshot } from '@/features/board/posts/draft/postDraftLifecycle'
import {
  findButtonByText,
  getLastCreatePostVariables,
  getLastUpdatePostVariables,
  mockAddToast,
  mockPostFormAuthStore,
  mockSaveDraftMutateAsync,
  mountPostForm,
  postRef,
  resetPostFormTestState,
  routeState,
  setBoardCategories,
  unmountPostFormWrappers,
} from './PostFormTestHarness'

describe('PostForm draft behavior', () => {
  afterEach(() => {
    unmountPostFormWrappers()
    vi.useRealTimers()
  })

  beforeEach(() => {
    // Keep recovery fixtures inside the 90-day retention window without faking async timers.
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-10-15T00:00:00.000Z'))
    resetPostFormTestState()
  })

  it('saves a draft from the header action when drafts are enabled', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create')

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue('Draft body')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalled()
    expect(mockAddToast).toHaveBeenCalledWith('board.writePost.draftStatus.saved', 'success')
  })

  it('preserves an existing sensitive content mark when saving an edit draft without showing the option', async () => {
    mockPostFormAuthStore({ isAuthenticated: true })
    postRef.value = { postId: 1, title: 'Initial title', contents: '<p>Body</p>', isNsfw: true }
    const wrapper = mountPostForm('edit')
    await flushPromises()

    await wrapper.get('#title').setValue('Edited title')
    await wrapper.get('.nv-compose-settings-toggle').trigger('click')
    expect(wrapper.find('#nsfw').exists()).toBe(false)
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()
    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({
      originalPostId: 1, title: 'Edited title', isNsfw: true,
    }))
  })

  it.each([false, true])('preserves original attachments through edit submission (reset=%s)', async (resetReferences) => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const originalContents = '<p>Before body</p><img src="/api/v1/files/55"><a href="/api/v1/files/56">Attachment</a>'
    routeState.params.postId = '77'
    postRef.value = {
      postId: 77,
      title: 'Before title',
      contents: originalContents,
      category: { categoryId: 5 },
      tags: [],
      isNsfw: false,
      isSpoiler: false,
    }
    mockSaveDraftMutateAsync.mockImplementation(async (payload) => ({
      data: { data: {
        ...payload,
        draftId: 91,
        version: 1,
        boardId: 1,
        boardName: 'Free',
        contents: originalContents,
        fileIds: [],
        staleReferencesReset: resetReferences,
        updatedAt: '2026-09-12T00:00:00.000Z',
      } },
    }))
    const wrapper = mountPostForm('edit')
    await flushPromises()
    await wrapper.get('#title').setValue('After title')
    if (resetReferences) {
      await wrapper.get('[data-testid="editor-input"]').setValue(`${originalContents}<img src="/api/v1/files/7">`)
      ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
        .handleEditorFileUploaded(7)
    }
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({
      originalPostId: 77,
      fileIds: resetReferences ? [7] : [],
    }))
    expect(getLastUpdatePostVariables().data).toEqual(expect.objectContaining({
      title: 'After title',
      contents: originalContents,
      fileIds: [55, 56],
      draftId: 91,
    }))
    expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', originalContents)
  })

  it('removes invalid server-reset file references from the draft content', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const contents = '<p>Kept body</p><img src="/api/v1/files/7" data-file-id="7">'
    mockSaveDraftMutateAsync.mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents: '<p>Kept body</p>',
          tags: [],
          fileIds: [],
          seriesId: null,
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue(contents)
    ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
      .handleEditorFileUploaded(7)
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({ fileIds: [7] }))
    expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', '<p>Kept body</p>')
  })

  it('accepts cleaned absolute viewport references without repeating draft recovery', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const contents = `<p>Kept body</p><template data-noviis-layer="viewport"><img src="${window.location.origin}/api/v1/files/7" data-file-id="7"></template>`
    const cleaned = encodeSandboxedPostHtml('<p>Kept body</p><template data-noviis-layer="viewport"></template>')
    mockSaveDraftMutateAsync.mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents: cleaned,
          tags: [],
          fileIds: [],
          seriesId: null,
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue(contents)
    ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
      .handleEditorFileUploaded(7)
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({ fileIds: [7] }))
    expect(mockSaveDraftMutateAsync).toHaveBeenCalledTimes(2)
    expect(mockSaveDraftMutateAsync).toHaveBeenLastCalledWith(expect.objectContaining({ fileIds: [], contents: cleaned }))
    const currentHtml = (wrapper.get('[data-testid="editor-input"]').element as HTMLTextAreaElement).value
    const expanded = expandSandboxedPostHtml(currentHtml) ?? currentHtml
    expect(expanded).toContain('Kept body')
    expect(expanded).not.toContain('/files/7')
    expect(mockAddToast).not.toHaveBeenCalledWith('board.writePost.draftStatus.retryScheduled', 'info')
  })

  it.each(['', ' alt=":emoticon:" title=":emoticon:"'])('removes a server-rejected reference absent from draft fileIds (%s)', async (attributes) => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const contents = `<p>Kept body</p><img src="/api/v1/files/7"${attributes}>`
    mockSaveDraftMutateAsync.mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents: '<p>Kept body</p>',
          tags: [],
          fileIds: [],
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue(contents)
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({ fileIds: [] }))
    expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', '<p>Kept body</p>')
  })

  it('preserves a file uploaded while stale references are being recovered', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const firstResponse = {
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents: '<img src="/api/v1/files/7">',
          tags: [],
          fileIds: [7],
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    }
    let resolveFirstSave!: (response: typeof firstResponse) => void
    mockSaveDraftMutateAsync
      .mockImplementationOnce(() => new Promise((resolve) => { resolveFirstSave = resolve }))
      .mockResolvedValueOnce({
        data: {
          data: {
            ...firstResponse.data.data,
            version: 2,
            contents: '<img src="/api/v1/files/7"><img src="/api/v1/files/8">',
            fileIds: [7, 8],
            staleReferencesReset: false,
            updatedAt: '2026-08-05T00:00:01.000Z',
          },
        },
      })
    const wrapper = mountPostForm('create')
    await flushPromises()
    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue('<img src="/api/v1/files/7">')
    ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
      .handleEditorFileUploaded(7)

    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await nextTick()
    await wrapper.get('[data-testid="editor-input"]')
      .setValue('<img src="/api/v1/files/7"><img src="/api/v1/files/8">')
    ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
      .handleEditorFileUploaded(8)
    resolveFirstSave(firstResponse)
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledTimes(2)
    expect(mockSaveDraftMutateAsync).toHaveBeenLastCalledWith(expect.objectContaining({
      fileIds: [7, 8],
      contents: '<img src="/api/v1/files/7"><img src="/api/v1/files/8">',
    }))
  })

  it('warns when saving a draft evicts older drafts over the account limit', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()
    mockSaveDraftMutateAsync.mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents: '',
          tags: [],
          fileIds: [],
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          evictedDraftCount: 2,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    })

    await wrapper.get('#title').setValue('Draft title')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockAddToast).toHaveBeenCalledWith(
      'board.writePost.draftStatus.limitEvicted',
      'warning',
    )
  })

  it('shows an error toast when manual draft save fails', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    mockSaveDraftMutateAsync.mockRejectedValueOnce(new Error('save failed'))
    const wrapper = mountPostForm('create')

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue('Draft body')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockAddToast).toHaveBeenCalledWith('common.messages.saveFailed', 'error')
    expect(wrapper.text()).toContain('board.writePost.draftStatus.retryNow')
  })

  it('shows retry guidance instead of a failure when reference recovery is scheduled', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const contents = '<p>Draft body</p><img src="/api/v1/files/7">'
    mockSaveDraftMutateAsync.mockResolvedValue({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft title',
          contents,
          tags: [],
          fileIds: [7],
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('Draft title')
    await wrapper.get('[data-testid="editor-input"]').setValue(contents)
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledTimes(3)
    expect(mockAddToast).toHaveBeenCalledWith(
      'board.writePost.draftStatus.retryScheduled',
      'info',
    )
    expect(mockAddToast).not.toHaveBeenCalledWith('common.messages.saveFailed', 'error')
  })

  it('shows local storage failure ahead of the deleted draft state', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    mockSaveDraftMutateAsync.mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 404, data: { error: { code: 'P007' } } },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()
    await wrapper.get('#title').setValue('Memory-only recovery')
    const setItem = vi.spyOn(Storage, 'setWithResult')
      .mockReturnValue({ ok: false, reason: 'quota-exceeded' })

    try {
      await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
      await flushPromises()

      expect(wrapper.text()).toContain('board.writePost.draftStatus.localStorageFailed')
    } finally {
      setItem.mockRestore()
    }
  })

  it('offers scheduled post management when the draft becomes protected', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    mockSaveDraftMutateAsync.mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 409, data: { error: { code: 'P005' } } },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('Protected draft')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('board.writePost.draftStatus.openScheduledPosts')
    expect(wrapper.text()).toContain('board.writePost.draftStatus.saveAsNew')
    expect(wrapper.text()).toContain('board.writePost.draftStatus.discardLocal')
  })

  it('saves a body-only draft to the server without requiring a title', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('[data-testid="editor-input"]').setValue('Body without a title')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({
      title: '',
      contents: 'Body without a title',
    }))
    expect(mockAddToast).toHaveBeenCalledWith('board.writePost.draftStatus.saved', 'success')
  })

  it('rejects a draft title containing server-forbidden HTML before saving', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create')
    await flushPromises()

    await wrapper.get('#title').setValue('<b>Draft title</b>')
    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).not.toHaveBeenCalled()
    expect(mockAddToast).toHaveBeenCalledWith('board.writePost.validation', 'error')
  })

  it('saves the draft before create submit and includes draft id', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    setBoardCategories([{ categoryId: 12, name: 'General', minWriteRole: 'USER' }])
    const wrapper = mountPostForm('create')

    await wrapper.get('#title').setValue('Created title')
    await wrapper.get('#category').setValue('12')
    await wrapper.get('[data-testid="editor-input"]').setValue('Created body')

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const variables = getLastCreatePostVariables()
    expect(variables.data.draftId).toBe(91)
  })

  it.each(['create', 'edit'] as const)('preserves a local emoticon through draft save and %s submission', async (mode) => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const contents = '<p>Body<img src="/api/v1/files/20" alt=":emoticon:" title=":emoticon:"></p><img src="/api/v1/files/7">'
    if (mode === 'edit') {
      routeState.params.postId = '77'
      postRef.value = {
        postId: 77,
        title: 'Before title',
        contents: '<p>Before body</p>',
        category: { categoryId: 5 },
        tags: [],
        isNsfw: false,
        isSpoiler: false,
      }
    }
    mockSaveDraftMutateAsync.mockImplementation(async (payload) => ({
      data: { data: {
        ...payload,
        draftId: 91,
        version: 1,
        boardId: 1,
        boardName: 'Free',
        staleReferencesReset: false,
        updatedAt: '2026-10-07T00:00:00.000Z',
      } },
    }))
    const wrapper = mountPostForm(mode)
    await flushPromises()
    await wrapper.get('#title').setValue('Emoticon post')
    await wrapper.get('[data-testid="editor-input"]').setValue(contents)
    ;(wrapper.vm as unknown as { handleEditorFileUploaded: (fileId: number) => void })
      .handleEditorFileUploaded(7)

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mockSaveDraftMutateAsync).toHaveBeenCalledWith(expect.objectContaining({
      contents,
      fileIds: [7],
    }))
    const variables = mode === 'create' ? getLastCreatePostVariables() : getLastUpdatePostVariables()
    expect(variables.data).toEqual(expect.objectContaining({ contents, fileIds: [7], draftId: 91 }))
    expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', contents)
  })

  it('saves the draft before update submit and includes draft id', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    routeState.params.postId = '77'
    postRef.value = {
      postId: 77,
      title: 'Before title',
      contents: 'Before body',
      category: { categoryId: 5 },
      tags: ['before'],
      isNsfw: false,
      isSpoiler: false,
    }
    const wrapper = mountPostForm('edit')
    await nextTick()

    await wrapper.get('#title').setValue('After title')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const variables = getLastUpdatePostVariables()
    expect(variables.data.draftId).toBe(91)
  })

  it('reinitializes the composer when the preferred draft id changes on the same route', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    Storage.set('noviis:draft-v2:1:create:free:new:draft-91', {
      draftId: 91,
      boardUrl: 'free',
      title: 'First draft',
      contents: 'First body',
      fileIds: [61],
      unassociatedUploadFileIds: [61],
      clientModifiedAt: '2026-08-02T00:00:00.000Z',
      hasLocalChanges: true,
    })
    Storage.set('noviis:draft-v2:1:create:free:new:draft-92', {
      draftId: 92,
      boardUrl: 'free',
      title: 'Second draft',
      contents: 'Second body',
      clientModifiedAt: '2026-08-02T01:00:00.000Z',
      hasLocalChanges: true,
    })
    const wrapper = mountPostForm('create', {}, {}, { postId: '', initialDraftId: '91' })
    await flushPromises()
    expect(wrapper.get('#title').element).toHaveProperty('value', 'First draft')
    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new:draft-91')).toEqual(expect.objectContaining({
      fileIds: [61],
    }))

    await wrapper.setProps({ initialDraftId: '92' })
    await flushPromises()

    expect(wrapper.get('#title').element).toHaveProperty('value', 'Second draft')
    expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', 'Second body')
    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new:draft-91')).toEqual(expect.objectContaining({
      fileIds: [61],
    }))
  })

  it.each(['1.5', '1e3', '0x10', ' 91 ', '9007199254740992'])(
    'ignores invalid preferred draft id %s and restores the route draft',
    async (initialDraftId) => {
      mockPostFormAuthStore({
        isAuthenticated: true,
        user: { userId: 1, role: 'USER' },
      })
      Storage.set('noviis:draft-v2:1:create:free:new', {
        boardUrl: 'free',
        title: 'Route draft',
        contents: 'Route draft body',
        clientModifiedAt: '2026-08-02T00:00:00.000Z',
        hasLocalChanges: true,
      })

      const wrapper = mountPostForm('create', {}, {}, { postId: '', initialDraftId })
      await flushPromises()

      expect(wrapper.get('#title').element).toHaveProperty('value', 'Route draft')
      expect(wrapper.get('[data-testid="editor-input"]').element).toHaveProperty('value', 'Route draft body')
    },
  )

  it('keeps a restored server snapshot canonical instead of marking it locally changed', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const storageKey = 'noviis:draft-v2:1:create:free:new'
    Storage.set(storageKey, {
      draftId: 91,
      boardUrl: 'free',
      title: 'Recovered draft',
      contents: 'Recovered body',
      clientModifiedAt: '2026-08-02T00:00:00.000Z',
      hasLocalChanges: false,
    })

    mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()

    expect(loadStoredDraftSnapshot(`${storageKey}:draft-91`)).toEqual(expect.objectContaining({
      title: 'Recovered draft',
      hasLocalChanges: false,
    }))
    expect(Storage.has(storageKey)).toBe(false)
    expect(mockSaveDraftMutateAsync).not.toHaveBeenCalled()
  })

  it('resets an unavailable draft category to the first writable category', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    setBoardCategories([{ categoryId: 12, name: 'General', minWriteRole: 'USER' }])
    const storageKey = 'noviis:draft-v2:1:create:free:new'
    Storage.set(storageKey, {
      draftId: 91,
      boardUrl: 'free',
      title: 'Recovered draft',
      contents: 'Recovered body',
      categoryId: 99,
      clientModifiedAt: '2026-08-02T00:00:00.000Z',
      hasLocalChanges: true,
    })

    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()

    expect(wrapper.get('#category').element).toHaveProperty('value', '12')
    expect(loadStoredDraftSnapshot(`${storageKey}:draft-91`)).toEqual(expect.objectContaining({
      categoryId: 12,
      staleReferencesReset: true,
    }))
    expect(Storage.has(storageKey)).toBe(false)
    expect(mockAddToast).toHaveBeenCalledWith(
      'board.writePost.draftStatus.referencesReset',
      'warning',
    )
  })

  it('resets a category removed while the draft editor is open', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    setBoardCategories([
      { categoryId: 12, name: 'General', minWriteRole: 'USER' },
      { categoryId: 99, name: 'Removed soon', minWriteRole: 'USER' },
    ])
    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()
    await wrapper.get('#title').setValue('Draft with category')
    await wrapper.get('#category').setValue('99')
    setBoardCategories([{ categoryId: 12, name: 'General', minWriteRole: 'USER' }])
    mockSaveDraftMutateAsync.mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 1,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft with category',
          contents: '',
          categoryId: null,
          tags: [],
          fileIds: [],
          seriesId: null,
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: true,
          updatedAt: '2026-08-05T00:00:00.000Z',
        },
      },
    }).mockResolvedValueOnce({
      data: {
        data: {
          draftId: 91,
          version: 2,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft with category',
          contents: '',
          categoryId: 12,
          tags: [],
          fileIds: [],
          seriesId: null,
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset: false,
          updatedAt: '2026-08-05T00:00:01.000Z',
        },
      },
    })

    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(wrapper.get('#category').element).toHaveProperty('value', '12')
    expect(mockSaveDraftMutateAsync).toHaveBeenCalledTimes(2)
    expect(mockSaveDraftMutateAsync).toHaveBeenLastCalledWith(expect.objectContaining({
      draftId: 91,
      version: 1,
      categoryId: 12,
    }))
    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new:draft-91')).toEqual(expect.objectContaining({
      categoryId: 12,
      version: 2,
      hasLocalChanges: false,
    }))
    expect(mockAddToast).toHaveBeenCalledWith(
      'board.writePost.draftStatus.referencesReset',
      'warning',
    )
  })

  it('re-resolves the fallback when categories change again during recovery', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    setBoardCategories([
      { categoryId: 12, name: 'First fallback', minWriteRole: 'USER' },
      { categoryId: 99, name: 'Removed category', minWriteRole: 'USER' },
    ])
    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()
    await wrapper.get('#title').setValue('Draft with changing category')
    await wrapper.get('#category').setValue('99')
    setBoardCategories([{ categoryId: 12, name: 'First fallback', minWriteRole: 'USER' }])

    const draftResponse = (version: number, categoryId: number | null, staleReferencesReset: boolean) => ({
      data: {
        data: {
          draftId: 91,
          version,
          boardId: 1,
          boardUrl: 'free',
          boardName: 'Free',
          title: 'Draft with changing category',
          contents: '',
          categoryId,
          tags: [],
          fileIds: [],
          seriesId: null,
          isNotice: false,
          isNsfw: false,
          isSpoiler: false,
          isSecret: false,
          staleReferencesReset,
          updatedAt: `2026-08-05T00:00:0${version}.000Z`,
        },
      },
    })
    mockSaveDraftMutateAsync
      .mockResolvedValueOnce(draftResponse(1, null, true))
      .mockImplementationOnce(async () => {
        setBoardCategories([{ categoryId: 13, name: 'Second fallback', minWriteRole: 'USER' }])
        return draftResponse(2, null, true)
      })
      .mockResolvedValueOnce(draftResponse(3, 13, false))

    await findButtonByText(wrapper, 'board.writePost.actions.saveDraft').trigger('click')
    await flushPromises()

    expect(wrapper.get('#category').element).toHaveProperty('value', '13')
    expect(mockSaveDraftMutateAsync).toHaveBeenCalledTimes(3)
    expect(mockSaveDraftMutateAsync).toHaveBeenLastCalledWith(expect.objectContaining({
      draftId: 91,
      version: 2,
      categoryId: 13,
    }))
    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new:draft-91')).toEqual(expect.objectContaining({
      categoryId: 13,
      version: 3,
      hasLocalChanges: false,
    }))
  })

  it('flushes the latest input synchronously when the page is hidden', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()
    const title = wrapper.get('#title').element as HTMLInputElement
    title.value = 'Typed immediately before page hide'
    title.dispatchEvent(new Event('input', { bubbles: true }))

    window.dispatchEvent(new Event('pagehide'))

    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new')).toEqual(expect.objectContaining({
      title: 'Typed immediately before page hide',
      hasLocalChanges: true,
    }))
  })

  it('retries a failed local snapshot when the page is hidden', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()
    const originalSet = Storage.setWithResult.bind(Storage)
    const setItem = vi.spyOn(Storage, 'setWithResult')
      .mockReturnValueOnce({ ok: false, reason: 'unavailable' })
      .mockImplementation(originalSet)

    try {
      await wrapper.get('#title').setValue('Retry this local snapshot')

      window.dispatchEvent(new Event('pagehide'))

      expect(setItem).toHaveBeenCalledTimes(2)
      expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new')).toEqual(expect.objectContaining({
        title: 'Retry this local snapshot',
        hasLocalChanges: true,
      }))
    } finally {
      setItem.mockRestore()
    }
  })

  it('retries a local snapshot that failed while restoring a draft', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const storageKey = 'noviis:draft-v2:1:create:free:new'
    Storage.set(storageKey, {
      draftId: 91,
      boardUrl: 'free',
      title: 'Restored before transient failure',
      contents: 'Restored body',
      clientModifiedAt: '2026-08-02T00:00:00.000Z',
      hasLocalChanges: true,
    })
    const originalSet = Storage.setWithResult.bind(Storage)
    let failWrites = true
    const setItem = vi.spyOn(Storage, 'setWithResult')
      .mockImplementation((key, value) => failWrites
        ? { ok: false, reason: 'unavailable' }
        : originalSet(key, value))

    try {
      mountPostForm('create', {}, {}, { postId: '' })
      await flushPromises()
      const restoreWriteAttempts = setItem.mock.calls.length
      expect(restoreWriteAttempts).toBeGreaterThan(0)

      failWrites = false
      window.dispatchEvent(new Event('pagehide'))

      expect(setItem.mock.calls.length).toBeGreaterThan(restoreWriteAttempts)
    } finally {
      setItem.mockRestore()
    }
  })

  it('flushes the latest input synchronously before a SPA unmount', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const wrapper = mountPostForm('create', {}, {}, { postId: '' })
    await flushPromises()
    const title = wrapper.get('#title').element as HTMLInputElement
    title.value = 'Typed immediately before route change'
    title.dispatchEvent(new Event('input', { bubbles: true }))

    wrapper.unmount()

    expect(loadStoredDraftSnapshot('noviis:draft-v2:1:create:free:new')).toEqual(expect.objectContaining({
      title: 'Typed immediately before route change',
      hasLocalChanges: true,
    }))
  })

  it('does not turn a clean snapshot into a local edit on page hide', async () => {
    mockPostFormAuthStore({
      isAuthenticated: true,
      user: { userId: 1, role: 'USER' },
    })
    const storageKey = 'noviis:draft-v2:1:create:free:new'
    Storage.set(storageKey, {
      draftId: 91,
      boardUrl: 'free',
      title: 'Canonical draft',
      contents: 'Canonical body',
      clientModifiedAt: '2026-08-02T00:00:00.000Z',
      hasLocalChanges: false,
    })
    mountPostForm('create')
    await flushPromises()

    window.dispatchEvent(new Event('pagehide'))

    expect(loadStoredDraftSnapshot(storageKey)).toEqual(expect.objectContaining({
      title: 'Canonical draft',
      hasLocalChanges: false,
    }))
  })
})

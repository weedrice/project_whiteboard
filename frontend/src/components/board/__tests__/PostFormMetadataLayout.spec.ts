import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import {
  boardRef,
  postRef,
  mountPostForm,
  resetPostFormTestState,
  unmountPostFormWrappers,
} from './PostFormTestHarness'

describe('PostForm metadata layout', () => {
  afterEach(() => {
    unmountPostFormWrappers()
  })

  beforeEach(() => {
    resetPostFormTestState()
  })

  it('renders the desktop metadata cards for the compose shell', () => {
    const wrapper = mountPostForm('create')

    expect(wrapper.findAll('.nv-compose-side-card').length).toBeGreaterThanOrEqual(2)
    expect(wrapper.find('aside').classes()).toContain('lg:sticky')
  })

  it('renders create and edit titles', () => {
    const createWrapper = mountPostForm('create')
    const editWrapper = mountPostForm('edit')

    expect(createWrapper.text()).toContain('board.writePost.createTitle')
    expect(editWrapper.text()).toContain('board.writePost.editTitle')
  })

  it.each(['create', 'edit'] as const)('keeps actions in the header without a mobile floating bar in the %s form', (mode) => {
    const wrapper = mountPostForm(mode)
    const header = wrapper.get('.nv-compose-header')

    expect(header.findAll('button')).toHaveLength(3)
    expect(wrapper.find('.nv-compose-mobile-actions').exists()).toBe(false)
  })

  it.each(['create', 'edit'] as const)('shows the space as plain text in the %s header', (mode) => {
    const wrapper = mountPostForm(mode)
    const boardContext = wrapper.get('.nv-compose-board-context')

    expect(boardContext.text()).toContain('free')
    expect(boardContext.text()).toContain('common.board')
    expect(boardContext.get('span:last-child').classes()).not.toEqual(expect.arrayContaining([
      'rounded-full',
      'border',
    ]))
  })

  it.each(['create', 'edit'] as const)('shares a single collapsible settings panel in the %s form', async (mode) => {
    boardRef.value = { ...(boardRef.value ?? {}), isAdmin: true }
    postRef.value = { postId: 1, title: 'Original', contents: '', tags: [], isNotice: false, isSpoiler: false }
    const wrapper = mountPostForm(mode)

    const toggle = wrapper.get('.nv-compose-settings-toggle')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    const panel = wrapper.get<HTMLElement>(`[id="${toggle.attributes('aria-controls')}"]`)
    expect(panel.element.hidden).toBe(true)
    expect(panel.find('#series').exists()).toBe(true)
    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(wrapper.findAll('input[type="checkbox"]')).toHaveLength(3)
    expect(wrapper.get('#isNotice').attributes('description')).toBeUndefined()
    expect(wrapper.get('#spoiler').attributes('description')).toBeUndefined()
    expect(wrapper.get('#secret').attributes('description')).toBe('board.writePost.secretDesc')
    expect(wrapper.find('#nsfw').exists()).toBe(false)
    expect(panel.element.hidden).toBe(false)
  })

  it('renders overridden create title when provided', () => {
    const wrapper = mountPostForm('create', {}, {}, {
      createTitleOverride: '문의 작성',
    })

    expect(wrapper.text()).toContain('문의 작성')
  })

  it('hides board label and preview action when configured', () => {
    const wrapper = mountPostForm('create', {}, {}, {
      hideBoardLabel: true,
      hidePreview: true,
    })

    expect(wrapper.text()).not.toContain('free')
    expect(wrapper.text()).not.toContain('board.writePost.actions.preview')
  })

  it('connects the shared tag input below the editor to its label', () => {
    const wrapper = mountPostForm('create')
    expect(wrapper.findAll('[id^=post-tags-input]')).toHaveLength(1)
    expect(wrapper.get('aside label[for="post-tags-input"]').text()).toBe('common.tags')
    expect(wrapper.get('aside #post-tags-input').element.tagName).toBe('INPUT')
  })

  it('keeps one accessible category select ahead of the title at all widths', () => {
    const wrapper = mountPostForm('create')
    expect(wrapper.findAll('select[id^=category]')).toHaveLength(1)
    expect(wrapper.get('label[for="category"]').text()).toBe('common.category')
    expect(wrapper.get('#category').element.compareDocumentPosition(wrapper.get('#title').element) &
      Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('does not reveal suppressed options when expanded', async () => {
    const wrapper = mountPostForm('create', {}, {}, {
      hideCategory: true, hideTags: true, hideNotice: true, hideSpoiler: true, hideSecret: true,
    })
    await wrapper.get('.nv-compose-settings-toggle').trigger('click')
    expect(wrapper.find('#category, #post-tags-input, #isNotice, #spoiler, #secret, #nsfw').exists()).toBe(false)
  })
})

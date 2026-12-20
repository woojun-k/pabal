import { useEffect, useEffectEvent, useImperativeHandle, useRef } from 'react'
import type { Ref } from 'react'
import { baseKeymap, splitBlock } from 'prosemirror-commands'
import { closeHistory, history, redo, undo } from 'prosemirror-history'
import { keymap } from 'prosemirror-keymap'
import { EditorState, Selection, TextSelection, type Command, type Transaction } from 'prosemirror-state'
import { EditorView } from 'prosemirror-view'
import 'prosemirror-view/style/prosemirror.css'
import { useUserStore } from '@/features/users/userStore'
import type { UUID } from '@/shared/types/api'
import { unknownUserName, type ContentImage } from '@/shared/utils/mentions'
import { getLocalImage, subscribeLocalImages } from '../localImages'
import {
  contentToDocument,
  createImage,
  createMention,
  documentToContent,
  findMentionQuery,
  imagesIn,
  textBeforeCaret,
  textToSlice,
  withoutImages,
  type MentionQuery,
} from '../editor/document'
import { ImageNodeView } from '../editor/ImageNodeView'

export type EditorSnapshot = {
  content: string
  /* 아직 올리는 중이거나 올리지 못한 사진이 있다 */
  hasPendingImage: boolean
}

export type MessageEditorHandle = {
  element: () => HTMLElement | null
  focus: () => void
  /* 커서 자리에 넣고, 선택한 글자가 있으면 바꾼다 */
  insertText: (toInserted: (before: string) => string) => void
  insertImages: (images: ContentImage[]) => void
  insertMention: (query: MentionQuery, member: { userId: UUID; name: string }) => void
}

type MessageEditorProps = {
  ref: Ref<MessageEditorHandle>
  chatRoomId: UUID | null
  /* 객체가 바뀔 때마다 이 내용으로 새로 시작한다. 입력할 때마다 바뀐 내용은 onChange로만 알린다 */
  source: { content: string }
  label: string
  isReadOnly: boolean
  listId: string | null
  activeOptionId: string | null
  onChange: (snapshot: EditorSnapshot) => void
  onMentionQueryChange: (query: MentionQuery | null) => void
  onTypeText: (previous: string, next: string) => void
  /* 키를 처리했으면 true를 돌려준다 */
  onKeyDown: (event: KeyboardEvent) => boolean
  onAddFiles: (files: File[]) => void
}

const nameOf = (userId: UUID) => useUserStore.getState().users[userId]?.name ?? unknownUserName

/* 멘션과 사진은 한 번에 지우고, 실행 취소할 때도 앞뒤에 쓴 글과 따로 되돌린다 */
const deleteAtom =
  (direction: 'before' | 'after'): Command =>
  (state, dispatch) => {
    const { $from, empty, from } = state.selection
    const node = direction === 'before' ? $from.nodeBefore : $from.nodeAfter

    if (!empty || !node?.isAtom || node.isText) {
      return false
    }
    const start = direction === 'before' ? from - 1 : from
    dispatch?.(closeHistory(state.tr.delete(start, start + 1)).scrollIntoView())
    return true
  }

/* 화살표로 지나갈 때 사진을 선택하지 않는다. 선택된 채로 글자를 쓰면 사진이 지워진다 */
const skipAtom =
  (direction: 'before' | 'after'): Command =>
  (state, dispatch) => {
    const { $from, empty, from } = state.selection
    const node = direction === 'before' ? $from.nodeBefore : $from.nodeAfter

    if (!empty || !node?.isAtom || node.isText) {
      return false
    }
    const position = direction === 'before' ? from - 1 : from + 1
    dispatch?.(state.tr.setSelection(TextSelection.create(state.doc, position)).scrollIntoView())
    return true
  }

const plugins = [
  history(),
  keymap({
    'Mod-z': undo,
    'Shift-Mod-z': redo,
    'Mod-y': redo,
    'Shift-Enter': splitBlock,
    Backspace: deleteAtom('before'),
    Delete: deleteAtom('after'),
    ArrowLeft: skipAtom('before'),
    ArrowRight: skipAtom('after'),
  }),
  keymap(baseKeymap),
]

const createState = (content: string) => {
  const doc = contentToDocument(content, nameOf)
  return EditorState.create({ doc, plugins, selection: Selection.atEnd(doc) })
}

/* 글과 멘션, 사진을 함께 쓰는 입력창 */
export function MessageEditor({
  ref,
  chatRoomId,
  source,
  label,
  isReadOnly,
  listId,
  activeOptionId,
  onChange,
  onMentionQueryChange,
  onTypeText,
  onKeyDown,
  onAddFiles,
}: MessageEditorProps) {
  const hostRef = useRef<HTMLDivElement>(null)
  const viewRef = useRef<EditorView | null>(null)
  /* 붙여넣어도 되는 사진. 지금 쓰는 글에 넣은 적이 있는 것만이다 */
  const ownImageIds = useRef(new Set<UUID>())
  const isTypingRef = useRef(false)

  const report = useEffectEvent((state: EditorState) => {
    onChange({
      content: documentToContent(state.doc),
      hasPendingImage: imagesIn(state.doc).some(({ imageId }) => {
        const local = getLocalImage(imageId)
        return local !== null && local.status !== 'uploaded'
      }),
    })
  })

  const handleTransaction = useEffectEvent((view: EditorView, transaction: Transaction) => {
    const previous = view.state
    const next = previous.apply(transaction)
    view.updateState(next)

    if (transaction.docChanged) {
      if (isTypingRef.current) {
        onTypeText(previous.doc.textContent, next.doc.textContent)
      }
      report(next)
    }
    isTypingRef.current = false
    onMentionQueryChange(findMentionQuery(next))
  })

  const handleKeyDown = useEffectEvent((event: KeyboardEvent) => onKeyDown(event))
  const handleFiles = useEffectEvent((files: File[]) => onAddFiles(files))

  const startFrom = useEffectEvent((view: EditorView, content: string) => {
    const state = createState(content)
    ownImageIds.current = new Set(imagesIn(state.doc).map(({ imageId }) => imageId))
    view.updateState(state)
    onMentionQueryChange(null)
  })

  useEffect(() => {
    if (!hostRef.current) {
      return
    }

    const view = new EditorView(hostRef.current, {
      state: createState(''),
      dispatchTransaction: (transaction) => handleTransaction(view, transaction),
      nodeViews: {
        image: (node) => new ImageNodeView(node, chatRoomId),
      },
      handleKeyDown: (_, event) => handleKeyDown(event),
      handleDOMEvents: {
        input: (_, event) => {
          /* 붙여넣기와 실행 취소는 입력한 것이 아니다 */
          const { inputType } = event as InputEvent
          isTypingRef.current = inputType === 'insertText' || inputType === 'insertCompositionText'
          return false
        },
      },
      handlePaste: (pasteView, event) => {
        const files = [...(event.clipboardData?.files ?? [])]
        const text = event.clipboardData?.getData('text/plain') ?? ''

        /* 문서나 표를 복사하면 글자와 함께 그림도 들어오는데, 이때 붙여넣으려는 것은 글자다 */
        if (files.length > 0 && !text) {
          handleFiles(files)
          return true
        }
        /* 이 입력창에서 복사한 것이 아니면 서식 없이 글자만 넣는다 */
        if (!event.clipboardData?.getData('text/html').includes('data-pm-slice')) {
          pasteView.dispatch(pasteView.state.tr.replaceSelection(textToSlice(text)).scrollIntoView())
          return true
        }
        return false
      },
      handleDrop: (dropView, event) => {
        const files = [...(event.dataTransfer?.files ?? [])]
        if (files.length === 0) {
          return false
        }

        event.preventDefault()
        const target = dropView.posAtCoords({ left: event.clientX, top: event.clientY })
        if (target) {
          const { tr, doc } = dropView.state
          dropView.dispatch(tr.setSelection(Selection.near(doc.resolve(target.pos))))
        }
        handleFiles(files)
        return true
      },
      clipboardTextParser: (text) => textToSlice(text),
      clipboardTextSerializer: (slice) =>
        slice.content.textBetween(0, slice.content.size, '\n', (node) => node.type.spec.leafText?.(node) ?? ''),
      transformPasted: (slice) => withoutImages(slice, (imageId) => ownImageIds.current.has(imageId)),
    })
    viewRef.current = view

    const unsubscribe = subscribeLocalImages(() => {
      /* 올리지 못한 사진은 글에서 뺀다. 실행 취소로 되살아나지 않게 이력에 남기지 않는다 */
      const failed = imagesIn(view.state.doc).filter(({ imageId }) => getLocalImage(imageId)?.status === 'failed')
      if (failed.length > 0) {
        const transaction = view.state.tr.setMeta('addToHistory', false)
        failed.reverse().forEach(({ position }) => transaction.delete(position, position + 1))
        view.dispatch(transaction)
      } else {
        report(view.state)
      }
    })

    return () => {
      unsubscribe()
      view.destroy()
      viewRef.current = null
    }
  }, [chatRoomId])

  useEffect(() => {
    if (viewRef.current) {
      startFrom(viewRef.current, source.content)
    }
  }, [chatRoomId, source])

  useEffect(() => {
    viewRef.current?.setProps({
      editable: () => !isReadOnly,
      attributes: ({ doc }) => ({
        'data-slot': 'input-group-control',
        role: 'textbox',
        'aria-multiline': 'true',
        'aria-label': label,
        'aria-readonly': String(isReadOnly),
        'aria-autocomplete': 'list',
        ...(listId && { 'aria-controls': listId }),
        ...(activeOptionId && { 'aria-activedescendant': activeOptionId }),
        'data-placeholder': label,
        ...(doc.childCount === 1 && doc.firstChild?.content.size === 0 && { 'data-empty': '' }),
        class:
          'max-h-[40dvh] min-h-10 scrollbar-thin scrollbar-gutter-stable overflow-y-auto px-2.5 py-2 text-base wrap-anywhere outline-none md:text-sm data-empty:before:pointer-events-none data-empty:before:float-left data-empty:before:h-0 data-empty:before:text-muted-foreground data-empty:before:content-[attr(data-placeholder)]',
      }),
    })
  }, [activeOptionId, chatRoomId, isReadOnly, label, listId])

  useImperativeHandle(
    ref,
    () => ({
      element: () => viewRef.current?.dom ?? null,
      focus: () => viewRef.current?.focus(),
      insertText: (toInserted) => {
        const view = viewRef.current
        if (view?.editable) {
          view.dispatch(view.state.tr.insertText(toInserted(textBeforeCaret(view.state))).scrollIntoView())
          view.focus()
        }
      },
      insertImages: (images) => {
        const view = viewRef.current
        if (!view?.editable || images.length === 0) {
          return
        }
        images.forEach(({ imageId }) => ownImageIds.current.add(imageId))
        const { tr, selection } = view.state
        tr.replaceWith(selection.from, selection.to, images.map(createImage))
        const end = tr.mapping.map(selection.to)
        view.dispatch(closeHistory(tr.setSelection(TextSelection.create(tr.doc, end))).scrollIntoView())
        view.focus()
      },
      insertMention: ({ from, to }, { userId, name }) => {
        const view = viewRef.current
        if (!view?.editable) {
          return
        }
        const { tr, doc, schema } = view.state
        const hasSpace = doc.textBetween(to, Math.min(to + 1, doc.content.size), '\n', '\ufffc') === ' '
        tr.replaceWith(from, to, [createMention(userId, name), ...(hasSpace ? [] : [schema.text(' ')])])
        /* 멘션과 그 뒤의 빈칸 다음부터 이어 쓴다 */
        view.dispatch(tr.setSelection(TextSelection.create(tr.doc, from + 2)).scrollIntoView())
        view.focus()
      },
    }),
    [],
  )

  return <div ref={hostRef} className="w-full" />
}

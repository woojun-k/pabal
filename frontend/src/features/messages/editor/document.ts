import { Fragment, Schema, Slice, type Node } from 'prosemirror-model'
import type { EditorState } from 'prosemirror-state'
import type { UUID } from '@/shared/types/api'
import { imageLabel, imageToken, mentionToken, parseContent, type ContentImage } from '@/shared/utils/mentions'
import { getLocalImage } from '../localImages'

/* 입력창의 문서. 줄마다 paragraph 하나이고, 멘션과 사진은 글자 하나처럼 다룬다 */
export const schema = new Schema({
  nodes: {
    doc: { content: 'paragraph+' },
    paragraph: { content: 'inline*', parseDOM: [{ tag: 'p' }], toDOM: () => ['p', 0] },
    text: { group: 'inline' },
    mention: {
      group: 'inline',
      inline: true,
      atom: true,
      selectable: false,
      attrs: { userId: {}, name: {} },
      leafText: (node) => `@${node.attrs.name as string}`,
      parseDOM: [
        {
          tag: 'span[data-mention-id]',
          getAttrs: (element) => ({ userId: element.dataset.mentionId, name: element.dataset.mentionName }),
        },
      ],
      toDOM: (node) => [
        'span',
        {
          'data-mention-id': node.attrs.userId as string,
          'data-mention-name': node.attrs.name as string,
          class: 'rounded-sm bg-primary/20',
        },
        `@${node.attrs.name as string}`,
      ],
    },
    image: {
      group: 'inline',
      inline: true,
      atom: true,
      draggable: true,
      /* imageId는 다 올리기 전에는 임시 ID다. 보낼 때 서버가 준 ID로 바꾼다 */
      attrs: { imageId: {}, width: {}, height: {} },
      leafText: () => imageLabel,
      parseDOM: [
        {
          tag: 'span[data-image-id]',
          getAttrs: ({ dataset }) => ({
            imageId: dataset.imageId,
            width: Number(dataset.width),
            height: Number(dataset.height),
          }),
        },
      ],
      toDOM: ({ attrs }) => {
        const { imageId, width, height } = attrs as ContentImage
        return ['span', { 'data-image-id': imageId, 'data-width': width, 'data-height': height }]
      },
    },
  },
})

const { doc, paragraph, mention, image } = schema.nodes

export const isImage = (node: Node) => node.type === image

export const createImage = (attrs: ContentImage) => image.create(attrs)

export const createMention = (userId: UUID, name: string) => mention.create({ userId, name })

const textToParagraphs = (text: string) =>
  text.split(/\r\n?|\n/).map((line) => paragraph.create(null, line ? schema.text(line) : null))

/* 빈 줄도 그대로 붙여넣는다 */
export const textToSlice = (text: string) => new Slice(Fragment.from(textToParagraphs(text)), 1, 1)

export const contentToDocument = (content: string, nameOf: (userId: UUID) => string) => {
  const lines: Node[][] = [[]]

  for (const part of parseContent(content)) {
    if (part.type === 'mention') {
      lines.at(-1)?.push(createMention(part.userId, nameOf(part.userId)))
    } else if (part.type === 'image') {
      lines.at(-1)?.push(createImage({ imageId: part.imageId, width: part.width, height: part.height }))
    } else {
      part.text.split('\n').forEach((text, index) => {
        if (index > 0) {
          lines.push([])
        }
        if (text) {
          lines.at(-1)?.push(schema.text(text))
        }
      })
    }
  }

  return doc.create(null, lines.map((line) => paragraph.create(null, line)))
}

export const documentToContent = (document: Node) =>
  document.textBetween(0, document.content.size, '\n', (node) => {
    if (node.type === mention) {
      return mentionToken(node.attrs.userId as UUID)
    }
    const attrs = node.attrs as ContentImage
    return imageToken({ ...attrs, imageId: getLocalImage(attrs.imageId)?.imageId ?? attrs.imageId })
  })

export const imagesIn = (document: Node) => {
  const images: { imageId: UUID; position: number }[] = []
  document.descendants((node, position) => {
    if (isImage(node)) {
      images.push({ imageId: (node.attrs as ContentImage).imageId, position })
    }
  })
  return images
}

/* 입력창에 그대로 둘 수 없는 사진을 뺀다. 다른 메시지의 사진은 서버가 다시 쓰지 못하게 한다 */
export const withoutImages = (slice: Slice, isAllowed: (imageId: UUID) => boolean): Slice => {
  const filter = (fragment: Fragment): Fragment => {
    const nodes: Node[] = []
    fragment.forEach((node) => {
      if (!isImage(node) || isAllowed((node.attrs as ContentImage).imageId)) {
        nodes.push(node.isText ? node : node.copy(filter(node.content)))
      }
    })
    return Fragment.fromArray(nodes)
  }
  return new Slice(filter(slice.content), slice.openStart, slice.openEnd)
}

/* 같은 줄에서 커서 앞에 있는 글. 멘션과 사진은 글자 하나로 센다 */
export const textBeforeCaret = ({ selection: { $from } }: EditorState) =>
  $from.parent.textBetween(0, $from.parentOffset, undefined, '\ufffc')

export type MentionQuery = { from: number; to: number; keyword: string }

export const findMentionQuery = (state: EditorState): MentionQuery | null => {
  /* 이메일 주소처럼 영문이나 숫자 뒤에 붙은 @는 멘션으로 보지 않는다 */
  const match = /(?<![\w@])@([^\s@\ufffc][^@\ufffc]*)?$/.exec(textBeforeCaret(state))

  if (!match || !state.selection.empty) {
    return null
  }

  const { $from, from } = state.selection
  return { from: $from.start() + match.index, to: from, keyword: (match[1] ?? '').toLowerCase() }
}

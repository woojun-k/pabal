import type { Node } from 'prosemirror-model'
import type { NodeView } from 'prosemirror-view'
import type { UUID } from '@/shared/types/api'
import type { ContentImage } from '@/shared/utils/mentions'
import { displaySize } from '../imageSize'
import { getLocalImage, subscribeLocalImages } from '../localImages'
import { readMessageImage } from '../messagesApi'

/* 사진을 다른 요소로 감싸지 않는다. 감싸면 Chrome이 커서를 그 안으로 옮기거나 사진까지 지워서,
   사진 옆에서 쓰는 한글이 겹치거나 사라진다 */
const className =
  'inline-block max-w-full rounded-lg bg-muted object-cover align-bottom text-transparent data-uploading:animate-pulse [&.ProseMirror-selectednode]:ring-2 [&.ProseMirror-selectednode]:ring-ring'

/* 입력창의 글 사이에 실제 사진을 그린다. React 바깥에서 그리므로 DOM을 직접 만든다 */
export class ImageNodeView implements NodeView {
  readonly dom = document.createElement('img')
  private readonly request = new AbortController()
  private readonly unsubscribe: () => void
  private readonly imageId: UUID
  private objectUrl: string | null = null

  constructor(
    node: Node,
    /* 이미 보낸 메시지를 수정할 때 사진을 읽을 방 */
    chatRoomId: UUID | null,
  ) {
    const attrs = node.attrs as ContentImage
    const { width, aspectRatio } = displaySize(attrs)
    this.imageId = attrs.imageId

    this.dom.className = className
    this.dom.dataset.imageId = attrs.imageId
    this.dom.contentEditable = 'false'
    this.dom.style.width = `${width}px`
    this.dom.style.aspectRatio = aspectRatio

    this.render()
    this.unsubscribe = subscribeLocalImages(() => this.render())

    if (!getLocalImage(attrs.imageId) && chatRoomId) {
      void this.load(chatRoomId)
    }
  }

  private render() {
    const local = getLocalImage(this.imageId)
    const isUploading = local?.status === 'uploading'

    if (local && this.dom.src !== local.url) {
      this.dom.src = local.url
    }
    this.dom.alt = isUploading ? '넣은 사진, 올리는 중' : '넣은 사진'
    this.dom.toggleAttribute('data-uploading', isUploading)
  }

  private async load(chatRoomId: UUID) {
    try {
      this.objectUrl = URL.createObjectURL(await readMessageImage(chatRoomId, this.imageId, this.request.signal))
      this.dom.src = this.objectUrl
    } catch {
      /* 자리는 남아 있으므로 계속 수정할 수 있다 */
    }
  }

  update(node: Node) {
    return (node.attrs as ContentImage).imageId === this.imageId
  }

  ignoreMutation() {
    return true
  }

  destroy() {
    this.unsubscribe()
    this.request.abort()
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl)
    }
  }
}

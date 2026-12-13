import type { ReactNode } from 'react'
import { PageHeader } from '@/shared/components/PageHeader'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/shared/ui/empty'

type RoomPlaceholderProps = {
  icon: ReactNode
  title: string
  description: string
  action?: ReactNode
}

/* 열린 방이 없을 때 본문 자리를 채운다 */
export function RoomPlaceholder({ icon, title, description, action }: RoomPlaceholderProps) {
  return (
    <>
      <PageHeader />
      <Empty>
        <EmptyHeader>
          <EmptyMedia variant="icon">{icon}</EmptyMedia>
          <EmptyTitle>{title}</EmptyTitle>
          <EmptyDescription>{description}</EmptyDescription>
        </EmptyHeader>
        {action && <EmptyContent>{action}</EmptyContent>}
      </Empty>
    </>
  )
}

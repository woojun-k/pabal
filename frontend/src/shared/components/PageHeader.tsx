import type { ReactNode } from 'react'
import { Separator } from '@/shared/ui/separator'
import { SidebarTrigger } from '@/shared/ui/sidebar'

type PageHeaderProps = {
  title?: string
  icon?: ReactNode
  description?: string
  actions?: ReactNode
}

export function PageHeader({ title, icon, description, actions }: PageHeaderProps) {
  return (
    <header className="flex h-14 shrink-0 items-center gap-2 border-b px-4">
      <SidebarTrigger />
      {title && (
        <>
          <Separator orientation="vertical" className="my-4" />
          <div className="flex min-w-0 items-center gap-2 [&_svg]:size-4 [&_svg]:shrink-0">
            {icon}
            <h1 className="truncate font-heading text-lg font-bold">{title}</h1>
          </div>
        </>
      )}
      {description && (
        <p className="hidden min-w-0 truncate text-sm text-muted-foreground lg:block">{description}</p>
      )}
      {actions && <div className="ml-auto flex shrink-0 items-center gap-1">{actions}</div>}
    </header>
  )
}

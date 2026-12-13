import type { ReactNode } from 'react'
import { ChevronDownIcon } from 'lucide-react'
import { Collapsible, CollapsibleContent, CollapsibleTrigger } from '@/shared/ui/collapsible'
import { SidebarGroup, SidebarGroupContent, SidebarGroupLabel } from '@/shared/ui/sidebar'

type RoomGroupProps = {
  label: string
  action?: ReactNode
  children: ReactNode
}

export function RoomGroup({ label, action, children }: RoomGroupProps) {
  return (
    <Collapsible defaultOpen>
      <SidebarGroup>
        <SidebarGroupLabel render={<CollapsibleTrigger className="group/trigger gap-1" />}>
          <ChevronDownIcon className="transition-transform group-aria-[expanded=false]/trigger:-rotate-90" />
          {label}
        </SidebarGroupLabel>
        {action}
        <CollapsibleContent render={<SidebarGroupContent />}>{children}</CollapsibleContent>
      </SidebarGroup>
    </Collapsible>
  )
}

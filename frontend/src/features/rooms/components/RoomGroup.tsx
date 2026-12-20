import type { ReactNode } from 'react'
import { ChevronDownIcon } from 'lucide-react'
import { Collapsible, CollapsibleContent, CollapsibleTrigger } from '@/shared/ui/collapsible'
import { SidebarGroup, SidebarGroupContent, SidebarGroupLabel } from '@/shared/ui/sidebar'

type RoomGroupProps = {
  label: string
  action?: ReactNode
  /* 넘기지 않으면 펼친 채로 시작해 스스로 여닫는다 */
  isOpen?: boolean
  onOpenChange?: (isOpen: boolean) => void
  children: ReactNode
}

export function RoomGroup({ label, action, isOpen, onOpenChange, children }: RoomGroupProps) {
  return (
    <Collapsible defaultOpen open={isOpen} onOpenChange={onOpenChange}>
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

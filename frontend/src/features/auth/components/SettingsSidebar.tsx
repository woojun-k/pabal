import { BackendModeBadge } from '@/shared/components/BackendModeBadge'
import { DetailList } from '@/shared/components/DetailList'
import { displayRole } from '@/shared/security/roles'
import { SidebarGroup, SidebarGroupContent, SidebarGroupLabel } from '@/shared/ui/sidebar'
import { useAuthStore } from '../authStore'

export function SettingsSidebar() {
  const userId = useAuthStore((state) => state.userId)
  const tenantId = useAuthStore((state) => state.tenantId)
  const roles = useAuthStore((state) => state.roles)

  return (
    <SidebarGroup>
      <SidebarGroupLabel className="justify-between">
        연결
        <BackendModeBadge />
      </SidebarGroupLabel>
      <SidebarGroupContent className="p-2">
        <DetailList
          items={[
            { label: 'User', value: userId ?? '-' },
            { label: 'Tenant', value: tenantId ?? '-' },
            { label: 'Role', value: displayRole(roles) },
          ]}
        />
      </SidebarGroupContent>
    </SidebarGroup>
  )
}

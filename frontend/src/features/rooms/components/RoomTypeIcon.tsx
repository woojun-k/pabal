import { HashIcon, UserIcon, UsersIcon } from 'lucide-react'
import type { RoomType } from '@/shared/constants/apiContract'

const icons = { CHANNEL: HashIcon, DIRECT: UserIcon, GROUP: UsersIcon } satisfies Record<RoomType, unknown>

export function RoomTypeIcon({ type }: { type: RoomType }) {
  const Icon = icons[type]
  return <Icon aria-hidden="true" className="text-muted-foreground" />
}

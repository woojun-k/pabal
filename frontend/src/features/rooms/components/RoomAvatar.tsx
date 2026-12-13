import { UserAvatar } from '@/features/users/components/UserAvatar'
import { useUser } from '@/features/users/userStore'
import type { RoomResponse, UUID } from '@/shared/types/api'
import { roomDisplayName } from '../roomName'
import { RoomTypeIcon } from './RoomTypeIcon'

/* 1:1 대화방은 상대 프로필로, 나머지는 종류 아이콘으로 보여준다 */
export function RoomAvatar({ room }: { room: RoomResponse }) {
  return room.directPartnerId ? (
    <PartnerAvatar userId={room.directPartnerId} name={roomDisplayName(room)} />
  ) : (
    <span className="flex size-8 shrink-0 items-center justify-center">
      <RoomTypeIcon type={room.type} />
    </span>
  )
}

function PartnerAvatar({ userId, name }: { userId: UUID; name: string }) {
  const partner = useUser(userId)

  return <UserAvatar name={partner?.name ?? name} imageUrl={partner?.profileImageUrl ?? null} />
}

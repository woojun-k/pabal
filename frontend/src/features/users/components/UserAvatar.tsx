import { Avatar, AvatarFallback, AvatarImage } from '@/shared/ui/avatar'

type UserAvatarProps = {
  name: string
  imageUrl: string | null
}

/* 이미지가 없거나 불러오지 못하면 이름의 첫 글자를 보여준다 */
export function UserAvatar({ name, imageUrl }: UserAvatarProps) {
  return (
    <Avatar>
      {imageUrl && <AvatarImage src={imageUrl} alt="" referrerPolicy="no-referrer" />}
      <AvatarFallback>{Array.from(name.trim())[0]?.toUpperCase()}</AvatarFallback>
    </Avatar>
  )
}

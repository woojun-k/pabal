import { env } from '@/shared/config/env'
import { Badge } from '@/shared/ui/badge'

export function BackendModeBadge() {
  return <Badge variant="outline">{env.backendMode}</Badge>
}

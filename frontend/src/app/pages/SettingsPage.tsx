import { SettingsIcon } from 'lucide-react'
import { DevAuthPanel } from '@/features/auth/components/DevAuthPanel'
import { NotificationSettingsPanel } from '@/features/notifications/components/NotificationSettingsPanel'
import { RealtimeStatusPanel } from '@/features/realtime/components/RealtimeStatusPanel'
import { PageHeader } from '@/shared/components/PageHeader'

export function SettingsPage() {
  return (
    <>
      <PageHeader title="설정" icon={<SettingsIcon aria-hidden="true" />} />
      <div className="min-h-0 flex-1 overflow-y-auto">
        <div className="mx-auto flex w-full max-w-3xl flex-col gap-4 p-4 md:p-6">
          <DevAuthPanel />
          <NotificationSettingsPanel />
          <RealtimeStatusPanel />
          {import.meta.env.PROD && (
            <a
              className="text-sm text-muted-foreground underline"
              href={`${import.meta.env.BASE_URL}THIRD-PARTY-NOTICES.txt`}
              target="_blank"
              rel="noopener noreferrer"
            >
              오픈소스 라이선스
            </a>
          )}
        </div>
      </div>
    </>
  )
}

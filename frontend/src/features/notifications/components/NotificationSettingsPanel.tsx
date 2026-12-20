import { BellOffIcon } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/shared/ui/alert'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/shared/ui/card'
import { Field, FieldContent, FieldDescription, FieldGroup, FieldLabel } from '@/shared/ui/field'
import { Switch } from '@/shared/ui/switch'
import { useNotificationSettingsStore } from '../notificationSettingsStore'
import { playSound } from '../notificationSound'

/* 켤 수 없는 상태에서는 스위치 대신 이유와 할 일을 보여준다 */
const unavailableReasons = {
  denied: {
    title: '브라우저가 이 사이트의 알림을 차단했습니다',
    description: '주소창 왼쪽의 사이트 정보 아이콘을 눌러 알림을 허용으로 바꾸면 여기서 켤 수 있습니다.',
  },
  unsupported: {
    title: '이 브라우저에서는 시스템 알림을 쓸 수 없습니다',
    description: '컴퓨터의 Chrome, Edge, Firefox, Safari로 접속하면 켤 수 있습니다.',
  },
  insecure: {
    title: '이 주소에서는 시스템 알림을 쓸 수 없습니다',
    description: '브라우저는 HTTPS 주소에서만 알림을 허용합니다. 관리자에게 HTTPS 주소를 문의하세요.',
  },
}

export function NotificationSettingsPanel() {
  const { availability, isSystemOn, isSoundOn, turnOnSystem, turnOffSystem, setSoundOn } =
    useNotificationSettingsStore()

  const handleSoundChange = (checked: boolean) => {
    setSoundOn(checked)
    if (checked) {
      void playSound()
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>알림</h2>
        </CardTitle>
        <CardDescription>이 브라우저에만 적용됩니다. Pabal을 연 탭이 있어야 알림을 받습니다.</CardDescription>
      </CardHeader>
      <CardContent>
        <FieldGroup>
          {availability === 'granted' || availability === 'default' ? (
            <Field orientation="horizontal">
              <FieldContent>
                <FieldLabel htmlFor="system-notifications">시스템 알림</FieldLabel>
                <FieldDescription>
                  {availability === 'default'
                    ? '다른 창이나 탭을 보는 동안 새 메시지를 알립니다. 켤 때 브라우저가 물으면 허용을 선택하세요.'
                    : '다른 창이나 탭을 보는 동안 새 메시지를 알립니다. 켰는데 보이지 않으면 운영체제 설정에서 브라우저 알림과 방해 금지 모드를 확인하세요.'}
                </FieldDescription>
              </FieldContent>
              <Switch
                id="system-notifications"
                checked={isSystemOn && availability === 'granted'}
                onCheckedChange={(checked) => (checked ? void turnOnSystem() : turnOffSystem())}
              />
            </Field>
          ) : (
            <Alert>
              <BellOffIcon />
              <AlertTitle>{unavailableReasons[availability].title}</AlertTitle>
              <AlertDescription>{unavailableReasons[availability].description}</AlertDescription>
            </Alert>
          )}
          <Field orientation="horizontal">
            <FieldContent>
              <FieldLabel htmlFor="notification-sound">알림 소리</FieldLabel>
              <FieldDescription>보고 있지 않은 대화에 새 메시지가 오면 짧은 소리를 냅니다.</FieldDescription>
            </FieldContent>
            <Switch id="notification-sound" checked={isSoundOn} onCheckedChange={handleSoundChange} />
          </Field>
        </FieldGroup>
      </CardContent>
    </Card>
  )
}

import { useEffect } from 'react'
import { settingsKey, useNotificationSettingsStore } from './notificationSettingsStore'
import { closeMessageNotifications } from './systemNotifications'

export function useNotificationEffects() {
  const refresh = useNotificationSettingsStore((state) => state.refresh)

  useEffect(() => {
    const listeners = new AbortController()
    const { signal } = listeners

    window.addEventListener('focus', closeMessageNotifications, { signal })

    /* 설정은 다른 탭에서, 권한은 브라우저의 사이트 설정에서 바뀔 수 있다 */
    window.addEventListener('focus', refresh, { signal })
    window.addEventListener(
      'storage',
      (event) => {
        if (event.key === settingsKey) {
          refresh()
        }
      },
      { signal },
    )
    void navigator.permissions
      ?.query({ name: 'notifications' })
      .then((status) => status.addEventListener('change', refresh, { signal }))
      .catch(() => undefined)

    return () => listeners.abort()
  }, [refresh])
}

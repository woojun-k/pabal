import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { SettingsPage } from '@/app/pages/SettingsPage'
import { SettingsSidebar } from '@/features/auth/components/SettingsSidebar'
import { ContactsRoute, ContactsSidebarRoute } from './ContactsRoute'
import { MessagesRoute, MessagesSidebarRoute, NewDirectRoute } from './MessagesRoute'
import { RootRedirect } from './RootRedirect'
import { SectionLayout } from './SectionLayout'
import { SessionGuard } from './SessionGuard'
import { SessionRuntime } from './SessionRuntime'

/* URL, 접근 조건, 본문, 사이드바의 관계는 이 표에서만 정한다.
   section마다 SectionLayout을 같은 깊이에 두어, section을 옮겨도 shell이 다시 만들어지지 않게 한다 */
export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<RootRedirect />} />
        <Route element={<SessionRuntime />}>
          <Route element={<SectionLayout section="settings" sidebar={<SettingsSidebar />} />}>
            <Route path="/settings" element={<SettingsPage />} />
          </Route>
          <Route element={<SectionLayout section="messages" sidebar={<MessagesSidebarRoute />} />}>
            <Route element={<SessionGuard />}>
              <Route path="/rooms" element={<MessagesRoute />} />
              <Route path="/rooms/:roomId" element={<MessagesRoute />} />
              <Route path="/rooms/new/:participantId" element={<NewDirectRoute />} />
            </Route>
          </Route>
          <Route element={<SectionLayout section="contacts" sidebar={<ContactsSidebarRoute />} />}>
            <Route element={<SessionGuard />}>
              <Route path="/contacts" element={<ContactsRoute />} />
            </Route>
          </Route>
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}

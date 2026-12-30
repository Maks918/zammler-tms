import { Navigate, Route, Routes } from 'react-router'

import { HOME, useAuth } from './auth/authContext'
import { AuthProvider } from './auth/AuthProvider'
import { LoginPage } from './auth/LoginPage'
import { RequireRole } from './auth/RequireRole'
import { ClientsPage } from './features/admin/ClientsPage'
import { UsersPage } from './features/admin/UsersPage'
import { ClientNewOrderPage } from './features/client/ClientNewOrderPage'
import { ClientOrderPage } from './features/client/ClientOrderPage'
import { ClientOrdersPage } from './features/client/ClientOrdersPage'
import { CourierOrderPage } from './features/courier/CourierOrderPage'
import { CourierOrdersPage } from './features/courier/CourierOrdersPage'
import { DeliverPage } from './features/courier/DeliverPage'
import { FailPage } from './features/courier/FailPage'
import { BoardPage } from './features/dispatcher/BoardPage'
import { CouriersPage } from './features/dispatcher/CouriersPage'
import { DispatcherNewOrderPage } from './features/dispatcher/DispatcherNewOrderPage'
import { DispatcherOrderPage } from './features/dispatcher/DispatcherOrderPage'
import { TrackPage } from './features/track/TrackPage'

export function App() {
  return (
    <Routes>
      {/* Outside AuthProvider: the recipient has no account */}
      <Route path="/track/:token" element={<TrackPage />} />
      <Route
        path="*"
        element={
          <AuthProvider>
            <StaffRoutes />
          </AuthProvider>
        }
      />
    </Routes>
  )
}

function StaffRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireRole role="CLIENT" />}>
        <Route path="/client/orders" element={<ClientOrdersPage />} />
        <Route path="/client/orders/new" element={<ClientNewOrderPage />} />
        <Route path="/client/orders/:id" element={<ClientOrderPage />} />
      </Route>
      <Route element={<RequireRole role="DISPATCHER" />}>
        <Route path="/dispatcher/board" element={<BoardPage />} />
        <Route path="/dispatcher/orders/new" element={<DispatcherNewOrderPage />} />
        <Route path="/dispatcher/orders/:id" element={<DispatcherOrderPage />} />
        <Route path="/dispatcher/couriers" element={<CouriersPage />} />
      </Route>
      <Route element={<RequireRole role="COURIER" />}>
        <Route path="/courier" element={<CourierOrdersPage />} />
        <Route path="/courier/orders/:id" element={<CourierOrderPage />} />
        <Route path="/courier/orders/:id/deliver" element={<DeliverPage />} />
        <Route path="/courier/orders/:id/fail" element={<FailPage />} />
      </Route>
      <Route element={<RequireRole role="ADMIN" />}>
        <Route path="/admin/users" element={<UsersPage />} />
        <Route path="/admin/clients" element={<ClientsPage />} />
      </Route>
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  )
}

function HomeRedirect() {
  const { user } = useAuth()
  return <Navigate to={user ? HOME[user.role] : '/login'} replace />
}

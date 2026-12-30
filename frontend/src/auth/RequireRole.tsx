import { Navigate, Outlet, useLocation } from 'react-router'

import type { Role } from '../api/auth'
import { AppLayout } from '../shared/AppLayout'
import { HOME, useAuth } from './authContext'

/** Route guard. It only chooses the screen: real access checks are on the server. */
export function RequireRole({ role }: { role: Role }) {
  const { user } = useAuth()
  const location = useLocation()

  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  if (user.role !== role) {
    return <Navigate to={HOME[user.role]} replace />
  }
  return (
    <AppLayout user={user}>
      <Outlet />
    </AppLayout>
  )
}

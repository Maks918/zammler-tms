import { createContext, useContext } from 'react'

import type { LoginRequest, Me, Role } from '../api/auth'

export interface Auth {
  /** null if nobody is logged in. */
  user: Me | null
  login: (body: LoginRequest) => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export function useAuth(): Auth {
  const auth = useContext(AuthContext)
  if (!auth) {
    throw new Error('useAuth must be used inside AuthProvider')
  }
  return auth
}

/** Main screen of each role. */
export const HOME: Record<Role, string> = {
  CLIENT: '/client/orders',
  DISPATCHER: '/dispatcher/board',
  COURIER: '/courier',
  ADMIN: '/admin/users',
}

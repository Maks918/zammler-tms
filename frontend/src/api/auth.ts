import { apiGet, ApiError, apiPost } from './client'

export type Role = 'ADMIN' | 'DISPATCHER' | 'CLIENT' | 'COURIER'

export interface Me {
  id: number
  email: string
  fullName: string
  role: Role
  /** Client fields are filled only for role CLIENT. */
  clientId: number | null
  clientName: string | null
  clientPickupAddress: string | null
  clientContactPhone: string | null
}

export interface LoginRequest {
  email: string
  password: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

/** null means "not logged in". Also sets the CSRF cookie that the login request needs. */
export async function fetchMe(): Promise<Me | null> {
  try {
    return await apiGet<Me>('/api/me', { quiet: true })
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) {
      return null
    }
    throw e
  }
}

export const login = (body: LoginRequest) => apiPost<Me>('/api/auth/login', body)

export const logout = () => apiPost('/api/auth/logout')

export const changePassword = (body: ChangePasswordRequest) => apiPost('/api/me/password', body)

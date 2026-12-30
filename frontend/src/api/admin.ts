import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import type { Role } from './auth'
import { apiGet, apiPost, apiPut } from './client'

export interface AdminUser {
  id: number
  email: string
  fullName: string
  phone: string | null
  role: Role
  clientId: number | null
  clientName: string | null
  active: boolean
  createdAt: string
  /** Parcels the courier has now: only this courier can finish these orders. */
  ordersInHand: number
}

export interface UserRequest {
  email: string
  fullName: string
  phone: string
  role: Role | null
  /** Only for role CLIENT, null for the others. */
  clientId: number | null
  /** Only for a new user. */
  password?: string
}

export interface AdminClient {
  id: number
  name: string
  contactPhone: string | null
  defaultPickupAddress: string | null
  createdAt: string
}

export type ClientRequest = Record<'name' | 'contactPhone' | 'defaultPickupAddress', string>

const USERS = 'admin-users'
const CLIENTS = 'admin-clients'

export function useAdminUsers() {
  return useQuery({ queryKey: [USERS], queryFn: () => apiGet<AdminUser[]>('/api/admin/users') })
}

export function useAdminClients() {
  return useQuery({ queryKey: [CLIENTS], queryFn: () => apiGet<AdminClient[]>('/api/admin/clients') })
}

/** Creates a user, or changes the one with this id. */
export function useSaveUser(id?: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UserRequest) =>
      id ? apiPut<AdminUser>(`/api/admin/users/${id}`, body) : apiPost<AdminUser>('/api/admin/users', body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: [USERS] })
      // The administrator may have changed their own name, it is in the header
      void queryClient.invalidateQueries({ queryKey: ['me'] })
    },
  })
}

export function useSetUserActive(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (active: boolean) => apiPost<AdminUser>(`/api/admin/users/${id}/${active ? 'unblock' : 'block'}`),
    onSettled: () => queryClient.invalidateQueries({ queryKey: [USERS] }),
  })
}

export function useResetPassword(id: number) {
  return useMutation({
    mutationFn: (body: { password: string }) => apiPost(`/api/admin/users/${id}/password`, body),
  })
}

/** Creates a client, or changes the one with this id. */
export function useSaveClient(id?: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: ClientRequest) =>
      id ? apiPut<AdminClient>(`/api/admin/clients/${id}`, body) : apiPost<AdminClient>('/api/admin/clients', body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: [CLIENTS] })
      // Users are shown with the name of their client
      void queryClient.invalidateQueries({ queryKey: [USERS] })
    },
  })
}

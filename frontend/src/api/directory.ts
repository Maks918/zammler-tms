import { useQuery } from '@tanstack/react-query'

import type { OrderStatus } from '../shared/status'
import { apiGet } from './client'
import { COURIERS } from './orders'

/** Lists for the dispatcher. */
export interface ClientOption {
  id: number
  name: string
  contactPhone: string | null
  defaultPickupAddress: string | null
}

/** An active courier; the numbers are orders with delivery today. */
export interface CourierLoad {
  id: number
  fullName: string
  phone: string | null
  todayTotal: number
  todayByStatus: Record<OrderStatus, number>
}

export function useClients() {
  return useQuery({ queryKey: ['clients'], queryFn: () => apiGet<ClientOption[]>('/api/clients') })
}

export function useCouriers() {
  return useQuery({ queryKey: [COURIERS], queryFn: () => apiGet<CourierLoad[]>('/api/couriers') })
}

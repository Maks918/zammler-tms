import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import type { OrderStatus } from '../shared/status'
import type { Role } from './auth'
import { apiGet, ApiError, apiPost } from './client'

/** Dates are YYYY-MM-DD, times HH:mm (Almaty), instants are ISO in UTC. */
export interface OrderListItem {
  id: number
  number: string
  status: OrderStatus
  clientId: number
  clientName: string
  recipientName: string
  recipientPhone: string
  deliveryAddress: string
  deliveryDate: string
  windowFrom: string
  windowTo: string
  courierId: number | null
  courierName: string | null
  createdAt: string
}

export interface HistoryItem {
  /** null for the creation of the order. */
  fromStatus: OrderStatus | null
  toStatus: OrderStatus
  changedAt: string
  changedByName: string
  changedByRole: Role
  reason: string | null
  comment: string | null
  courierName: string | null
}

export interface OrderDetails extends OrderListItem {
  version: number
  senderName: string
  senderPhone: string
  pickupAddress: string
  description: string
  weightKg: number | null
  comment: string | null
  deliveryCode: string
  codeAttempts: number
  attemptCount: number
  trackingToken: string
  updatedAt: string
  deliveredAt: string | null
  history: HistoryItem[]
}

export interface Page<T> {
  items: T[]
  total: number
  /** From 0. */
  page: number
  size: number
}

export interface OrderFilter {
  status?: OrderStatus
  date?: string
  clientId?: string
  courierId?: string
  search?: string
  page?: number
  size?: number
}

export interface CreateOrderRequest {
  /** Only for a dispatcher. */
  clientId?: number | null
  senderName: string
  senderPhone: string
  pickupAddress: string
  recipientName: string
  recipientPhone: string
  deliveryAddress: string
  deliveryDate: string | null
  windowFrom: string | null
  windowTo: string | null
  description: string
  weightKg: number | null
  comment: string
}

export type CancelReason = 'CLIENT_REQUEST' | 'WRONG_DATA' | 'DUPLICATE' | 'OTHER'

/** Bodies of the actions, without `version`. The key is the last part of the path. */
export interface OrderActions {
  assign: { courierId: number | null }
  unassign: object
  cancel: { reason: CancelReason | null; comment: string }
  retry: { courierId: number | null; deliveryDate: string | null }
  return: object
  'reset-code-attempts': object
}

const LIST = 'orders'
export const COURIERS = 'couriers'
const orderKey = (id: number | string) => ['order', String(id)]

/** `refetchInterval` in milliseconds: for screens that are kept open. */
export function useOrders(filter: OrderFilter, refetchInterval?: number) {
  const query = new URLSearchParams()
  for (const [name, value] of Object.entries(filter)) {
    if (value !== undefined && value !== '') {
      query.set(name, String(value))
    }
  }
  return useQuery({
    queryKey: [LIST, query.toString()],
    queryFn: () => apiGet<Page<OrderListItem>>(`/api/orders?${query}`),
    // The table does not disappear while the next page or filter is loading
    placeholderData: keepPreviousData,
    refetchInterval,
  })
}

export function useOrder(id: string) {
  return useQuery({
    queryKey: orderKey(id),
    queryFn: () => apiGet<OrderDetails>(`/api/orders/${encodeURIComponent(id)}`),
  })
}

export function useCreateOrder() {
  const refresh = useRefreshOrder()
  return useMutation({
    mutationFn: (body: CreateOrderRequest) => apiPost<OrderDetails>('/api/orders', body),
    onSuccess: refresh,
  })
}

/** Sends the version the user sees; the server rejects the action if the order has changed since then. */
export function useOrderAction<A extends keyof OrderActions>(order: OrderDetails, action: A) {
  const { id, version } = order
  const queryClient = useQueryClient()
  const refresh = useRefreshOrder()
  return useMutation({
    mutationFn: (body: OrderActions[A]) =>
      apiPost<OrderDetails>(`/api/orders/${id}/${action}`, { ...body, version }),
    onSuccess: refresh,
    onError: (error) => {
      // Someone else changed the order: show how it looks now
      if (isConflict(error)) {
        void queryClient.invalidateQueries({ queryKey: orderKey(id) })
        void queryClient.invalidateQueries({ queryKey: [LIST] })
      }
    },
  })
}

/** ORDER_CHANGED, INVALID_TRANSITION and the like: the card on the screen is out of date. */
export const isConflict = (error: unknown) => error instanceof ApiError && error.status === 409

/** The answer of an action is the new card, so there is no need to load it again. */
function useRefreshOrder() {
  const queryClient = useQueryClient()
  return (order: OrderDetails) => {
    queryClient.setQueryData(orderKey(order.id), order)
    void queryClient.invalidateQueries({ queryKey: [LIST] })
    void queryClient.invalidateQueries({ queryKey: [COURIERS] })
  }
}

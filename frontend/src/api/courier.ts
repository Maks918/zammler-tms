import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import type { OrderStatus } from '../shared/status'
import { apiGet, ApiError, apiPost } from './client'

/** Order as the courier sees it: without the delivery code. */
export interface CourierOrder {
  id: number
  number: string
  version: number
  status: OrderStatus
  senderName: string
  senderPhone: string
  pickupAddress: string
  recipientName: string
  recipientPhone: string
  deliveryAddress: string
  deliveryDate: string
  windowFrom: string
  windowTo: string
  description: string
  weightKg: number | null
  comment: string | null
  attemptCount: number
  codeAttemptsLeft: number
  deliveredAt: string | null
}

export type FailReason = 'NOT_HOME' | 'NO_ANSWER' | 'WRONG_ADDRESS' | 'REFUSED' | 'OTHER'

/** Bodies of the actions, without `version`. The key is the last part of the path. */
interface CourierActions {
  pickup: object
  deliver: { code: string }
  fail: { reason: FailReason | null; comment: string }
  returned: object
}

const LIST = 'courier-orders'
const orderKey = (id: number | string) => ['courier-order', String(id)]
const LIST_REFRESH_MS = 30_000

/** Without a date: today, as the server counts it. */
export function useCourierOrders(date?: string) {
  return useQuery({
    queryKey: [LIST, date ?? ''],
    queryFn: () => apiGet<CourierOrder[]>(`/api/courier/orders${date ? `?date=${date}` : ''}`),
    placeholderData: keepPreviousData,
    refetchInterval: LIST_REFRESH_MS,
  })
}

export function useCourierOrder(id: string) {
  return useQuery({
    queryKey: orderKey(id),
    queryFn: () => apiGet<CourierOrder>(`/api/courier/orders/${encodeURIComponent(id)}`),
  })
}

export function useCourierAction<A extends keyof CourierActions>({ id, version }: CourierOrder, action: A) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CourierActions[A]) =>
      apiPost<CourierOrder>(`/api/courier/orders/${id}/${action}`, { ...body, version }),
    onSuccess: (order) => {
      queryClient.setQueryData(orderKey(id), order)
      void queryClient.invalidateQueries({ queryKey: [LIST] })
    },
    onError: (error) => {
      // The order was changed or given to someone else, or a code attempt was spent: show how it is now
      if (error instanceof ApiError && ([404, 409].includes(error.status) || error.code === 'WRONG_CODE')) {
        void queryClient.invalidateQueries({ queryKey: orderKey(id) })
        void queryClient.invalidateQueries({ queryKey: [LIST] })
      }
    },
  })
}

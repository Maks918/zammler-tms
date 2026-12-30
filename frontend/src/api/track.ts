import { useQuery } from '@tanstack/react-query'

import type { OrderStatus } from '../shared/status'
import { apiGet } from './client'

/** Order as anyone with the link sees it. */
export interface TrackedOrder {
  number: string
  status: OrderStatus
  deliveryDate: string
  windowFrom: string
  windowTo: string
  courierName: string | null
  /** Null when nobody will ask for it any more. */
  deliveryCode: string | null
  history: { status: OrderStatus; changedAt: string }[]
}

const REFRESH_MS = 30_000

/** Quiet: the page shows the error itself, otherwise every refresh would add a notification. */
export function useTrackedOrder(token: string) {
  return useQuery({
    queryKey: ['track', token],
    queryFn: () => apiGet<TrackedOrder>(`/api/track/${encodeURIComponent(token)}`, { quiet: true }),
    refetchInterval: REFRESH_MS,
  })
}

import { useSearchParams } from 'react-router'

import type { OrderFilter } from '../../api/orders'
import { ORDER_STATUS, type OrderStatus } from '../status'

type Name = 'status' | 'date' | 'clientId' | 'courierId' | 'search' | 'page'

/** Filters of an order list live in the address, so "Back" from the card returns to the same list. */
export function useOrderListParams() {
  const [params, setParams] = useSearchParams()
  const get = (name: Name) => params.get(name) ?? undefined
  const status = get('status')
  /** From 1, as in the pagination. */
  const page = Math.max(1, Number(get('page')) || 1)

  const filter: OrderFilter = {
    status: status && status in ORDER_STATUS ? (status as OrderStatus) : undefined,
    date: get('date'),
    clientId: get('clientId'),
    courierId: get('courierId'),
    search: get('search'),
    page: page - 1,
  }

  /** A changed filter starts from the first page. */
  const set = (name: Name, value: string | null) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) {
          next.set(name, value)
        } else {
          next.delete(name)
        }
        if (name !== 'page') {
          next.delete('page')
        }
        return next
      },
      { replace: true },
    )

  return { filter, page, set, query: params.toString() }
}

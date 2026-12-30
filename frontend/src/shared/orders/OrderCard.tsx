import { Anchor, Group, Loader, Stack, Title } from '@mantine/core'
import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router'

import { type OrderDetails, useOrder } from '../../api/orders'
import { LoadError } from '../LoadError'
import { StatusBadge } from '../StatusBadge'
import { OrderHistory } from './OrderHistory'
import { OrderInfo } from './OrderInfo'
import { TrackingBlock } from './TrackingBlock'

interface Props {
  listPath: string
  listTitle: string
  /** Buttons next to the number. */
  actions: (order: OrderDetails) => ReactNode
  /** Something important about the order, above the data. */
  notice?: (order: OrderDetails) => ReactNode
}

/** The card of the order from the address (:id), common for the client and the dispatcher. */
export function OrderCard({ listPath, listTitle, actions, notice }: Props) {
  const { id = '' } = useParams()
  const location = useLocation()
  const listSearch = (location.state as { listSearch?: string } | null)?.listSearch ?? ''
  const { data: order, isPending, isError, error, refetch } = useOrder(id)

  return (
    <Stack maw={960}>
      <Anchor component={Link} to={{ pathname: listPath, search: listSearch }}>
        ← {listTitle}
      </Anchor>
      {isPending && <Loader aria-label="Загрузка" />}
      {isError && <LoadError message={error.message} onRetry={() => void refetch()} />}
      {order && !isError && (
        <>
          <Group justify="space-between">
            <Group>
              <Title order={1} size="h2">
                {order.number}
              </Title>
              <StatusBadge status={order.status} size="lg" />
            </Group>
            <Group gap="sm">{actions(order)}</Group>
          </Group>
          {notice?.(order)}
          <TrackingBlock order={order} />
          <OrderInfo order={order} />
          <OrderHistory history={order.history} />
        </>
      )}
    </Stack>
  )
}

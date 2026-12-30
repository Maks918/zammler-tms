import { Paper, Text } from '@mantine/core'
import { Link } from 'react-router'

import { useOrders } from '../../api/orders'
import type { OrderStatus } from '../../shared/status'

export const BOARD_REFRESH_MS = 30_000

interface Props {
  label: string
  color: string
  status: OrderStatus
  /** Delivery date, any if omitted. */
  date?: string
}

/** Number of orders; a click shows exactly these orders on the board. */
export function Counter({ label, color, status, date }: Props) {
  const total = useOrders({ status, date, size: 1 }, BOARD_REFRESH_MS).data?.total
  const query = new URLSearchParams(date ? { status, date } : { status })

  return (
    <Paper component={Link} to={`/dispatcher/board?${query}`} withBorder p="sm" c="inherit" td="none">
      <Text fz={28} fw={700} lh={1.1} c={total ? color : 'dimmed'}>
        {total ?? '…'}
      </Text>
      <Text size="sm">{label}</Text>
    </Paper>
  )
}

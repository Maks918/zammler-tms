import { Alert } from '@mantine/core'

import type { CourierOrder } from '../../api/courier'
import { ORDER_STATUS } from '../../shared/status'

/** For the delivery screens opened by an old link or after someone else changed the order. */
export function NotInTransit({ order }: { order: CourierOrder }) {
  return (
    <Alert color="yellow" title="Действие недоступно">
      Заказ в статусе «{ORDER_STATUS[order.status].label}».
    </Alert>
  )
}

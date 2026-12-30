import { CancelOrderButton } from '../../shared/orders/CancelOrderButton'
import { OrderCard } from '../../shared/orders/OrderCard'

export function ClientOrderPage() {
  return (
    <OrderCard
      listPath="/client/orders"
      listTitle="Мои заказы"
      actions={(order) => order.status === 'CREATED' && <CancelOrderButton order={order} />}
    />
  )
}

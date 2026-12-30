import { Anchor, Button, Group, Loader, Stack, Title } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { Link, useLocation, useParams } from 'react-router'

import { type OrderDetails, useOrder } from '../../api/orders'
import { LoadError } from '../../shared/LoadError'
import { CancelOrderModal } from '../../shared/orders/CancelOrderModal'
import { OrderHistory } from '../../shared/orders/OrderHistory'
import { OrderInfo } from '../../shared/orders/OrderInfo'
import { TrackingBlock } from '../../shared/orders/TrackingBlock'
import { StatusBadge } from '../../shared/StatusBadge'

export function ClientOrderPage() {
  const { id = '' } = useParams()
  const location = useLocation()
  const listSearch = (location.state as { listSearch?: string } | null)?.listSearch ?? ''
  const order = useOrder(id)

  return (
    <Stack maw={960}>
      <Anchor component={Link} to={{ pathname: '/client/orders', search: listSearch }}>
        ← Мои заказы
      </Anchor>
      {order.isPending && <Loader aria-label="Загрузка" />}
      {order.isError && <LoadError message={order.error.message} onRetry={() => void order.refetch()} />}
      {order.data && !order.isError && <Card order={order.data} />}
    </Stack>
  )
}

function Card({ order }: { order: OrderDetails }) {
  const [cancelOpened, cancel] = useDisclosure(false)
  return (
    <>
      <Group justify="space-between">
        <Group>
          <Title order={1} size="h2">
            {order.number}
          </Title>
          <StatusBadge status={order.status} size="lg" />
        </Group>
        {order.status === 'CREATED' && (
          <Button color="red" variant="light" onClick={cancel.open}>
            Отменить
          </Button>
        )}
      </Group>
      <TrackingBlock order={order} />
      <OrderInfo order={order} />
      <OrderHistory history={order.history} />
      <CancelOrderModal order={order} opened={cancelOpened} onClose={cancel.close} />
    </>
  )
}

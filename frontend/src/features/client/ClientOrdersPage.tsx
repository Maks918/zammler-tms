import { Button, Group, Stack, Title } from '@mantine/core'
import { Link } from 'react-router'

import { useOrders } from '../../api/orders'
import { OrderFilters } from '../../shared/orders/OrderFilters'
import { OrdersTable } from '../../shared/orders/OrdersTable'
import { useOrderListParams } from '../../shared/orders/useOrderListParams'

export function ClientOrdersPage() {
  const params = useOrderListParams()
  const orders = useOrders(params.filter)

  return (
    <Stack>
      <Group justify="space-between">
        <Title order={1} size="h2">
          Мои заказы
        </Title>
        <Button component={Link} to="/client/orders/new">
          Новая заявка
        </Button>
      </Group>
      <OrderFilters params={params} />
      <OrdersTable orders={orders} params={params} cardPath="/client/orders" />
    </Stack>
  )
}

import { Button, Group, Select, SimpleGrid, Stack, Title } from '@mantine/core'
import { Link } from 'react-router'

import { useClients, useCouriers } from '../../api/directory'
import { useOrders } from '../../api/orders'
import { today } from '../../shared/format'
import { OrderFilters } from '../../shared/orders/OrderFilters'
import { OrdersTable } from '../../shared/orders/OrdersTable'
import { useOrderListParams } from '../../shared/orders/useOrderListParams'
import { BOARD_REFRESH_MS, Counter } from './Counter'

/** All orders. The board stays open all day, so it refreshes itself. */
export function BoardPage() {
  const params = useOrderListParams()
  const orders = useOrders(params.filter, BOARD_REFRESH_MS)
  const clients = useClients()
  const couriers = useCouriers()

  return (
    <Stack>
      <Group justify="space-between">
        <Title order={1} size="h2">
          Доска заказов
        </Title>
        <Button component={Link} to="/dispatcher/orders/new">
          Новая заявка
        </Button>
      </Group>

      <SimpleGrid cols={3} maw={600} spacing="sm">
        <Counter label="Новые" color="blue" status="CREATED" />
        <Counter label="В пути" color="cyan" status="PICKED_UP" />
        <Counter label="Не вручены сегодня" color="red" status="DELIVERY_FAILED" date={today()} />
      </SimpleGrid>

      <OrderFilters params={params}>
        <Select
          label="Клиент"
          placeholder="Все"
          clearable
          searchable
          nothingFoundMessage="Не найдено"
          data={clients.data?.map((c) => ({ value: String(c.id), label: c.name })) ?? []}
          value={params.filter.clientId ?? null}
          onChange={(value) => params.set('clientId', value)}
        />
        <Select
          label="Курьер"
          placeholder="Все"
          clearable
          searchable
          nothingFoundMessage="Не найдено"
          data={couriers.data?.map((c) => ({ value: String(c.id), label: c.fullName })) ?? []}
          value={params.filter.courierId ?? null}
          onChange={(value) => params.set('courierId', value)}
        />
      </OrderFilters>

      <OrdersTable orders={orders} params={params} cardPath="/dispatcher/orders" forDispatcher />
    </Stack>
  )
}

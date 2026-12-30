import { Anchor, Loader, Stack, Title } from '@mantine/core'
import { Link, useNavigate } from 'react-router'

import { useClients } from '../../api/directory'
import { LoadError } from '../../shared/LoadError'
import { OrderForm } from '../../shared/orders/OrderForm'

/** An order that a client gave by phone. */
export function DispatcherNewOrderPage() {
  const clients = useClients()
  const navigate = useNavigate()

  return (
    <Stack maw={800}>
      <Anchor component={Link} to="/dispatcher/board">
        ← Доска заказов
      </Anchor>
      <Title order={1} size="h2">
        Новая заявка
      </Title>
      {clients.isPending && <Loader aria-label="Загрузка" />}
      {clients.isError && !clients.data && (
        <LoadError message={clients.error.message} onRetry={() => void clients.refetch()} />
      )}
      {clients.data && (
        <OrderForm
          clients={clients.data}
          onCreated={(order) => void navigate(`/dispatcher/orders/${order.id}`, { replace: true })}
        />
      )}
    </Stack>
  )
}

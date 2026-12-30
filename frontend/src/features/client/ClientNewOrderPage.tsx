import { Anchor, Stack, Title } from '@mantine/core'
import { Link, useNavigate } from 'react-router'

import { useAuth } from '../../auth/authContext'
import { formatPhone } from '../../shared/format'
import { OrderForm } from '../../shared/orders/OrderForm'

export function ClientNewOrderPage() {
  const { user } = useAuth()
  const navigate = useNavigate()

  return (
    <Stack maw={800}>
      <Anchor component={Link} to="/client/orders">
        ← Мои заказы
      </Anchor>
      <Title order={1} size="h2">
        Новая заявка
      </Title>
      <OrderForm
        sender={{
          senderName: user?.clientName ?? '',
          senderPhone: formatPhone(user?.clientContactPhone ?? ''),
          pickupAddress: user?.clientPickupAddress ?? '',
        }}
        // replace: "Back" from the new card goes to the list, not to the form that is already sent
        onCreated={(order) => void navigate(`/client/orders/${order.id}`, { replace: true })}
      />
    </Stack>
  )
}

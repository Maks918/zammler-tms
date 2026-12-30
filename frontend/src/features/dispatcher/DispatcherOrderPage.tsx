import { Alert, Button, Group } from '@mantine/core'

import { type OrderDetails, useOrderAction } from '../../api/orders'
import { CancelOrderButton } from '../../shared/orders/CancelOrderButton'
import { OrderCard } from '../../shared/orders/OrderCard'
import { CourierButton } from './CourierButton'
import { ReturnButton } from './ReturnButton'

/** Limits from §8. They only choose what to show, the server checks them itself. */
const MAX_DELIVERY_ATTEMPTS = 3
const MAX_CODE_ATTEMPTS = 5

export function DispatcherOrderPage() {
  return (
    <OrderCard
      listPath="/dispatcher/board"
      listTitle="Доска заказов"
      actions={(order) => <Actions order={order} />}
      notice={(order) => <Notice order={order} />}
    />
  )
}

function Actions({ order }: { order: OrderDetails }) {
  switch (order.status) {
    case 'CREATED':
      return (
        <>
          <CourierButton order={order} action="assign" label="Назначить курьера" />
          <CancelOrderButton order={order} />
        </>
      )
    case 'ASSIGNED':
      return (
        <>
          <CourierButton order={order} action="assign" label="Переназначить" />
          <UnassignButton order={order} />
          <CancelOrderButton order={order} />
        </>
      )
    case 'DELIVERY_FAILED':
      return (
        <>
          {order.attemptCount < MAX_DELIVERY_ATTEMPTS && (
            <CourierButton order={order} action="retry" label="Повторная доставка" />
          )}
          <ReturnButton order={order} />
        </>
      )
    default:
      return null
  }
}

function Notice({ order }: { order: OrderDetails }) {
  if (order.status === 'PICKED_UP' && order.codeAttempts > 0) {
    const locked = order.codeAttempts >= MAX_CODE_ATTEMPTS
    return (
      <Alert
        color={locked ? 'red' : 'yellow'}
        title={locked ? 'Вручение заблокировано' : 'Курьер вводил неверный код'}
      >
        Неверных попыток: {order.codeAttempts} из {MAX_CODE_ATTEMPTS}.
        {locked && ' Курьер не сможет вручить заказ, пока вы не сбросите попытки.'}
        <Group mt="sm">
          <ResetCodeButton order={order} />
        </Group>
      </Alert>
    )
  }
  if (order.status === 'DELIVERY_FAILED' && order.attemptCount >= MAX_DELIVERY_ATTEMPTS) {
    return (
      <Alert color="red" title="Попытки доставки исчерпаны">
        Было {order.attemptCount} неудачные попытки. Заказ можно только вернуть отправителю.
      </Alert>
    )
  }
  return null
}

function UnassignButton({ order }: { order: OrderDetails }) {
  const unassign = useOrderAction(order, 'unassign')
  return (
    <Button variant="default" onClick={() => unassign.mutate({})} loading={unassign.isPending}>
      Снять назначение
    </Button>
  )
}

function ResetCodeButton({ order }: { order: OrderDetails }) {
  const reset = useOrderAction(order, 'reset-code-attempts')
  return (
    <Button size="xs" onClick={() => reset.mutate({})} loading={reset.isPending}>
      Сбросить попытки кода
    </Button>
  )
}

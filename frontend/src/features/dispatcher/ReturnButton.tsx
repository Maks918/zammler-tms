import { Button, Group, Modal, Stack, Text } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'

import { type OrderDetails, useOrderAction } from '../../api/orders'

/** Asks first: a return cannot be turned back into a delivery. */
export function ReturnButton({ order }: { order: OrderDetails }) {
  const [opened, { open, close }] = useDisclosure(false)
  const startReturn = useOrderAction(order, 'return')

  return (
    <>
      <Button color="orange" variant="light" onClick={open}>
        Отправить на возврат
      </Button>
      <Modal
        opened={opened}
        onClose={close}
        title={`Возврат заказа ${order.number}`}
        closeButtonProps={{ 'aria-label': 'Закрыть' }}
      >
        <Stack>
          <Text>
            {order.courierName} повезёт заказ отправителю: {order.pickupAddress}. Отменить возврат нельзя.
          </Text>
          <Group justify="flex-end">
            <Button variant="default" onClick={close}>
              Не возвращать
            </Button>
            <Button
              color="orange"
              loading={startReturn.isPending}
              onClick={() => startReturn.mutate({}, { onSettled: close })}
            >
              Вернуть отправителю
            </Button>
          </Group>
        </Stack>
      </Modal>
    </>
  )
}

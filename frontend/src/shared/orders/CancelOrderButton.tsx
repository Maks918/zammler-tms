import { Button } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'

import type { OrderDetails } from '../../api/orders'
import { CancelOrderModal } from './CancelOrderModal'

export function CancelOrderButton({ order }: { order: OrderDetails }) {
  const [opened, { open, close }] = useDisclosure(false)
  return (
    <>
      <Button color="red" variant="light" onClick={open}>
        Отменить
      </Button>
      <CancelOrderModal order={order} opened={opened} onClose={close} />
    </>
  )
}

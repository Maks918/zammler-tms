import { Group, Paper, Stack, Text, TextInput } from '@mantine/core'

import type { OrderDetails } from '../../api/orders'
import { CopyLinkButton } from '../CopyLinkButton'
import type { OrderStatus } from '../status'

const CLOSED: OrderStatus[] = ['DELIVERED', 'RETURNED', 'CANCELLED']

/** What the client passes to the recipient. The code is of no use once the order is closed. */
export function TrackingBlock({ order }: { order: OrderDetails }) {
  const link = `${window.location.origin}/track/${order.trackingToken}`

  return (
    <Paper withBorder p="md">
      <Stack>
        <Group align="flex-end" gap="sm">
          <TextInput
            label="Ссылка для получателя"
            readOnly
            value={link}
            onFocus={(event) => event.currentTarget.select()}
            flex="1 1 240px"
          />
          <CopyLinkButton value={link} />
        </Group>
        {!CLOSED.includes(order.status) && (
          <div>
            <Text size="sm" fw={500}>
              Код вручения
            </Text>
            <Text fz={32} fw={700} lh={1.2} style={{ letterSpacing: 6 }}>
              {order.deliveryCode}
            </Text>
            <Text size="sm" c="dimmed">
              Получатель называет его курьеру. Код виден и по ссылке.
            </Text>
          </div>
        )}
      </Stack>
    </Paper>
  )
}

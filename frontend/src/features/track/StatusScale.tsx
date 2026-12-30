import { Box, SimpleGrid, Text } from '@mantine/core'

import { ORDER_STATUS, type OrderStatus } from '../../shared/status'

const STEPS: OrderStatus[] = ['CREATED', 'ASSIGNED', 'PICKED_UP', 'DELIVERED']

/** The way to the recipient in four steps. A failed delivery stops at the third one. */
export function StatusScale({ status }: { status: OrderStatus }) {
  const failed = status === 'DELIVERY_FAILED'
  const current = STEPS.indexOf(failed ? 'PICKED_UP' : status)
  const color = `var(--mantine-color-${failed ? 'red' : 'green'}-6)`

  return (
    <SimpleGrid component="ol" cols={4} spacing={6} m={0} p={0} style={{ listStyle: 'none' }} aria-label="Ход доставки">
      {STEPS.map((step, index) => (
        <li key={step} aria-current={index === current ? 'step' : undefined}>
          <Box h={8} bg={index <= current ? color : 'var(--mantine-color-gray-3)'} style={{ borderRadius: 4 }} />
          <Text
            size="xs"
            mt={4}
            ta="center"
            fw={index === current ? 700 : 400}
            c={index <= current ? undefined : 'dimmed'}
          >
            {ORDER_STATUS[index === current ? status : step].label}
          </Text>
        </li>
      ))}
    </SimpleGrid>
  )
}

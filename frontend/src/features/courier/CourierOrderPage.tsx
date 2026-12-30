import { Button, Group, Paper, SimpleGrid, Stack, Text, Title } from '@mantine/core'
import { notifications } from '@mantine/notifications'
import type { ReactNode } from 'react'
import { Link, useNavigate } from 'react-router'

import type { CourierOrder } from '../../api/courier'
import { formatDate, formatPhone, formatWeight, formatWindow } from '../../shared/format'
import type { OrderStatus } from '../../shared/status'
import { StatusBadge } from '../../shared/StatusBadge'
import { ConfirmActionButton } from './ConfirmActionButton'
import { ActionBar, CourierScreen, useListLink } from './CourierScreen'
import { mapLink, pointOf } from './point'

const TASK: Partial<Record<OrderStatus, string>> = {
  ASSIGNED: 'Забрать у отправителя',
  PICKED_UP: 'Доставить получателю',
  RETURNING: 'Вернуть отправителю',
}

export function CourierOrderPage() {
  return <CourierScreen back="list">{(order) => <OrderScreen order={order} />}</CourierScreen>
}

function OrderScreen({ order }: { order: CourierOrder }) {
  const point = pointOf(order)
  const task = TASK[order.status]

  return (
    <>
      <Group justify="space-between" gap="xs">
        <Title order={1} size="h3">
          {order.number}
        </Title>
        <StatusBadge status={order.status} size="lg" />
      </Group>

      <Paper withBorder p="md">
        <Text size="sm" c="dimmed">
          {task ?? (point.toSender ? 'Отправитель' : 'Получатель')}
        </Text>
        <Text fz="lg" fw={700} style={{ overflowWrap: 'anywhere' }}>
          {point.address}
        </Text>
        <Text style={{ overflowWrap: 'anywhere' }}>{point.name}</Text>
        {task && (
          <>
            <Text c="dimmed">{formatPhone(point.phone)}</Text>
            <SimpleGrid cols={2} spacing="xs" mt="sm">
              <Button component="a" href={`tel:${point.phone}`} size="md" px="xs" variant="light">
                Позвонить
              </Button>
              <Button
                component="a"
                href={mapLink(point.address)}
                target="_blank"
                rel="noreferrer"
                size="md"
                px={4}
                variant="light"
              >
                Открыть в картах
              </Button>
            </SimpleGrid>
          </>
        )}
      </Paper>

      <Paper withBorder p="md">
        <Stack gap="xs">
          <Field label="Доставка">
            {formatDate(order.deliveryDate)}, {formatWindow(order.windowFrom, order.windowTo)}
          </Field>
          <Field label="Груз">{order.description}</Field>
          {order.weightKg !== null && <Field label="Вес">{formatWeight(order.weightKg)}</Field>}
          {order.comment && <Field label="Комментарий">{order.comment}</Field>}
          {order.attemptCount > 0 && <Field label="Неудачных попыток">{order.attemptCount}</Field>}
        </Stack>
      </Paper>

      <NextAction order={order} />
    </>
  )
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <Text size="xs" c="dimmed">
        {label}
      </Text>
      <Text style={{ overflowWrap: 'anywhere', whiteSpace: 'pre-line' }}>{children}</Text>
    </div>
  )
}

function NextAction({ order }: { order: CourierOrder }) {
  const navigate = useNavigate()
  const list = useListLink()

  switch (order.status) {
    case 'ASSIGNED':
      return (
        <ActionBar>
          <ConfirmActionButton
            key="pickup"
            order={order}
            action="pickup"
            label="Забрал"
            question={`Забрали заказ ${order.number}?`}
          />
        </ActionBar>
      )
    case 'PICKED_UP':
      return (
        <ActionBar>
          <Button component={Link} to={`/courier/orders/${order.id}/deliver`} state={list.state} size="xl" fullWidth>
            Вручить
          </Button>
          <Button
            component={Link}
            to={`/courier/orders/${order.id}/fail`}
            state={list.state}
            size="md"
            color="red"
            variant="subtle"
            fullWidth
          >
            Не удалось вручить
          </Button>
        </ActionBar>
      )
    case 'RETURNING':
      return (
        <ActionBar>
          <ConfirmActionButton
            key="returned"
            order={order}
            action="returned"
            label="Вернул отправителю"
            question={`Вернули заказ ${order.number} отправителю?`}
            onDone={() => {
              notifications.show({ color: 'green', message: `Заказ ${order.number} возвращён` })
              void navigate(list.to)
            }}
          />
        </ActionBar>
      )
    default:
      return null
  }
}

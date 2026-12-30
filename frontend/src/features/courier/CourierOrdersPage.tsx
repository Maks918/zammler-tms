import { ActionIcon, Badge, Button, Group, Loader, Paper, Stack, Text, Title } from '@mantine/core'
import { DatePickerInput } from '@mantine/dates'
import { Link, useSearchParams } from 'react-router'

import { type CourierOrder, useCourierOrders } from '../../api/courier'
import { addDays, formatDate, formatWindow, today } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import type { OrderStatus } from '../../shared/status'
import { StatusBadge } from '../../shared/StatusBadge'
import { CourierColumn } from './CourierScreen'
import { pointOf } from './point'

const GROUPS: { title: string; statuses: OrderStatus[]; closed?: boolean }[] = [
  { title: 'Забрать', statuses: ['ASSIGNED'] },
  { title: 'Доставить', statuses: ['PICKED_UP'] },
  { title: 'Вернуть', statuses: ['RETURNING'] },
  { title: 'Завершённые', statuses: ['DELIVERED', 'DELIVERY_FAILED', 'RETURNED', 'CANCELLED'], closed: true },
]

export function CourierOrdersPage() {
  const [params, setParams] = useSearchParams()
  // Without a date in the address it is today, also after midnight
  const chosen = params.get('date') ?? undefined
  const date = chosen ?? today()
  const orders = useCourierOrders(chosen)

  const setDate = (value: string | null) =>
    setParams(value && value !== today() ? { date: value } : {}, { replace: true })

  return (
    <CourierColumn>
      <Title order={1} size="h2">
        Мои заказы
      </Title>
      <Group gap="xs" wrap="nowrap">
        <ActionIcon size={44} variant="default" aria-label="День раньше" onClick={() => setDate(addDays(date, -1))}>
          ‹
        </ActionIcon>
        <DatePickerInput
          aria-label="Дата"
          size="md"
          flex={1}
          valueFormat="DD.MM.YYYY"
          value={date}
          onChange={setDate}
          styles={{ input: { textAlign: 'center' } }}
        />
        <ActionIcon size={44} variant="default" aria-label="День позже" onClick={() => setDate(addDays(date, 1))}>
          ›
        </ActionIcon>
        {date !== today() && (
          <Button size="md" px="sm" variant="light" onClick={() => setDate(null)}>
            Сегодня
          </Button>
        )}
      </Group>

      {orders.isPending && <Loader aria-label="Загрузка" />}
      {orders.isError && <LoadError message={orders.error.message} onRetry={() => void orders.refetch()} />}
      {orders.data && !orders.isError && (
        <>
          {orders.data.length === 0 && <Text c="dimmed">На эту дату заказов нет</Text>}
          {GROUPS.map(({ title, statuses, closed }) => {
            const items = orders.data.filter((order) => statuses.includes(order.status))
            return (
              items.length > 0 && (
                <Stack key={title} component="section" gap="xs" opacity={closed ? 0.65 : 1}>
                  <Title order={2} size="h4">
                    {title} ({items.length})
                  </Title>
                  {items.map((order) => (
                    <OrderTile key={order.id} order={order} date={date} listSearch={params.toString()} />
                  ))}
                </Stack>
              )
            )
          })}
        </>
      )}
    </CourierColumn>
  )
}

function OrderTile({ order, date, listSearch }: { order: CourierOrder; date: string; listSearch: string }) {
  const { address, name } = pointOf(order)
  return (
    <Paper
      component={Link}
      to={`/courier/orders/${order.id}`}
      state={{ listSearch }}
      withBorder
      p="md"
      c="inherit"
      td="none"
    >
      <Group justify="space-between" gap="xs">
        <Text fw={700}>{formatWindow(order.windowFrom, order.windowTo)}</Text>
        <StatusBadge status={order.status} />
      </Group>
      {order.deliveryDate < date && (
        <Badge color="red" tt="none" mt={4}>
          Просрочен, {formatDate(order.deliveryDate)}
        </Badge>
      )}
      <Text mt={4} style={{ overflowWrap: 'anywhere' }}>
        {address}
      </Text>
      <Text size="sm" c="dimmed" style={{ overflowWrap: 'anywhere' }}>
        {name}
      </Text>
    </Paper>
  )
}

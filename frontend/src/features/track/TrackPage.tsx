import { Alert, Container, Group, Loader, Paper, Stack, Text, Timeline, Title } from '@mantine/core'
import { useParams } from 'react-router'

import { ApiError } from '../../api/client'
import { type TrackedOrder, useTrackedOrder } from '../../api/track'
import { formatDate, formatDateTime, formatWindow } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ORDER_STATUS, type OrderStatus } from '../../shared/status'
import { StatusBadge } from '../../shared/StatusBadge'
import { StatusScale } from './StatusScale'

/** What the status means for the recipient. */
const EXPLANATION: Record<OrderStatus, string> = {
  CREATED: 'Заказ принят, скоро назначим курьера.',
  ASSIGNED: 'Курьер скоро заберёт заказ у отправителя.',
  PICKED_UP: 'Курьер везёт ваш заказ.',
  DELIVERED: 'Заказ вручён. Спасибо!',
  DELIVERY_FAILED: 'Не удалось вручить заказ. Диспетчер решит, когда привезти его снова или вернуть отправителю.',
  RETURNING: 'Доставки не будет: заказ возвращается отправителю. По вопросам обратитесь к отправителю.',
  RETURNED: 'Доставки не будет: заказ вернули отправителю. По вопросам обратитесь к отправителю.',
  CANCELLED: 'Доставки не будет: заказ отменён. По вопросам обратитесь к отправителю.',
}

const WITHOUT_DELIVERY: OrderStatus[] = ['RETURNING', 'RETURNED', 'CANCELLED']

/** Public page: no login, no common header. */
export function TrackPage() {
  const { token = '' } = useParams()
  const { data: order, error, refetch } = useTrackedOrder(token)

  return (
    <Container component="main" size={480} px="md" py="md">
      <Stack>
        <Text fw={700}>Доставка</Text>
        {/* If a refresh fails, the last known state is still useful */}
        {order ? (
          <>
            {error && (
              <Text size="sm" c="red">
                Нет связи, данные могли устареть
              </Text>
            )}
            <Tracking order={order} />
          </>
        ) : error instanceof ApiError && error.status === 404 ? (
          <Alert color="red" title={error.message}>
            Проверьте ссылку: возможно, она скопирована не полностью.
          </Alert>
        ) : error ? (
          <LoadError message={error.message} onRetry={() => void refetch()} />
        ) : (
          <Loader aria-label="Загрузка" />
        )}
      </Stack>
    </Container>
  )
}

function Tracking({ order }: { order: TrackedOrder }) {
  const { status, history } = order
  return (
    <>
      <Group justify="space-between" gap="xs">
        <Title order={1} size="h3">
          {order.number}
        </Title>
        <StatusBadge status={status} size="lg" />
      </Group>
      {!WITHOUT_DELIVERY.includes(status) && <StatusScale status={status} />}
      <Text fz="lg">{EXPLANATION[status]}</Text>

      {order.deliveryCode && (
        <Paper withBorder p="md" ta="center">
          <Text fw={500}>Код вручения</Text>
          {/* The padding balances the space after the last digit */}
          <Text fz={56} fw={700} lh={1.2} pl={12} style={{ letterSpacing: 12 }}>
            {order.deliveryCode}
          </Text>
          <Text size="sm" c="dimmed">
            Назовите курьеру при получении
          </Text>
        </Paper>
      )}

      <Paper withBorder p="md">
        <Text size="sm" c="dimmed">
          Дата и время доставки
        </Text>
        <Text fw={700}>
          {formatDate(order.deliveryDate)}, {formatWindow(order.windowFrom, order.windowTo)}
        </Text>
        {order.courierName && (
          <>
            <Text size="sm" c="dimmed" mt="xs">
              Курьер
            </Text>
            <Text fw={700}>{order.courierName}</Text>
          </>
        )}
      </Paper>

      <Paper withBorder p="md">
        <Title order={2} size="h4" mb="md">
          История
        </Title>
        <Timeline active={history.length} bulletSize={16} lineWidth={2}>
          {history.map((row, index) => (
            // Rows are only added to the end, so the index is a stable key
            <Timeline.Item key={index} title={title(history, index)} color={ORDER_STATUS[row.status].color}>
              <Text size="sm" c="dimmed">
                {formatDateTime(row.changedAt)}
              </Text>
            </Timeline.Item>
          ))}
        </Timeline>
      </Paper>
    </>
  )
}

/** Usually the status; a step back or a second try gets its own name. */
function title(history: TrackedOrder['history'], index: number) {
  const { status } = history[index]
  if (status === 'CREATED' && index > 0) {
    return 'Назначение снято'
  }
  if (status === 'ASSIGNED' && history[index - 1]?.status === 'DELIVERY_FAILED') {
    return 'Повторная доставка'
  }
  return ORDER_STATUS[status].label
}

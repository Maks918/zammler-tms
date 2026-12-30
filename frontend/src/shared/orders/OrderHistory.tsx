import { Paper, Text, Timeline, Title } from '@mantine/core'

import type { Role } from '../../api/auth'
import type { HistoryItem } from '../../api/orders'
import { formatDateTime } from '../format'
import { reasonLabel } from '../reasons'
import { ORDER_STATUS } from '../status'

const ROLE: Record<Role, string> = {
  ADMIN: 'администратор',
  DISPATCHER: 'диспетчер',
  CLIENT: 'клиент',
  COURIER: 'курьер',
}

export function OrderHistory({ history }: { history: HistoryItem[] }) {
  return (
    <Paper withBorder p="md">
      <Title order={2} size="h4" mb="md">
        История
      </Title>
      <Timeline active={history.length} bulletSize={16} lineWidth={2}>
        {history.map((row, index) => (
          // Rows are only added to the end, so the index is a stable key
          <Timeline.Item key={index} title={title(row)} color={ORDER_STATUS[row.toStatus].color}>
            <Text size="sm" c="dimmed">
              {formatDateTime(row.changedAt)}, {row.changedByName} ({ROLE[row.changedByRole]})
            </Text>
            {row.courierName && row.changedByRole !== 'COURIER' && (
              <Text size="sm">Курьер: {row.courierName}</Text>
            )}
            {row.reason && row.fromStatus !== row.toStatus && (
              <Text size="sm">Причина: {reasonLabel(row.reason)}</Text>
            )}
            {row.comment && (
              <Text size="sm" style={{ overflowWrap: 'anywhere', whiteSpace: 'pre-line' }}>
                Комментарий: {row.comment}
              </Text>
            )}
          </Timeline.Item>
        ))}
      </Timeline>
    </Paper>
  )
}

/** Usually the new status; rows that would look the same as an earlier one get their own name. */
function title({ fromStatus, toStatus }: HistoryItem) {
  if (fromStatus === 'ASSIGNED' && toStatus === 'ASSIGNED') {
    return 'Назначен другой курьер'
  }
  if (fromStatus === 'ASSIGNED' && toStatus === 'CREATED') {
    return 'Назначение снято'
  }
  if (fromStatus === 'DELIVERY_FAILED' && toStatus === 'ASSIGNED') {
    return 'Повторная доставка'
  }
  if (fromStatus === 'PICKED_UP' && toStatus === 'PICKED_UP') {
    return 'Сброшены попытки ввода кода'
  }
  return ORDER_STATUS[toStatus].label
}

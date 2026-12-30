import { Anchor, Loader, Stack, Table, Text, Title } from '@mantine/core'
import { Link } from 'react-router'

import { type CourierLoad, useCouriers } from '../../api/directory'
import { formatDate, formatPhone, today } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ORDER_STATUS, type OrderStatus } from '../../shared/status'

const STATUSES = Object.keys(ORDER_STATUS) as OrderStatus[]

export function CouriersPage() {
  const couriers = useCouriers()
  return (
    <Stack>
      <div>
        <Title order={1} size="h2">
          Курьеры
        </Title>
        <Text c="dimmed">Заказы с доставкой сегодня, {formatDate(today())}</Text>
      </div>
      {couriers.isPending && <Loader aria-label="Загрузка" />}
      {couriers.isError && <LoadError message={couriers.error.message} onRetry={() => void couriers.refetch()} />}
      {couriers.data?.length === 0 && <Text c="dimmed">Активных курьеров нет</Text>}
      {couriers.data && couriers.data.length > 0 && <CouriersTable couriers={couriers.data} />}
    </Stack>
  )
}

function CouriersTable({ couriers }: { couriers: CourierLoad[] }) {
  return (
    <Table.ScrollContainer minWidth={1050}>
      <Table verticalSpacing="sm">
        <Table.Thead>
          <Table.Tr>
            <Table.Th>Курьер</Table.Th>
            <Table.Th>Телефон</Table.Th>
            <Table.Th ta="center">Всего</Table.Th>
            {STATUSES.map((status) => (
              <Table.Th key={status} ta="center">
                {ORDER_STATUS[status].label}
              </Table.Th>
            ))}
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {couriers.map((courier) => (
            <Table.Tr key={courier.id}>
              <Table.Td>
                <Anchor component={Link} to={`/dispatcher/board?courierId=${courier.id}&date=${today()}`}>
                  {courier.fullName}
                </Anchor>
              </Table.Td>
              <Table.Td style={{ whiteSpace: 'nowrap' }}>
                {courier.phone && (
                  <Anchor href={`tel:${courier.phone}`} c="inherit">
                    {formatPhone(courier.phone)}
                  </Anchor>
                )}
              </Table.Td>
              <Table.Td ta="center" fw={700}>
                {courier.todayTotal}
              </Table.Td>
              {STATUSES.map((status) => (
                <Table.Td key={status} ta="center" c={courier.todayByStatus[status] ? undefined : 'dimmed'}>
                  {courier.todayByStatus[status]}
                </Table.Td>
              ))}
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Table.ScrollContainer>
  )
}

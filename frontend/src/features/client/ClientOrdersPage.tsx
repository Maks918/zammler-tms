import { Anchor, Button, Group, Loader, Pagination, Select, Stack, Table, Text, TextInput, Title } from '@mantine/core'
import { useDebouncedCallback } from '@mantine/hooks'
import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'

import { type OrderListItem, useOrders } from '../../api/orders'
import { DateField } from '../../shared/DateField'
import { formatDate, formatWindow } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ORDER_STATUS, type OrderStatus } from '../../shared/status'
import { StatusBadge } from '../../shared/StatusBadge'

const STATUS_OPTIONS = Object.entries(ORDER_STATUS).map(([value, { label }]) => ({ value, label }))

/** Filters live in the address, so "Back" from the card returns to the same list. */
export function ClientOrdersPage() {
  const [params, setParams] = useSearchParams()
  const status = params.get('status')
  const date = params.get('date')
  const search = params.get('search') ?? ''
  const page = Math.max(1, Number(params.get('page')) || 1)

  const orders = useOrders({
    status: status && status in ORDER_STATUS ? (status as OrderStatus) : undefined,
    date: date ?? undefined,
    search,
    page: page - 1,
  })

  const setParam = (name: string, value: string | null) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) {
          next.set(name, value)
        } else {
          next.delete(name)
        }
        if (name !== 'page') {
          next.delete('page')
        }
        return next
      },
      { replace: true },
    )

  const pages = orders.data ? Math.ceil(orders.data.total / orders.data.size) : 0

  return (
    <Stack>
      <Group justify="space-between">
        <Title order={1} size="h2">
          Мои заказы
        </Title>
        <Button component={Link} to="/client/orders/new">
          Новая заявка
        </Button>
      </Group>

      <Group align="flex-end">
        <SearchInput initial={search} onSearch={(value) => setParam('search', value)} />
        <Select
          label="Статус"
          placeholder="Все"
          clearable
          data={STATUS_OPTIONS}
          value={status}
          onChange={(value) => setParam('status', value)}
        />
        <DateField
          label="Дата доставки"
          placeholder="Любая"
          clearable
          value={date}
          onChange={(value) => setParam('date', value)}
        />
      </Group>

      {orders.isPending && <Loader aria-label="Загрузка" />}
      {orders.isError && <LoadError message={orders.error.message} onRetry={() => void orders.refetch()} />}
      {orders.data && !orders.isError && (
        <>
          <OrdersTable items={orders.data.items} listSearch={params.toString()} />
          {pages > 1 && (
            <Pagination total={pages} value={page} onChange={(value) => setParam('page', String(value))} />
          )}
        </>
      )}
    </Stack>
  )
}

function SearchInput({ initial, onSearch }: { initial: string; onSearch: (value: string) => void }) {
  const [value, setValue] = useState(initial)
  const searchLater = useDebouncedCallback(onSearch, 300)
  return (
    <TextInput
      label="Поиск"
      placeholder="Номер или телефон получателя"
      type="search"
      miw={270}
      value={value}
      onChange={(event) => {
        setValue(event.currentTarget.value)
        searchLater(event.currentTarget.value.trim())
      }}
    />
  )
}

function OrdersTable({ items, listSearch }: { items: OrderListItem[]; listSearch: string }) {
  const navigate = useNavigate()
  if (items.length === 0) {
    return <Text c="dimmed">Заказов не найдено</Text>
  }
  return (
    <Table.ScrollContainer minWidth={760}>
      <Table highlightOnHover verticalSpacing="sm">
        <Table.Thead>
          <Table.Tr>
            <Table.Th>Номер</Table.Th>
            <Table.Th>Получатель</Table.Th>
            <Table.Th>Адрес</Table.Th>
            <Table.Th>Дата и окно</Table.Th>
            <Table.Th>Статус</Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {items.map((order) => (
            <Table.Tr
              key={order.id}
              style={{ cursor: 'pointer' }}
              onClick={() => void navigate(`/client/orders/${order.id}`, { state: { listSearch } })}
            >
              <Table.Td style={{ whiteSpace: 'nowrap' }}>
                {/* A real link for the keyboard and for opening in a new tab */}
                <Anchor
                  component={Link}
                  to={`/client/orders/${order.id}`}
                  state={{ listSearch }}
                  onClick={(event) => event.stopPropagation()}
                >
                  {order.number}
                </Anchor>
              </Table.Td>
              <Table.Td>{order.recipientName}</Table.Td>
              <Table.Td>{order.deliveryAddress}</Table.Td>
              <Table.Td style={{ whiteSpace: 'nowrap' }}>
                {formatDate(order.deliveryDate)}, {formatWindow(order.windowFrom, order.windowTo)}
              </Table.Td>
              <Table.Td>
                <StatusBadge status={order.status} />
              </Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Table.ScrollContainer>
  )
}

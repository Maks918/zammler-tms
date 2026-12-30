import { Anchor, Loader, Pagination, Table, Text } from '@mantine/core'
import type { UseQueryResult } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router'

import type { OrderListItem, Page } from '../../api/orders'
import { formatDate, formatWindow } from '../format'
import { LoadError } from '../LoadError'
import type { OrderStatus } from '../status'
import { StatusBadge } from '../StatusBadge'
import type { useOrderListParams } from './useOrderListParams'

/** Orders that wait for the dispatcher. */
const HIGHLIGHT: Partial<Record<OrderStatus, string>> = {
  CREATED: 'var(--mantine-color-blue-light)',
  DELIVERY_FAILED: 'var(--mantine-color-red-light)',
}

interface Props {
  orders: UseQueryResult<Page<OrderListItem>>
  params: ReturnType<typeof useOrderListParams>
  /** The card is at `${cardPath}/${id}`. */
  cardPath: string
  /** Adds the client and the courier and highlights orders that wait for an action. */
  forDispatcher?: boolean
}

export function OrdersTable({ orders, params, cardPath, forDispatcher = false }: Props) {
  const navigate = useNavigate()

  if (orders.isPending) {
    return <Loader aria-label="Загрузка" />
  }
  if (orders.isError) {
    return <LoadError message={orders.error.message} onRetry={() => void orders.refetch()} />
  }
  const { items, total, size } = orders.data
  const pages = Math.ceil(total / size)
  const state = { listSearch: params.query }

  return (
    <>
      {items.length === 0 && <Text c="dimmed">Заказов не найдено</Text>}
      {items.length > 0 && (
        <Table.ScrollContainer minWidth={forDispatcher ? 1050 : 760}>
          <Table highlightOnHover={!forDispatcher} verticalSpacing="sm">
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Номер</Table.Th>
                {forDispatcher && <Table.Th>Клиент</Table.Th>}
                <Table.Th>Получатель</Table.Th>
                <Table.Th>Адрес</Table.Th>
                <Table.Th>Дата и окно</Table.Th>
                {forDispatcher && <Table.Th>Курьер</Table.Th>}
                <Table.Th>Статус</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {items.map((order) => (
                <Table.Tr
                  key={order.id}
                  bg={forDispatcher ? HIGHLIGHT[order.status] : undefined}
                  style={{ cursor: 'pointer' }}
                  onClick={() => void navigate(`${cardPath}/${order.id}`, { state })}
                >
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>
                    {/* A real link for the keyboard and for opening in a new tab */}
                    <Anchor
                      component={Link}
                      to={`${cardPath}/${order.id}`}
                      state={state}
                      onClick={(event) => event.stopPropagation()}
                    >
                      {order.number}
                    </Anchor>
                  </Table.Td>
                  {forDispatcher && <Table.Td>{order.clientName}</Table.Td>}
                  <Table.Td>{order.recipientName}</Table.Td>
                  <Table.Td>{order.deliveryAddress}</Table.Td>
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>
                    {formatDate(order.deliveryDate)}, {formatWindow(order.windowFrom, order.windowTo)}
                  </Table.Td>
                  {forDispatcher && <Table.Td>{order.courierName ?? '—'}</Table.Td>}
                  <Table.Td>
                    <StatusBadge status={order.status} />
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}
      {pages > 1 && (
        <Pagination total={pages} value={params.page} onChange={(page) => params.set('page', String(page))} />
      )}
    </>
  )
}

export type OrderStatus =
  | 'CREATED'
  | 'ASSIGNED'
  | 'PICKED_UP'
  | 'DELIVERED'
  | 'DELIVERY_FAILED'
  | 'RETURNING'
  | 'RETURNED'
  | 'CANCELLED'

/** Labels from docs/requirements.md §5. `color` is a Mantine color name or a CSS color. */
export const ORDER_STATUS: Record<OrderStatus, { label: string; color: string }> = {
  CREATED: { label: 'Новый', color: 'blue' },
  ASSIGNED: { label: 'Назначен курьер', color: 'violet' },
  PICKED_UP: { label: 'В пути', color: 'cyan' },
  DELIVERED: { label: 'Доставлен', color: 'green' },
  DELIVERY_FAILED: { label: 'Не вручён', color: 'red' },
  RETURNING: { label: 'Возврат', color: 'orange' },
  RETURNED: { label: 'Возвращён', color: '#8a7565' },
  CANCELLED: { label: 'Отменён', color: 'gray' },
}

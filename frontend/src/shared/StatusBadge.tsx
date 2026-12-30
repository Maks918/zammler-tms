import { Badge, type BadgeProps } from '@mantine/core'

import { ORDER_STATUS, type OrderStatus } from './status'

export function StatusBadge({ status, ...props }: { status: OrderStatus } & BadgeProps) {
  const { label, color } = ORDER_STATUS[status]
  return (
    <Badge color={color} variant="light" tt="none" {...props}>
      {label}
    </Badge>
  )
}

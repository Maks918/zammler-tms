import { Paper, SimpleGrid, Stack, Text, Title } from '@mantine/core'
import type { ReactNode } from 'react'

import type { OrderDetails } from '../../api/orders'
import { formatDate, formatDateTime, formatPhone, formatWeight, formatWindow } from '../format'

/** All data of the order, common for the client and the dispatcher. */
export function OrderInfo({ order }: { order: OrderDetails }) {
  return (
    <SimpleGrid cols={{ base: 1, sm: 2 }}>
      <Section title="Откуда">
        <Field label="Отправитель">{order.senderName}</Field>
        <Field label="Телефон">{formatPhone(order.senderPhone)}</Field>
        <Field label="Адрес забора">{order.pickupAddress}</Field>
      </Section>
      <Section title="Куда">
        <Field label="Получатель">{order.recipientName}</Field>
        <Field label="Телефон">{formatPhone(order.recipientPhone)}</Field>
        <Field label="Адрес доставки">{order.deliveryAddress}</Field>
      </Section>
      <Section title="Доставка">
        <Field label="Дата и окно">
          {formatDate(order.deliveryDate)}, {formatWindow(order.windowFrom, order.windowTo)}
        </Field>
        <Field label="Курьер">{order.courierName ?? 'Не назначен'}</Field>
        {order.attemptCount > 0 && <Field label="Неудачных попыток">{order.attemptCount}</Field>}
        {order.deliveredAt && <Field label="Доставлен">{formatDateTime(order.deliveredAt)}</Field>}
      </Section>
      <Section title="Груз">
        <Field label="Описание">{order.description}</Field>
        {order.weightKg !== null && <Field label="Вес">{formatWeight(order.weightKg)}</Field>}
        {order.comment && <Field label="Комментарий">{order.comment}</Field>}
        <Field label="Клиент">{order.clientName}</Field>
      </Section>
    </SimpleGrid>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Paper withBorder p="md">
      <Title order={2} size="h4" mb="sm">
        {title}
      </Title>
      <Stack gap="xs">{children}</Stack>
    </Paper>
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

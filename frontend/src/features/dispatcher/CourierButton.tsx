import { Button, Loader, Modal, Radio, Stack, Text } from '@mantine/core'
import { useForm } from '@mantine/form'
import { useDisclosure } from '@mantine/hooks'

import { type CourierLoad, useCouriers } from '../../api/directory'
import { toFormErrors } from '../../api/formErrors'
import { isConflict, type OrderDetails, useOrderAction } from '../../api/orders'
import { DateField } from '../../shared/DateField'
import { today } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { orderRules } from '../../shared/orders/orderRules'
import { ORDER_STATUS, type OrderStatus } from '../../shared/status'

interface Props {
  order: OrderDetails
  /** retry also asks for the new date. */
  action: 'assign' | 'retry'
  label: string
}

export function CourierButton({ order, action, label }: Props) {
  const [opened, { open, close }] = useDisclosure(false)
  return (
    <>
      <Button onClick={open}>{label}</Button>
      <Modal
        opened={opened}
        onClose={close}
        title={`${label}: ${order.number}`}
        closeButtonProps={{ 'aria-label': 'Закрыть' }}
      >
        <CourierForm order={order} action={action} label={label} onClose={close} />
      </Modal>
    </>
  )
}

function CourierForm({ order, action, label, onClose }: Props & { onClose: () => void }) {
  const couriers = useCouriers()
  const send = useOrderAction(order, action)
  const form = useForm({
    // For a retry the order is usually still with the same courier
    initialValues: { courierId: action === 'retry' ? String(order.courierId) : '', deliveryDate: today() },
    validate: {
      courierId: (value) =>
        couriers.data?.some((c) => String(c.id) === value) ? null : 'Выберите активного курьера',
      deliveryDate: action === 'retry' ? orderRules.deliveryDate : undefined,
    },
  })

  const submit = form.onSubmit(({ courierId, deliveryDate }) =>
    send.mutate(action === 'retry' ? { courierId: Number(courierId), deliveryDate } : { courierId: Number(courierId) }, {
      onSuccess: onClose,
      onError: (error) => {
        form.setErrors(toFormErrors(error))
        // The order has changed, the card behind the window is being reloaded
        if (isConflict(error)) {
          onClose()
        }
      },
    }),
  )

  if (couriers.isError) {
    return <LoadError message={couriers.error.message} onRetry={() => void couriers.refetch()} />
  }
  if (!couriers.data) {
    return <Loader aria-label="Загрузка" />
  }
  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        <Radio.Group label="Курьер" withAsterisk {...form.getInputProps('courierId')}>
          <Stack gap="sm" my="xs">
            {couriers.data.map((courier) => {
              const current = action === 'assign' && courier.id === order.courierId
              return (
                <Radio
                  key={courier.id}
                  value={String(courier.id)}
                  disabled={current}
                  label={current ? `${courier.fullName} (назначен сейчас)` : courier.fullName}
                  description={loadText(courier)}
                />
              )
            })}
            {couriers.data.length === 0 && <Text c="dimmed">Активных курьеров нет</Text>}
          </Stack>
        </Radio.Group>
        {action === 'retry' && (
          <DateField
            label="Новая дата доставки"
            withAsterisk
            minDate={today()}
            {...form.getInputProps('deliveryDate')}
          />
        )}
        <Button type="submit" loading={send.isPending}>
          {label}
        </Button>
      </Stack>
    </form>
  )
}

function loadText({ todayTotal, todayByStatus }: CourierLoad) {
  if (todayTotal === 0) {
    return 'Сегодня заказов нет'
  }
  const parts = Object.entries(todayByStatus)
    .filter(([, count]) => count > 0)
    .map(([status, count]) => `${ORDER_STATUS[status as OrderStatus].label.toLowerCase()} ${count}`)
  return `Сегодня ${todayTotal}: ${parts.join(', ')}`
}

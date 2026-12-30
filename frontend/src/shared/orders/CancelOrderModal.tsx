import { Button, Modal, Radio, Stack, Textarea } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'

import { ApiError } from '../../api/client'
import { toFormErrors } from '../../api/formErrors'
import { type CancelReason, type OrderDetails, useCancelOrder } from '../../api/orders'
import { CANCEL_REASON } from '../reasons'
import { maxLength } from './orderRules'

interface Props {
  order: OrderDetails
  opened: boolean
  onClose: () => void
}

export function CancelOrderModal({ order, opened, onClose }: Props) {
  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={`Отмена заказа ${order.number}`}
      closeButtonProps={{ 'aria-label': 'Закрыть' }}
    >
      <CancelForm order={order} onClose={onClose} />
    </Modal>
  )
}

function CancelForm({ order, onClose }: Omit<Props, 'opened'>) {
  const cancel = useCancelOrder(order.id)
  const form = useForm<{ reason: CancelReason | null; comment: string }>({
    initialValues: { reason: null, comment: '' },
    validate: {
      reason: (value) => (value ? null : 'Укажите причину отмены'),
      comment: (value, { reason }) =>
        reason === 'OTHER' && !value.trim() ? 'Опишите причину в комментарии' : maxLength(1000)(value),
    },
  })

  const submit = form.onSubmit((values) =>
    cancel.mutate(
      { ...values, version: order.version },
      {
        onSuccess: () => {
          notifications.show({ color: 'green', message: `Заказ ${order.number} отменён` })
          onClose()
        },
        onError: (error) => {
          form.setErrors(toFormErrors(error))
          // The order has changed, the card behind the window is being reloaded
          if (error instanceof ApiError && error.status === 409) {
            onClose()
          }
        },
      },
    ),
  )

  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        <Radio.Group label="Причина" withAsterisk {...form.getInputProps('reason')}>
          <Stack gap="xs" mt="xs" mb="xs">
            {Object.entries(CANCEL_REASON).map(([value, label]) => (
              <Radio key={value} value={value} label={label} />
            ))}
          </Stack>
        </Radio.Group>
        <Textarea
          label="Комментарий"
          withAsterisk={form.values.reason === 'OTHER'}
          autosize
          minRows={2}
          {...form.getInputProps('comment')}
        />
        <Button type="submit" color="red" loading={cancel.isPending}>
          Отменить заказ
        </Button>
      </Stack>
    </form>
  )
}

import { Button, Group, Radio, Stack, Text, Textarea, Title } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'
import { useNavigate } from 'react-router'

import { type CourierOrder, type FailReason, useCourierAction } from '../../api/courier'
import { toFormErrors } from '../../api/formErrors'
import { maxLength } from '../../shared/orders/orderRules'
import { FAIL_REASON } from '../../shared/reasons'
import { ActionBar, CourierScreen, useListLink } from './CourierScreen'
import { NotInTransit } from './NotInTransit'

export function FailPage() {
  return <CourierScreen back="order">{(order) => <FailScreen order={order} />}</CourierScreen>
}

function FailScreen({ order }: { order: CourierOrder }) {
  const list = useListLink()
  const navigate = useNavigate()
  const fail = useCourierAction(order, 'fail')
  const form = useForm<{ reason: FailReason | null; comment: string }>({
    initialValues: { reason: null, comment: '' },
    validate: {
      reason: (value) => (value ? null : 'Укажите причину'),
      comment: (value, { reason }) =>
        reason === 'OTHER' && !value.trim() ? 'Опишите причину в комментарии' : maxLength(1000)(value),
    },
  })

  const submit = form.onSubmit(
    (values) =>
      fail.mutate(values, {
        onSuccess: () => {
          notifications.show({ color: 'green', message: `Заказ ${order.number}: отмечено «Не вручён»` })
          void navigate(list.to)
        },
        onError: (error) => form.setErrors(toFormErrors(error)),
      }),
    // On a small screen the field with the error may be behind the button
    (errors) => {
      const field = form.getInputNode(errors.reason ? 'reason' : 'comment')
      field?.focus({ preventScroll: true })
      field?.scrollIntoView({ block: 'center' })
    },
  )

  if (order.status !== 'PICKED_UP') {
    return <NotInTransit order={order} />
  }
  return (
    <form onSubmit={submit} noValidate style={{ display: 'flex', flexDirection: 'column', flex: 1 }}>
      <Stack flex={1}>
        <Title order={1} size="h2">
          Не удалось вручить
        </Title>
        <Radio.Group label="Причина" withAsterisk {...form.getInputProps('reason')}>
          <Stack gap="xs" my="xs">
            {Object.entries(FAIL_REASON).map(([value, label]) => (
              <Radio.Card key={value} value={value} withBorder p="sm" radius="md">
                <Group wrap="nowrap" gap="sm">
                  <Radio.Indicator />
                  <Text>{label}</Text>
                </Group>
              </Radio.Card>
            ))}
          </Stack>
        </Radio.Group>
        <Textarea
          label="Комментарий"
          size="md"
          withAsterisk={form.values.reason === 'OTHER'}
          autosize
          minRows={2}
          {...form.getInputProps('comment')}
        />
        <ActionBar>
          <Button type="submit" size="xl" fullWidth color="red" loading={fail.isPending}>
            Отметить «Не вручён»
          </Button>
        </ActionBar>
      </Stack>
    </form>
  )
}

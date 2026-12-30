import { Button, Fieldset, Group, NumberInput, Select, SimpleGrid, Stack, Textarea, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'

import { toFormErrors } from '../../api/formErrors'
import { type CreateOrderRequest, type OrderDetails, useCreateOrder } from '../../api/orders'
import { DateField } from '../DateField'
import { today } from '../format'
import { orderRules, WINDOW_TIMES } from './orderRules'

interface Props {
  /** Defaults from the client profile. */
  sender: Pick<CreateOrderRequest, 'senderName' | 'senderPhone' | 'pickupAddress'>
  onCreated: (order: OrderDetails) => void
}

export function OrderForm({ sender, onCreated }: Props) {
  const create = useCreateOrder()
  const form = useForm<CreateOrderRequest>({
    initialValues: {
      ...sender,
      recipientName: '',
      recipientPhone: '',
      deliveryAddress: '',
      deliveryDate: today(),
      windowFrom: null,
      windowTo: null,
      description: '',
      weightKg: null,
      comment: '',
    },
    validate: orderRules,
  })

  const submit = (values: CreateOrderRequest) =>
    create.mutate(values, {
      onSuccess: onCreated,
      onError: (error) => form.setErrors(toFormErrors(error)),
    })

  return (
    <form onSubmit={form.onSubmit(submit)} noValidate>
      <Stack>
        <Fieldset legend="Откуда забрать">
          <Stack gap="sm">
            <SimpleGrid cols={{ base: 1, sm: 2 }}>
              <TextInput label="Имя отправителя" withAsterisk {...form.getInputProps('senderName')} />
              <PhoneInput label="Телефон отправителя" {...form.getInputProps('senderPhone')} />
            </SimpleGrid>
            <TextInput label="Адрес забора" withAsterisk {...form.getInputProps('pickupAddress')} />
          </Stack>
        </Fieldset>

        <Fieldset legend="Кому доставить">
          <Stack gap="sm">
            <SimpleGrid cols={{ base: 1, sm: 2 }}>
              <TextInput label="Имя получателя" withAsterisk {...form.getInputProps('recipientName')} />
              <PhoneInput label="Телефон получателя" {...form.getInputProps('recipientPhone')} />
            </SimpleGrid>
            <TextInput label="Адрес доставки" withAsterisk {...form.getInputProps('deliveryAddress')} />
            <SimpleGrid cols={{ base: 1, sm: 3 }}>
              <DateField
                label="Дата доставки"
                withAsterisk
                minDate={today()}
                {...form.getInputProps('deliveryDate')}
              />
              <Select
                label="Окно с"
                withAsterisk
                placeholder="чч:мм"
                data={WINDOW_TIMES.slice(0, -2)}
                {...form.getInputProps('windowFrom')}
              />
              <Select
                label="Окно до"
                withAsterisk
                placeholder="чч:мм"
                data={WINDOW_TIMES.slice(2)}
                {...form.getInputProps('windowTo')}
              />
            </SimpleGrid>
          </Stack>
        </Fieldset>

        <Fieldset legend="Груз">
          <Stack gap="sm">
            <TextInput label="Что везём" withAsterisk {...form.getInputProps('description')} />
            <NumberInput
              label="Вес, кг"
              placeholder="Необязательно"
              maw={200}
              hideControls
              allowNegative={false}
              decimalScale={2}
              decimalSeparator=","
              allowedDecimalSeparators={[',', '.']}
              {...form.getInputProps('weightKg')}
              value={form.values.weightKg ?? ''}
              onChange={(value) => form.setFieldValue('weightKg', value === '' ? null : Number(value))}
            />
            <Textarea
              label="Комментарий"
              placeholder="Например, домофон или как пройти"
              autosize
              minRows={2}
              {...form.getInputProps('comment')}
            />
          </Stack>
        </Fieldset>

        <Group justify="flex-end">
          <Button type="submit" size="md" loading={create.isPending}>
            Создать заявку
          </Button>
        </Group>
      </Stack>
    </form>
  )
}

function PhoneInput(props: React.ComponentProps<typeof TextInput>) {
  return <TextInput type="tel" withAsterisk placeholder="8 777 123 45 67" {...props} />
}

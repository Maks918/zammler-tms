import { Button, Stack, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'

import { type AdminClient, type ClientRequest, useSaveClient } from '../../api/admin'
import { toFormErrors } from '../../api/formErrors'
import { formatPhone } from '../../shared/format'
import { maxLength, optionalPhone, required } from '../../shared/rules'

/** Without `client` creates a new one. */
export function ClientForm({ client, onDone }: { client?: AdminClient; onDone: () => void }) {
  const save = useSaveClient(client?.id)
  const form = useForm<ClientRequest>({
    initialValues: {
      name: client?.name ?? '',
      contactPhone: formatPhone(client?.contactPhone ?? ''),
      defaultPickupAddress: client?.defaultPickupAddress ?? '',
    },
    validate: {
      name: required('Укажите название', 200),
      contactPhone: optionalPhone,
      defaultPickupAddress: maxLength(500),
    },
  })

  const submit = form.onSubmit((values) =>
    save.mutate(values, {
      onSuccess: ({ name }) => {
        notifications.show({ color: 'green', message: client ? `Изменения сохранены: ${name}` : `Клиент создан: ${name}` })
        onDone()
      },
      onError: (error) => form.setErrors(toFormErrors(error)),
    }),
  )

  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        <TextInput label="Название" withAsterisk {...form.getInputProps('name')} />
        <TextInput
          label="Телефон"
          type="tel"
          placeholder="+7 777 123 45 67"
          description="Подставляется в новую заявку"
          {...form.getInputProps('contactPhone')}
        />
        <TextInput
          label="Адрес забора"
          description="Подставляется в новую заявку"
          {...form.getInputProps('defaultPickupAddress')}
        />
        <Button type="submit" loading={save.isPending}>
          {client ? 'Сохранить' : 'Создать'}
        </Button>
      </Stack>
    </form>
  )
}

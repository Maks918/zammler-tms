import { Button, Loader, PasswordInput, Select, Stack, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'

import { type AdminUser, useAdminClients, type UserRequest, useSaveUser } from '../../api/admin'
import type { Role } from '../../api/auth'
import { toFormErrors } from '../../api/formErrors'
import { useAuth } from '../../auth/authContext'
import { formatPhone } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ROLE_LABEL } from '../../shared/roles'
import { checkNewPassword, optionalPhone, required } from '../../shared/rules'

const ROLE_OPTIONS = Object.entries(ROLE_LABEL).map(([value, label]) => ({ value, label }))

/** Without `user` creates a new one, with the first password. */
export function UserForm({ user, onDone }: { user?: AdminUser; onDone: () => void }) {
  const me = useAuth().user
  const clients = useAdminClients()
  const save = useSaveUser(user?.id)
  const form = useForm<Required<UserRequest>>({
    initialValues: {
      email: user?.email ?? '',
      fullName: user?.fullName ?? '',
      phone: formatPhone(user?.phone ?? ''),
      role: user?.role ?? null,
      clientId: user?.clientId ?? null,
      password: '',
    },
    validate: {
      email: (value) =>
        required('Укажите email', 200)(value) ?? (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()) ? null : 'Неверный email'),
      fullName: required('Укажите имя', 200),
      phone: optionalPhone,
      role: (value) => (value ? null : 'Выберите роль'),
      clientId: (value, { role }) => (role === 'CLIENT' && !value ? 'Выберите клиента' : null),
      password: (value) => (user ? null : checkNewPassword(value)),
    },
  })

  const submit = form.onSubmit(({ password, ...values }) =>
    save.mutate(user ? values : { ...values, password }, {
      onSuccess: ({ fullName }) => {
        notifications.show({
          color: 'green',
          message: user ? `Изменения сохранены: ${fullName}` : `Пользователь создан: ${fullName}`,
        })
        onDone()
      },
      onError: (error) => form.setErrors(toFormErrors(error)),
    }),
  )

  if (clients.isError) {
    return <LoadError message={clients.error.message} onRetry={() => void clients.refetch()} />
  }
  if (!clients.data) {
    return <Loader aria-label="Загрузка" />
  }
  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        <TextInput label="Имя" withAsterisk autoComplete="off" {...form.getInputProps('fullName')} />
        <TextInput
          label="Email"
          description="Это логин для входа"
          type="email"
          withAsterisk
          autoComplete="off"
          {...form.getInputProps('email')}
        />
        <TextInput
          label="Телефон"
          type="tel"
          placeholder="+7 777 123 45 67"
          autoComplete="off"
          {...form.getInputProps('phone')}
        />
        <Select
          label="Роль"
          withAsterisk
          allowDeselect={false}
          data={ROLE_OPTIONS}
          disabled={!!user && user.id === me?.id}
          description={user && user.id === me?.id ? 'Свою роль изменить нельзя' : undefined}
          {...form.getInputProps('role')}
          onChange={(role) => {
            form.setValues({ role: role as Role | null, clientId: null })
            form.clearFieldError('role')
            form.clearFieldError('clientId')
          }}
        />
        {form.values.role === 'CLIENT' && (
          <Select
            label="Клиент"
            withAsterisk
            searchable
            allowDeselect={false}
            nothingFoundMessage="Не найдено"
            placeholder="Выберите компанию"
            data={clients.data.map((c) => ({ value: String(c.id), label: c.name }))}
            value={form.values.clientId ? String(form.values.clientId) : null}
            onChange={(id) => form.setFieldValue('clientId', id ? Number(id) : null)}
            error={form.errors.clientId}
          />
        )}
        {!user && (
          <PasswordInput
            label="Первый пароль"
            description="Передайте его пользователю, он сможет сменить пароль сам"
            withAsterisk
            defaultVisible
            autoComplete="new-password"
            visibilityToggleButtonProps={{ 'aria-label': 'Показать или скрыть пароль' }}
            {...form.getInputProps('password')}
          />
        )}
        <Button type="submit" loading={save.isPending}>
          {user ? 'Сохранить' : 'Создать'}
        </Button>
      </Stack>
    </form>
  )
}

import { Button, Modal, PasswordInput, Stack } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'
import { useMutation } from '@tanstack/react-query'

import { changePassword } from '../api/auth'
import { toFormErrors } from '../api/formErrors'

/** Same rule as ValidPassword on the server: at least 6 characters, at most 72 bytes. */
function checkNewPassword(value: string) {
  const ok = value.trim() && value.length >= 6 && new TextEncoder().encode(value).length <= 72
  return ok ? null : 'Пароль должен быть от 6 до 72 символов (русская буква считается за две)'
}

const toggleProps = { 'aria-label': 'Показать или скрыть пароль' }

export function ChangePasswordModal({ opened, onClose }: { opened: boolean; onClose: () => void }) {
  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title="Смена пароля"
      closeButtonProps={{ 'aria-label': 'Закрыть' }}
    >
      {/* Unmounted when closed, so the passwords do not stay in the form */}
      <ChangePasswordForm onDone={onClose} />
    </Modal>
  )
}

function ChangePasswordForm({ onDone }: { onDone: () => void }) {
  const form = useForm({
    initialValues: { currentPassword: '', newPassword: '', repeatPassword: '' },
    validate: {
      currentPassword: (value) => (value.trim() ? null : 'Укажите текущий пароль'),
      newPassword: checkNewPassword,
      repeatPassword: (value, values) => (value === values.newPassword ? null : 'Пароли не совпадают'),
    },
  })
  const submit = useMutation({
    mutationFn: changePassword,
    onSuccess: () => {
      notifications.show({ color: 'green', message: 'Пароль изменён' })
      onDone()
    },
    onError: (error) => form.setErrors(toFormErrors(error)),
  })

  return (
    <form
      onSubmit={form.onSubmit(({ currentPassword, newPassword }) =>
        submit.mutate({ currentPassword, newPassword }),
      )}
      noValidate
    >
      <Stack>
        <PasswordInput
          label="Текущий пароль"
          autoComplete="current-password"
          visibilityToggleButtonProps={toggleProps}
          {...form.getInputProps('currentPassword')}
        />
        <PasswordInput
          label="Новый пароль"
          autoComplete="new-password"
          visibilityToggleButtonProps={toggleProps}
          {...form.getInputProps('newPassword')}
        />
        <PasswordInput
          label="Новый пароль ещё раз"
          autoComplete="new-password"
          visibilityToggleButtonProps={toggleProps}
          {...form.getInputProps('repeatPassword')}
        />
        <Button type="submit" loading={submit.isPending}>
          Сменить пароль
        </Button>
      </Stack>
    </form>
  )
}

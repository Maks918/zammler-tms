import { Button, PasswordInput, Stack, Text } from '@mantine/core'
import { useForm } from '@mantine/form'
import { notifications } from '@mantine/notifications'

import { type AdminUser, useResetPassword } from '../../api/admin'
import { toFormErrors } from '../../api/formErrors'
import { checkNewPassword } from '../../shared/rules'

export function ResetPasswordForm({ user, onDone }: { user: AdminUser; onDone: () => void }) {
  const reset = useResetPassword(user.id)
  const form = useForm({ initialValues: { password: '' }, validate: { password: checkNewPassword } })

  const submit = form.onSubmit((values) =>
    reset.mutate(values, {
      onSuccess: () => {
        notifications.show({ color: 'green', message: `Новый пароль задан: ${user.fullName}` })
        onDone()
      },
      onError: (error) => form.setErrors(toFormErrors(error)),
    }),
  )

  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        <Text size="sm">
          Старый пароль перестанет подходить. Уже открытые сессии останутся: чтобы закрыть доступ сразу, заблокируйте
          пользователя.
        </Text>
        <PasswordInput
          label="Новый пароль"
          description="Передайте его пользователю, он сможет сменить пароль сам"
          defaultVisible
          autoComplete="new-password"
          visibilityToggleButtonProps={{ 'aria-label': 'Показать или скрыть пароль' }}
          {...form.getInputProps('password')}
        />
        <Button type="submit" loading={reset.isPending}>
          Задать пароль
        </Button>
      </Stack>
    </form>
  )
}

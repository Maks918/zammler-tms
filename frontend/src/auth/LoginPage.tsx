import { Button, Container, Paper, PasswordInput, Stack, TextInput, Title } from '@mantine/core'
import { useForm } from '@mantine/form'
import { useMutation } from '@tanstack/react-query'
import { Navigate, useLocation } from 'react-router'

import { toFormErrors } from '../api/formErrors'
import { HOME, useAuth } from './authContext'

export function LoginPage() {
  const { user, login } = useAuth()
  const location = useLocation()
  const form = useForm({
    initialValues: { email: '', password: '' },
    validate: {
      email: (value) => (value.trim() ? null : 'Укажите email'),
      password: (value) => (value.trim() ? null : 'Укажите пароль'),
    },
  })
  const submit = useMutation({
    mutationFn: login,
    onError: (error) => form.setErrors(toFormErrors(error)),
  })

  if (user) {
    // The page that asked for login. If it belongs to another role, RequireRole sends the user home
    const from = (location.state as { from?: string } | null)?.from
    return <Navigate to={from ?? HOME[user.role]} replace />
  }

  return (
    <Container size={420} py="xl">
      <Title order={1} size="h2" ta="center" mb="lg">
        Доставка по городу
      </Title>
      <Paper withBorder p="lg" radius="md">
        <form onSubmit={form.onSubmit((values) => submit.mutate(values))} noValidate>
          <Stack>
            <TextInput
              label="Email"
              type="email"
              size="md"
              autoComplete="username"
              {...form.getInputProps('email')}
            />
            <PasswordInput
              label="Пароль"
              size="md"
              autoComplete="current-password"
              visibilityToggleButtonProps={{ 'aria-label': 'Показать или скрыть пароль' }}
              {...form.getInputProps('password')}
            />
            <Button type="submit" size="md" fullWidth loading={submit.isPending}>
              Войти
            </Button>
          </Stack>
        </form>
      </Paper>
    </Container>
  )
}

import { Alert, Button, Code, Container, Loader, Stack, Text, Title } from '@mantine/core'

import { useHealth } from '../../api/health'

export function HealthPage() {
  const health = useHealth()

  return (
    <Container size="xs" py="xl">
      <Stack>
        <Title order={2}>Доставка по городу</Title>
        <Text c="dimmed">Каркас приложения. Проверка связи с сервером:</Text>
        {health.isPending && <Loader aria-label="Загрузка" />}
        {health.isError && (
          <Alert color="red" title="Сервер недоступен">
            {health.error.message}
          </Alert>
        )}
        {health.isSuccess && (
          <Alert color="green" title="Сервер отвечает">
            <Code>{JSON.stringify(health.data)}</Code>
          </Alert>
        )}
        <Button onClick={() => void health.refetch()} loading={health.isFetching}>
          Проверить ещё раз
        </Button>
      </Stack>
    </Container>
  )
}

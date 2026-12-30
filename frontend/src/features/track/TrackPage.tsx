import { Container, Title } from '@mantine/core'

/** Public page: no login, no common header. */
export function TrackPage() {
  return (
    <Container size="xs" py="md">
      <Title order={2}>Отслеживание заказа</Title>
    </Container>
  )
}

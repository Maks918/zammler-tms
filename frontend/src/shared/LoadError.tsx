import { Alert, Button, Group } from '@mantine/core'

/** Shown instead of data that could not be loaded. */
export function LoadError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <Alert color="red" title="Не удалось загрузить данные">
      {message}
      <Group mt="sm">
        <Button size="xs" color="red" variant="light" onClick={onRetry}>
          Повторить
        </Button>
      </Group>
    </Alert>
  )
}

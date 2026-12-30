import { Alert, Button, Group, Stack, Text } from '@mantine/core'

import { type AdminUser, useSetUserActive } from '../../api/admin'
import { ModalButton } from './ModalButton'

export function BlockUserButton({ user }: { user: AdminUser }) {
  const setActive = useSetUserActive(user.id)

  if (!user.active) {
    return (
      <Button size="xs" variant="light" color="green" loading={setActive.isPending} onClick={() => setActive.mutate(true)}>
        Разблокировать
      </Button>
    )
  }
  return (
    <ModalButton label="Заблокировать" title={`Блокировка: ${user.fullName}`} size="xs" variant="light" color="red">
      {(close) => (
        <Stack>
          <Text>
            Пользователь сразу потеряет доступ и не сможет войти.
            {user.role === 'COURIER' && ' Новые заказы ему не назначить, а ещё не забранные диспетчер может переназначить.'}
          </Text>
          {user.ordersInHand > 0 && (
            <Alert color="red" title={`Заказов на руках: ${user.ordersInHand}`}>
              Завершить их может только этот курьер. Они останутся незавершёнными, пока вы его не разблокируете.
            </Alert>
          )}
          <Group justify="flex-end">
            <Button variant="default" onClick={close}>
              Не блокировать
            </Button>
            <Button color="red" loading={setActive.isPending} onClick={() => setActive.mutate(false, { onSettled: close })}>
              Заблокировать
            </Button>
          </Group>
        </Stack>
      )}
    </ModalButton>
  )
}

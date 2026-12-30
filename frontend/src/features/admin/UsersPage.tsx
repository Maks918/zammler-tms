import { Badge, Group, Loader, Stack, Table, Title } from '@mantine/core'

import { type AdminUser, useAdminUsers } from '../../api/admin'
import { useAuth } from '../../auth/authContext'
import { formatPhone } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ROLE_LABEL } from '../../shared/roles'
import { BlockUserButton } from './BlockUserButton'
import { ModalButton } from './ModalButton'
import { ResetPasswordForm } from './ResetPasswordForm'
import { UserForm } from './UserForm'

export function UsersPage() {
  const users = useAdminUsers()
  return (
    <Stack>
      <Group justify="space-between">
        <Title order={1} size="h2">
          Пользователи
        </Title>
        <ModalButton label="Новый пользователь" title="Новый пользователь">
          {(close) => <UserForm onDone={close} />}
        </ModalButton>
      </Group>
      {users.isPending && <Loader aria-label="Загрузка" />}
      {users.isError && <LoadError message={users.error.message} onRetry={() => void users.refetch()} />}
      {users.data && <UsersTable users={users.data} />}
    </Stack>
  )
}

function UsersTable({ users }: { users: AdminUser[] }) {
  const me = useAuth().user
  return (
    <Table.ScrollContainer minWidth={1050}>
      <Table verticalSpacing="sm">
        <Table.Thead>
          <Table.Tr>
            <Table.Th>Имя</Table.Th>
            <Table.Th>Email</Table.Th>
            <Table.Th>Телефон</Table.Th>
            <Table.Th>Роль</Table.Th>
            <Table.Th>Клиент</Table.Th>
            <Table.Th>Состояние</Table.Th>
            <Table.Th>Действия</Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {users.map((user) => (
            <Table.Tr key={user.id}>
              <Table.Td>{user.fullName}</Table.Td>
              <Table.Td>{user.email}</Table.Td>
              <Table.Td style={{ whiteSpace: 'nowrap' }}>{user.phone ? formatPhone(user.phone) : '—'}</Table.Td>
              <Table.Td>{ROLE_LABEL[user.role]}</Table.Td>
              <Table.Td>{user.clientName ?? '—'}</Table.Td>
              <Table.Td>
                <Badge variant="light" tt="none" color={user.active ? 'green' : 'red'}>
                  {user.active ? 'Активен' : 'Заблокирован'}
                </Badge>
              </Table.Td>
              <Table.Td>
                <Group gap="xs" wrap="nowrap">
                  <ModalButton label="Изменить" title={`Пользователь: ${user.fullName}`} size="xs" variant="light">
                    {(close) => <UserForm user={user} onDone={close} />}
                  </ModalButton>
                  <ModalButton label="Пароль" title={`Сброс пароля: ${user.fullName}`} size="xs" variant="light">
                    {(close) => <ResetPasswordForm user={user} onDone={close} />}
                  </ModalButton>
                  {user.id !== me?.id && <BlockUserButton user={user} />}
                </Group>
              </Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Table.ScrollContainer>
  )
}

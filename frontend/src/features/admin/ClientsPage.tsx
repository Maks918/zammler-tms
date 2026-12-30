import { Group, Loader, Stack, Table, Text, Title } from '@mantine/core'

import { useAdminClients } from '../../api/admin'
import { formatPhone } from '../../shared/format'
import { LoadError } from '../../shared/LoadError'
import { ClientForm } from './ClientForm'
import { ModalButton } from './ModalButton'

export function ClientsPage() {
  const clients = useAdminClients()
  return (
    <Stack>
      <Group justify="space-between">
        <Title order={1} size="h2">
          Клиенты
        </Title>
        <ModalButton label="Новый клиент" title="Новый клиент">
          {(close) => <ClientForm onDone={close} />}
        </ModalButton>
      </Group>
      {clients.isPending && <Loader aria-label="Загрузка" />}
      {clients.isError && <LoadError message={clients.error.message} onRetry={() => void clients.refetch()} />}
      {clients.data?.length === 0 && <Text c="dimmed">Клиентов пока нет</Text>}
      {clients.data && clients.data.length > 0 && (
        <Table.ScrollContainer minWidth={700}>
          <Table verticalSpacing="sm">
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Название</Table.Th>
                <Table.Th>Телефон</Table.Th>
                <Table.Th>Адрес забора</Table.Th>
                <Table.Th>Действия</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {clients.data.map((client) => (
                <Table.Tr key={client.id}>
                  <Table.Td>{client.name}</Table.Td>
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>
                    {client.contactPhone ? formatPhone(client.contactPhone) : '—'}
                  </Table.Td>
                  <Table.Td>{client.defaultPickupAddress ?? '—'}</Table.Td>
                  <Table.Td>
                    <ModalButton label="Изменить" title={`Клиент: ${client.name}`} size="xs" variant="light">
                      {(close) => <ClientForm client={client} onDone={close} />}
                    </ModalButton>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}
    </Stack>
  )
}

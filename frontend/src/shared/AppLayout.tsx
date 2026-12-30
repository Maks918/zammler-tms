import { Anchor, AppShell, Button, Container, Group, Menu, Text } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { useMutation } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link } from 'react-router'

import type { Me } from '../api/auth'
import { HOME, useAuth } from '../auth/authContext'
import { ChangePasswordModal } from '../auth/ChangePasswordModal'

/** Header with the user menu, common for all roles. */
export function AppLayout({ user, children }: { user: Me; children: ReactNode }) {
  const { logout } = useAuth()
  const exit = useMutation({ mutationFn: logout })
  const [passwordOpened, password] = useDisclosure(false)

  return (
    <AppShell header={{ height: 56 }} padding={0}>
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between" wrap="nowrap">
          <Anchor component={Link} to={HOME[user.role]} fw={700} c="inherit" underline="never">
            Доставка
          </Anchor>
          <Menu position="bottom-end">
            <Menu.Target>
              <Button variant="subtle" color="gray" maw="65%" loading={exit.isPending}>
                <Text span truncate>
                  {user.fullName}
                </Text>
                <Text span ml={6} aria-hidden>
                  ▾
                </Text>
              </Button>
            </Menu.Target>
            <Menu.Dropdown>
              <Menu.Label>{user.email}</Menu.Label>
              <Menu.Item onClick={password.open}>Сменить пароль</Menu.Item>
              <Menu.Item color="red" onClick={() => exit.mutate()}>
                Выйти
              </Menu.Item>
            </Menu.Dropdown>
          </Menu>
        </Group>
      </AppShell.Header>
      <AppShell.Main>
        <Container size="xl" py="md">
          {children}
        </Container>
      </AppShell.Main>
      <ChangePasswordModal opened={passwordOpened} onClose={password.close} />
    </AppShell>
  )
}

import { Alert, Button, Center, Loader, Stack } from '@mantine/core'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { type ReactNode, useEffect, useMemo } from 'react'

import * as api from '../api/auth'
import { setUnauthorizedHandler } from '../api/client'
import { type Auth, AuthContext } from './authContext'

const ME = ['me']

/** Loads the current user before showing anything, so screens never flash the wrong role. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const me = useQuery({ queryKey: ME, queryFn: api.fetchMe })
  const user = me.data

  useEffect(() => {
    setUnauthorizedHandler(() => queryClient.setQueryData(ME, null))
    return () => setUnauthorizedHandler(() => {})
  }, [queryClient])

  const auth = useMemo<Auth>(
    () => ({
      user: user ?? null,
      login: async (body) => {
        const loggedIn = await api.login(body)
        // A /api/me request started before the login must not overwrite its result
        await queryClient.cancelQueries({ queryKey: ME })
        // The previous user's data must not be visible to this one
        queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== ME[0] })
        queryClient.setQueryData(ME, loggedIn)
      },
      logout: async () => {
        await api.logout()
        // Full reload: nothing of this user stays in memory
        window.location.assign('/login')
      },
    }),
    [user, queryClient],
  )

  if (user === undefined) {
    return (
      <Center mih="100dvh" p="md">
        {me.isError ? (
          <Stack>
            <Alert color="red" title="Нет связи с сервером">
              {me.error.message}
            </Alert>
            <Button onClick={() => void me.refetch()} loading={me.isFetching}>
              Повторить
            </Button>
          </Stack>
        ) : (
          <Loader aria-label="Загрузка" />
        )}
      </Center>
    )
  }
  return <AuthContext value={auth}>{children}</AuthContext>
}

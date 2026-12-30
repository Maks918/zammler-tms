import { Anchor, Box, Loader, Stack } from '@mantine/core'
import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router'

import { type CourierOrder, useCourierOrder } from '../../api/courier'
import { LoadError } from '../../shared/LoadError'

/** One column as high as the screen (minus the header and paddings), so ActionBar is always at the bottom. */
export function CourierColumn({ children }: { children: ReactNode }) {
  return (
    <Stack maw={520} mx="auto" mih="calc(100dvh - 56px - 2 * var(--mantine-spacing-md))">
      {children}
    </Stack>
  )
}

/** The main action, within reach of the thumb while the page scrolls. */
export function ActionBar({ children }: { children: ReactNode }) {
  return (
    <Box
      mt="auto"
      mb="calc(-1 * var(--mantine-spacing-md))"
      py="sm"
      bg="var(--mantine-color-body)"
      style={{ position: 'sticky', bottom: 0, borderTop: '1px solid var(--mantine-color-default-border)' }}
    >
      <Stack gap="xs">{children}</Stack>
    </Box>
  )
}

/** The list the courier came from, with its date. Passed from screen to screen in the location state. */
export function useListLink() {
  const location = useLocation()
  const state = location.state as { listSearch?: string } | null
  return { state, to: { pathname: '/courier', search: state?.listSearch ?? '' } }
}

interface Props {
  /** Where the link at the top goes: to the list or to the order. */
  back: 'list' | 'order'
  children: (order: CourierOrder) => ReactNode
}

/** Loads the order from the address (:id). */
export function CourierScreen({ back, children }: Props) {
  const { id = '' } = useParams()
  const list = useListLink()
  const { data: order, isPending, isError, error, refetch } = useCourierOrder(id)
  // An order that could not be loaded has no page to go back to
  const toList = back === 'list' || isError

  return (
    <CourierColumn>
      <Anchor component={Link} to={toList ? list.to : `/courier/orders/${id}`} state={list.state} py={4}>
        ← {toList ? 'Мои заказы' : `Заказ ${order?.number ?? ''}`}
      </Anchor>
      {isPending && <Loader aria-label="Загрузка" />}
      {isError && <LoadError message={error.message} onRetry={() => void refetch()} />}
      {order && !isError && children(order)}
    </CourierColumn>
  )
}

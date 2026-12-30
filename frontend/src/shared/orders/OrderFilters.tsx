import { Group, Select, TextInput } from '@mantine/core'
import { useDebouncedCallback } from '@mantine/hooks'
import { type ReactNode, useState } from 'react'

import { DateField } from '../DateField'
import { ORDER_STATUS } from '../status'
import type { useOrderListParams } from './useOrderListParams'

const STATUS_OPTIONS = Object.entries(ORDER_STATUS).map(([value, { label }]) => ({ value, label }))

interface Props {
  params: ReturnType<typeof useOrderListParams>
  /** More filters after the common ones. */
  children?: ReactNode
}

export function OrderFilters({ params: { filter, set }, children }: Props) {
  return (
    <Group align="flex-end">
      <SearchInput applied={filter.search ?? ''} onSearch={(value) => set('search', value)} />
      <Select
        label="Статус"
        placeholder="Все"
        clearable
        data={STATUS_OPTIONS}
        value={filter.status ?? null}
        onChange={(value) => set('status', value)}
      />
      <DateField
        label="Дата доставки"
        placeholder="Любая"
        clearable
        value={filter.date ?? null}
        onChange={(value) => set('date', value)}
      />
      {children}
    </Group>
  )
}

/** `applied` is the search in the address; it may also change not by typing, for example by a click on a counter. */
function SearchInput({ applied, onSearch }: { applied: string; onSearch: (value: string) => void }) {
  const [value, setValue] = useState(applied)
  const [lastApplied, setLastApplied] = useState(applied)
  if (applied !== lastApplied) {
    setLastApplied(applied)
    if (applied !== value.trim()) {
      setValue(applied)
    }
  }
  const searchLater = useDebouncedCallback(onSearch, 300)
  return (
    <TextInput
      label="Поиск"
      placeholder="Номер или телефон получателя"
      type="search"
      miw={270}
      value={value}
      onChange={(event) => {
        setValue(event.currentTarget.value)
        searchLater(event.currentTarget.value.trim())
      }}
    />
  )
}

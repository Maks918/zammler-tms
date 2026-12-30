import { Alert, Button, Stack, Text, TextInput, Title } from '@mantine/core'
import { notifications } from '@mantine/notifications'
import { type FormEvent, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'

import { type CourierOrder, useCourierAction, useCourierOrder } from '../../api/courier'
import { toFormErrors } from '../../api/formErrors'
import { CourierScreen, useListLink } from './CourierScreen'
import { NotInTransit } from './NotInTransit'

export function DeliverPage() {
  return <CourierScreen back="order">{(order) => <DeliverScreen order={order} />}</CourierScreen>
}

function DeliverScreen({ order }: { order: CourierOrder }) {
  const list = useListLink()
  const navigate = useNavigate()
  const deliver = useCourierAction(order, 'deliver')
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const input = useRef<HTMLInputElement>(null)

  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (code.length !== 4) {
      setError('Введите 4 цифры кода')
      return
    }
    deliver.mutate(
      { code },
      {
        onSuccess: () => {
          notifications.show({ color: 'green', message: `Заказ ${order.number} доставлен` })
          void navigate(list.to)
        },
        onError: (e) => {
          setError(toFormErrors(e).code ?? null)
          setCode('')
          input.current?.focus()
        },
      },
    )
  }

  if (order.status !== 'PICKED_UP') {
    return <NotInTransit order={order} />
  }
  return (
    <>
      <Title order={1} size="h2">
        Вручение
      </Title>
      {order.codeAttemptsLeft > 0 ? (
        // The button is right under the field: at the bottom of the screen the keyboard would cover it
        <form onSubmit={submit} noValidate>
          <Stack>
            <Text>Спросите код у получателя: {order.recipientName}. Код виден по ссылке отслеживания.</Text>
            <TextInput
              ref={input}
              label="Код вручения"
              size="xl"
              inputMode="numeric"
              autoComplete="off"
              autoFocus
              maxLength={4}
              value={code}
              onChange={(event) => {
                setCode(event.currentTarget.value.replace(/\D/g, ''))
                setError(null)
              }}
              error={error}
              styles={{ input: { textAlign: 'center', letterSpacing: 12, fontWeight: 700 } }}
            />
            <Button type="submit" size="xl" fullWidth loading={deliver.isPending}>
              Подтвердить
            </Button>
          </Stack>
        </form>
      ) : (
        <Locked id={order.id} />
      )}
      <Button
        component={Link}
        to={`/courier/orders/${order.id}/fail`}
        state={list.state}
        size="md"
        color="red"
        variant="subtle"
        fullWidth
      >
        Не удалось вручить
      </Button>
    </>
  )
}

function Locked({ id }: { id: number }) {
  const order = useCourierOrder(String(id))
  return (
    <Alert color="red" title="Вручение заблокировано">
      <Text>Код введён неверно 5 раз. Свяжитесь с диспетчером: он сбросит попытки, и вы сможете ввести код снова.</Text>
      <Button size="lg" fullWidth mt="md" onClick={() => void order.refetch()} loading={order.isFetching}>
        Проверить снова
      </Button>
    </Alert>
  )
}

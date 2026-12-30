import { Button, Modal, Stack, Text } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'

import { type CourierOrder, useCourierAction } from '../../api/courier'

interface Props {
  order: CourierOrder
  action: 'pickup' | 'returned'
  label: string
  question: string
  onDone?: () => void
}

/** Asks first: these actions cannot be undone, and it is easy to touch a phone by accident. */
export function ConfirmActionButton({ order, action, label, question, onDone }: Props) {
  const [opened, { open, close }] = useDisclosure(false)
  const send = useCourierAction(order, action)

  return (
    <>
      <Button size="xl" fullWidth onClick={open}>
        {label}
      </Button>
      <Modal opened={opened} onClose={close} centered withCloseButton={false} aria-label={question}>
        <Stack>
          <Text fz="lg" fw={700}>
            {question}
          </Text>
          <Button
            size="lg"
            loading={send.isPending}
            onClick={() => send.mutate({}, { onSuccess: onDone, onSettled: close })}
          >
            Да
          </Button>
          <Button size="lg" variant="default" onClick={close}>
            Нет
          </Button>
        </Stack>
      </Modal>
    </>
  )
}

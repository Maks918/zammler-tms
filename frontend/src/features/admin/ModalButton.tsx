import { Button, type ButtonProps, Modal } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import type { ReactNode } from 'react'

interface Props extends Omit<ButtonProps, 'children'> {
  label: string
  title: string
  /** Unmounted when closed, so a form always starts from the current data. */
  children: (close: () => void) => ReactNode
}

/** A button that opens a window. */
export function ModalButton({ label, title, children, ...button }: Props) {
  const [opened, { open, close }] = useDisclosure(false)
  return (
    <>
      <Button {...button} onClick={open}>
        {label}
      </Button>
      <Modal opened={opened} onClose={close} title={title} closeButtonProps={{ 'aria-label': 'Закрыть' }}>
        {children(close)}
      </Modal>
    </>
  )
}

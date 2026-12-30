import { Button } from '@mantine/core'
import { notifications } from '@mantine/notifications'
import { useState } from 'react'

export function CopyLinkButton({ value }: { value: string }) {
  const [copied, setCopied] = useState(false)

  const copy = async () => {
    if (await copyText(value)) {
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } else {
      notifications.show({ color: 'red', message: 'Не удалось скопировать, выделите ссылку вручную' })
    }
  }

  return (
    <Button onClick={() => void copy()} color={copied ? 'green' : undefined}>
      {copied ? 'Скопировано' : 'Скопировать'}
    </Button>
  )
}

async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text)
    return true
  } catch {
    // The clipboard API works only over HTTPS and on localhost, not on http://<address in the network>
    const area = document.createElement('textarea')
    area.value = text
    area.style.position = 'fixed'
    document.body.append(area)
    area.select()
    const done = document.execCommand('copy')
    area.remove()
    return done
  }
}

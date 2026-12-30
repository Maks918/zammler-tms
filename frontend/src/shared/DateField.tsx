import { DateInput, type DateInputProps } from '@mantine/dates'
import dayjs from 'dayjs'
import customParseFormat from 'dayjs/plugin/customParseFormat'

dayjs.extend(customParseFormat)

/** Without this the browser reads a typed 05.01.2027 as May 1. */
function parseDate(text: string) {
  const date = dayjs(text.trim(), ['DD.MM.YYYY', 'D.M.YYYY'], true)
  return date.isValid() ? date.format('YYYY-MM-DD') : null
}

/** Date shown and typed as DD.MM.YYYY, the value is YYYY-MM-DD. */
export function DateField(props: DateInputProps) {
  return <DateInput valueFormat="DD.MM.YYYY" dateParser={parseDate} {...props} />
}

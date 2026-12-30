import dayjs from 'dayjs'
import timezone from 'dayjs/plugin/timezone'
import utc from 'dayjs/plugin/utc'

dayjs.extend(utc)
dayjs.extend(timezone)

/** The service works in one city, whatever the time zone of the device is. */
const ZONE = 'Asia/Almaty'

/** Today in Almaty, YYYY-MM-DD. */
export const today = () => dayjs().tz(ZONE).format('YYYY-MM-DD')

/** A date some days later (or earlier, if negative), YYYY-MM-DD. */
export const addDays = (date: string, days: number) => dayjs(date).add(days, 'day').format('YYYY-MM-DD')

/** 2026-12-31 -> 31.12.2026 */
export const formatDate = (date: string) => date.split('-').reverse().join('.')

/** ISO instant -> 31.12.2026 15:04 in Almaty */
export const formatDateTime = (instant: string) => dayjs(instant).tz(ZONE).format('DD.MM.YYYY HH:mm')

export const formatWindow = (from: string, to: string) => `${from}–${to}`

/** +77771234567 -> +7 777 123 45 67 */
export const formatPhone = (phone: string) =>
  phone.replace(/^\+7(\d{3})(\d{3})(\d{2})(\d{2})$/, '+7 $1 $2 $3 $4')

export const formatWeight = (kg: number) => `${kg.toLocaleString('ru-RU')} кг`

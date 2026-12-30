import type { FailReason } from '../api/courier'
import type { CancelReason } from '../api/orders'

/** Reasons from docs/requirements.md §8. */
export const CANCEL_REASON: Record<CancelReason, string> = {
  CLIENT_REQUEST: 'Отказ клиента',
  WRONG_DATA: 'Ошибка в заявке',
  DUPLICATE: 'Дубль',
  OTHER: 'Другое',
}

export const FAIL_REASON: Record<FailReason, string> = {
  NOT_HOME: 'Нет дома',
  NO_ANSWER: 'Не отвечает на звонки',
  WRONG_ADDRESS: 'Неверный адрес',
  REFUSED: 'Отказ от получения',
  OTHER: 'Другое',
}

const ALL_REASONS: Record<string, string> = { ...CANCEL_REASON, ...FAIL_REASON }

/** Reason of a history row; an unknown code is shown as is. */
export const reasonLabel = (code: string) => ALL_REASONS[code] ?? code

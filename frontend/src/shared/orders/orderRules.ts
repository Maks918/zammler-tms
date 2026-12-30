import type { CreateOrderRequest } from '../../api/orders'
import { today } from '../format'

/**
 * Same rules and messages as NewOrderValidator, DeliveryWindow and PhoneNormalizer on the server.
 * The server has the last word: its errors are shown at the same fields.
 */

const DAY_START = '09:00'
const DAY_END = '21:00'

const required = (message: string, max: number) => (value: string) =>
  value.trim() ? maxLength(max)(value) : message

/** Characters are counted like on the server, not as UTF-16 units. */
export const maxLength = (max: number) => (value: string) =>
  [...value.trim()].length > max ? `Не больше ${max} символов` : null

const phone = (message: string) => (value: string) => {
  if (!value.trim()) {
    return message
  }
  return /^(\+7|7|8)[0-9]{10}$/.test(value.replace(/[\s()-]/g, ''))
    ? null
    : 'Телефон в формате +7 и 10 цифр, например +7 777 123 45 67'
}

const minutes = (time: string) => Number(time.slice(0, 2)) * 60 + Number(time.slice(3, 5))

/** HH:mm strings are compared as text. */
function windowTo(to: string | null, from: string | null) {
  if (!to) {
    return 'Укажите конец окна доставки'
  }
  if (!from) {
    return null
  }
  if (from >= to) {
    return 'Конец окна должен быть позже начала'
  }
  if (to > DAY_END) {
    return 'Окно доставки заканчивается не позже 21:00'
  }
  return minutes(to) - minutes(from) < 60 ? 'Окно доставки должно быть не короче часа' : null
}

function weight(value: number | null) {
  if (value === null) {
    return null
  }
  if (value <= 0 || value > 9999.99) {
    return 'Вес должен быть больше 0 и не больше 9999,99 кг'
  }
  return /\.\d{3,}/.test(String(value)) ? 'Не больше двух знаков после запятой' : null
}

export const orderRules = {
  senderName: required('Укажите имя отправителя', 200),
  senderPhone: phone('Укажите телефон отправителя'),
  pickupAddress: required('Укажите адрес забора', 500),
  recipientName: required('Укажите имя получателя', 200),
  recipientPhone: phone('Укажите телефон получателя'),
  deliveryAddress: required('Укажите адрес доставки', 500),
  deliveryDate: (value: string | null) => {
    if (!value) {
      return 'Укажите дату доставки'
    }
    return value < today() ? 'Дата доставки не может быть раньше сегодняшней' : null
  },
  windowFrom: (value: string | null) => {
    if (!value) {
      return 'Укажите начало окна доставки'
    }
    return value < DAY_START ? 'Окно доставки начинается не раньше 09:00' : null
  },
  windowTo: (value: string | null, form: CreateOrderRequest) => windowTo(value, form.windowFrom),
  description: required('Опишите груз', 500),
  weightKg: weight,
  comment: maxLength(1000),
}

/** Every half an hour inside the working day. */
export const WINDOW_TIMES = Array.from({ length: 25 }, (_, i) => {
  const total = minutes(DAY_START) + i * 30
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`
})

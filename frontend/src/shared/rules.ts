/** Rules of form fields, the same as FormChecks and PhoneNormalizer on the server. */

export const required = (message: string, max: number) => (value: string) =>
  value.trim() ? maxLength(max)(value) : message

/** Characters are counted like on the server, not as UTF-16 units. */
export const maxLength = (max: number) => (value: string) =>
  [...value.trim()].length > max ? `Не больше ${max} символов` : null

export const phone = (message: string) => (value: string) => {
  if (!value.trim()) {
    return message
  }
  return /^(\+7|7|8)[0-9]{10}$/.test(value.replace(/[\s()-]/g, ''))
    ? null
    : 'Телефон в формате +7 и 10 цифр, например +7 777 123 45 67'
}

export const optionalPhone = (value: string) => (value.trim() ? phone('')(value) : null)

/** Same rule as ValidPassword on the server: at least 6 characters, at most 72 bytes. */
export function checkNewPassword(value: string) {
  const ok = value.trim() && value.length >= 6 && new TextEncoder().encode(value).length <= 72
  return ok ? null : 'Пароль должен быть от 6 до 72 символов (русская буква считается за две)'
}

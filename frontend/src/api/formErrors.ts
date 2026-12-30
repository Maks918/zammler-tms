import { ApiError } from './client'

/** Server field errors in the shape of Mantine `form.setErrors`. */
export function toFormErrors(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError)) {
    return {}
  }
  return Object.fromEntries(error.fieldErrors.map((e) => [e.field, e.message]))
}

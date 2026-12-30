import { notifications } from '@mantine/notifications'

export interface FieldError {
  field: string
  message: string
}

/** Any failed request. `code` is stable, `message` is Russian text for the user. */
export class ApiError extends Error {
  /** HTTP status, 0 if there was no answer. */
  readonly status: number
  readonly code: string
  readonly fieldErrors: FieldError[]

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

interface RequestOptions {
  /** The caller handles the error itself: no notification, no switch to the login page. */
  quiet?: boolean
}

let onUnauthorized: () => void = () => {}

/** Called when a request finds out that the session is over. */
export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler
}

export function apiGet<T>(path: string, options?: RequestOptions): Promise<T> {
  return request<T>('GET', path, undefined, options)
}

export function apiPost<T = void>(path: string, body?: unknown, options?: RequestOptions): Promise<T> {
  return request<T>('POST', path, body, options)
}

export function apiPut<T = void>(path: string, body: unknown, options?: RequestOptions): Promise<T> {
  return request<T>('PUT', path, body, options)
}

/** The only place that calls fetch. */
async function request<T>(
  method: string,
  path: string,
  body?: unknown,
  { quiet = false }: RequestOptions = {},
): Promise<T> {
  try {
    return await send<T>(method, path, body)
  } catch (e) {
    const error = e instanceof ApiError ? e : unavailable(0)
    if (!quiet) {
      report(error)
    }
    throw error
  }
}

async function send<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (method !== 'GET') {
    // Read on every request: the server changes the token on login and logout
    const token = readCookie('XSRF-TOKEN')
    if (token) {
      headers['X-XSRF-TOKEN'] = token
    }
  }

  const response = await fetch(path, {
    method,
    headers,
    credentials: 'include',
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!response.ok) {
    throw await parseError(response)
  }
  return (response.status === 204 ? undefined : await response.json()) as T
}

async function parseError(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as Partial<ApiError> | null
    if (body?.code && body.message) {
      return new ApiError(response.status, body.code, body.message, body.fieldErrors ?? [])
    }
  } catch {
    // Not JSON: nginx answers with an HTML page while the backend is starting
  }
  return unavailable(response.status)
}

function unavailable(status: number) {
  return new ApiError(status, 'UNAVAILABLE', 'Сервер недоступен, попробуйте позже')
}

function report(error: ApiError) {
  if (error.code === 'UNAUTHORIZED') {
    onUnauthorized()
  }
  // Field errors are shown by the form
  if (error.fieldErrors.length === 0) {
    // The same id: several requests failing together give one notification
    notifications.show({ id: `api-${error.code}`, color: 'red', message: error.message })
  }
}

function readCookie(name: string): string | undefined {
  const prefix = `${name}=`
  const pair = document.cookie.split('; ').find((c) => c.startsWith(prefix))
  return pair && decodeURIComponent(pair.slice(prefix.length))
}

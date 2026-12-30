/** The only place that calls fetch. CSRF header and ApiError parsing are added with login. */
export async function apiGet<T>(path: string): Promise<T> {
  const response = await fetch(path, { credentials: 'include' })
  if (!response.ok) {
    throw new Error(`Сервер ответил с кодом ${response.status}`)
  }
  return (await response.json()) as T
}

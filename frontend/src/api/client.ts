import { clearToken, getToken } from '@/lib/session'
import { ApiError, problemFrom } from './problem'

type Options = RequestInit & { skipAuthRedirect?: boolean }

export async function apiClient<T>(path: string, options: Options = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const response = await fetch(path, { ...options, headers })
  if (response.status === 204) return undefined as T

  if (!response.ok) {
    const error = await problemFrom(response)
    if (response.status === 401 && token && !options.skipAuthRedirect) {
      clearToken()
      if (window.location.pathname !== '/login') {
        const next = window.location.pathname + window.location.search
        window.location.assign(`/login?next=${encodeURIComponent(next)}`)
      }
    }
    throw error
  }

  return (await response.json()) as T
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError
}

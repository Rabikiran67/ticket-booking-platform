import type { components } from '@/api/generated/user'
import { apiClient } from '@/api/client'
import { setToken } from '@/lib/session'

export type User = components['schemas']['User']
export type Token = components['schemas']['Token']

export async function login(email: string, password: string) {
  const token = await apiClient<Token>('/api/v1/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
    skipAuthRedirect: true,
  })
  setToken(token.accessToken)
  return token
}

export function register(email: string, password: string, fullName: string) {
  return apiClient<User>('/api/v1/auth/register', {
    method: 'POST',
    body: JSON.stringify({ email, password, fullName }),
  })
}

export function fetchMe() {
  return apiClient<User>('/api/v1/users/me')
}

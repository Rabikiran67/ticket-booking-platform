const STORAGE_KEY = 'tb.accessToken'

export type AccessClaims = {
  exp: number
  roles: string[]
}

let memory: string | null = readStored()

function readStored(): string | null {
  try {
    return sessionStorage.getItem(STORAGE_KEY)
  } catch {
    return null
  }
}

export function readClaims(token: string): AccessClaims | null {
  const parts = token.split('.')
  if (parts.length !== 3) return null
  try {
    const payload = parts[1].replace(/-/g, '+').replace(/_/g, '/')
    const padded = payload + '='.repeat((4 - (payload.length % 4)) % 4)
    const json: unknown = JSON.parse(atob(padded))
    if (typeof json !== 'object' || json === null) return null
    const record = json as { exp?: unknown; roles?: unknown }
    if (typeof record.exp !== 'number') return null
    const roles = Array.isArray(record.roles)
      ? record.roles.filter((role): role is string => typeof role === 'string')
      : []
    return { exp: record.exp, roles }
  } catch {
    return null
  }
}

export function tokenIsCurrent(token: string, now = Date.now()): boolean {
  const claims = readClaims(token)
  return claims !== null && claims.exp * 1000 > now
}

export function getToken(): string | null {
  if (!memory || !tokenIsCurrent(memory)) {
    if (memory) clearToken()
    return null
  }
  return memory
}

export function getClaims(): AccessClaims | null {
  const token = getToken()
  return token ? readClaims(token) : null
}

export function setToken(token: string) {
  memory = token
  sessionStorage.setItem(STORAGE_KEY, token)
  window.dispatchEvent(new Event('tb-session'))
}

export function clearToken() {
  memory = null
  sessionStorage.removeItem(STORAGE_KEY)
  window.dispatchEvent(new Event('tb-session'))
}

export function msUntilExpiry(now = Date.now()): number | null {
  const claims = getClaims()
  if (!claims) return null
  return claims.exp * 1000 - now
}

/* eslint-disable react-refresh/only-export-components */
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { clearToken, getClaims, getToken, msUntilExpiry, type AccessClaims } from '@/lib/session'

type SessionValue = {
  token: string | null
  claims: AccessClaims | null
  logout: () => void
}

const SessionContext = createContext<SessionValue | null>(null)

export function SessionProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => getToken())

  useEffect(() => {
    const sync = () => setToken(getToken())
    window.addEventListener('tb-session', sync)
    const remaining = msUntilExpiry()
    const timer =
      remaining === null
        ? undefined
        : window.setTimeout(() => {
            clearToken()
          }, remaining)
    return () => {
      window.removeEventListener('tb-session', sync)
      if (timer !== undefined) window.clearTimeout(timer)
    }
  }, [token])

  const value: SessionValue = {
    token,
    claims: token ? getClaims() : null,
    logout: clearToken,
  }

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
}

export function useSession() {
  const value = useContext(SessionContext)
  if (!value) throw new Error('useSession must be used inside SessionProvider')
  return value
}

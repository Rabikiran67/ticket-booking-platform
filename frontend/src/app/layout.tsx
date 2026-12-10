import { Navigate, Outlet, useLocation } from 'react-router'
import { useSession } from '@/app/session'
import { Shell } from '@/components/common/shell'

export function RequireAuth() {
  const { token } = useSession()
  const location = useLocation()
  if (!token) {
    const next = encodeURIComponent(location.pathname + location.search)
    return <Navigate to={`/login?next=${next}`} replace />
  }
  return <Outlet />
}

export function RequireAdmin() {
  const { claims } = useSession()
  const admin = claims?.roles.some((role) => role === 'ADMIN' || role === 'ROLE_ADMIN')
  if (!admin) return <Navigate to="/" replace />
  return <Outlet />
}

export function Layout() {
  return (
    <Shell>
      <Outlet />
    </Shell>
  )
}

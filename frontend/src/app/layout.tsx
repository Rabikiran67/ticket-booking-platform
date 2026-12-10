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

export function Layout() {
  return (
    <Shell>
      <Outlet />
    </Shell>
  )
}

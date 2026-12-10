import { Navigate, Outlet } from 'react-router'
import { useSession } from '@/app/session'
import { Shell } from '@/components/common/shell'

export function RequireAuth() {
  const { token } = useSession()
  if (!token) return <Navigate to="/login" replace />
  return <Outlet />
}

export function Layout() {
  return (
    <Shell>
      <Outlet />
    </Shell>
  )
}

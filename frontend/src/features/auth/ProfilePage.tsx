import { useQuery } from '@tanstack/react-query'
import { fetchMe } from '@/api/auth'
import { useSession } from '@/app/session'
import { Skeleton } from '@/components/common/skeleton'

export function ProfilePage() {
  const { claims } = useSession()
  const me = useQuery({ queryKey: ['me'], queryFn: fetchMe })

  if (me.isLoading) return <Skeleton className="h-24" />
  if (!me.data) return <p>The profile could not be loaded.</p>

  return (
    <div className="grid max-w-lg gap-3">
      <h1>Account</h1>
      <p>{me.data.fullName}</p>
      <p className="text-sm text-muted">{me.data.email}</p>
      <p className="text-sm text-muted">{me.data.role}</p>
      {claims ? <p className="text-sm text-muted">Signed in until the token expires.</p> : null}
    </div>
  )
}

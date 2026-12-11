import { Link } from 'react-router'
import { EmptyState } from '@/components/common/empty-state'

export function NotFoundPage() {
  return (
    <EmptyState figure="missing" title="This page is not on the line">
      <Link to="/" className="underline">
        Back to the week
      </Link>
    </EmptyState>
  )
}

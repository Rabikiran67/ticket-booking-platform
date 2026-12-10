import { useState } from 'react'
import { Link } from 'react-router'
import { categoryLabel, type EventSummary } from '@/api/catalog'
import { formatDuration } from '@/lib/dates'

export function EventCard({ event }: { event: EventSummary }) {
  const [posterFailed, setPosterFailed] = useState(false)
  const showPoster = Boolean(event.posterUrl) && !posterFailed
  return (
    <article className="min-w-0 border border-rule bg-paper">
      <Link to={`/events/${event.id}`} className="grid">
        {showPoster ? (
          <img
            src={event.posterUrl ?? ''}
            alt=""
            className="aspect-[3/4] w-full object-cover"
            onError={() => setPosterFailed(true)}
          />
        ) : (
          <div className="grid aspect-[3/4] place-items-center overflow-hidden bg-paper-2 px-4">
            <span className="display text-center text-xl">{categoryLabel(event.category)}</span>
          </div>
        )}
        <div className="grid gap-1 border-t border-rule p-4">
          <h3>{event.title}</h3>
          <p className="text-sm text-muted">
            {categoryLabel(event.category)}
            <span className="sr-only">, </span>
          </p>
          <p className="text-sm text-muted">
            {event.language}
            <span className="px-2">{formatDuration(event.durationMinutes)}</span>
          </p>
        </div>
      </Link>
    </article>
  )
}

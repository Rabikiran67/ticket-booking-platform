import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { categoryLabel, fetchEvent, fetchShows } from '@/api/catalog'
import { EmptyState } from '@/components/common/empty-state'
import { useCity } from '@/components/common/shell'
import { Skeleton } from '@/components/common/skeleton'
import { formatDay, formatDuration, formatShowTime, kolkataDate, nextSevenDays } from '@/lib/dates'

export function EventPage() {
  const { id = '' } = useParams()
  const { city } = useCity()
  const [posterFailed, setPosterFailed] = useState(false)
  const [params, setParams] = useSearchParams()
  const date = params.get('date') ?? kolkataDate()
  const event = useQuery({ queryKey: ['event', id], queryFn: () => fetchEvent(id), enabled: Boolean(id) })
  const shows = useQuery({
    queryKey: ['shows', id, city, date],
    queryFn: () => fetchShows(id, { city, date }),
    enabled: Boolean(id && city),
  })

  if (event.isLoading) return <Skeleton className="h-40" />
  if (event.isError || !event.data) {
    return <EmptyState figure="missing" title="This event is not listed" />
  }

  const details = event.data

  return (
    <article className="grid gap-10">
      <header className="grid gap-6 md:grid-cols-[16rem_1fr] md:items-start">
        {details.posterUrl && !posterFailed ? (
          <img
            src={details.posterUrl}
            alt=""
            className="aspect-[3/4] w-full object-cover"
            onError={() => setPosterFailed(true)}
          />
        ) : (
          <div className="grid aspect-[3/4] max-h-80 place-items-center overflow-hidden bg-paper-2">
            <span className="display text-xl">{categoryLabel(details.category)}</span>
          </div>
        )}
        <div className="grid content-start gap-3">
          <h1 className="text-[clamp(2.5rem,6vw,4.5rem)]">{details.title}</h1>
          <p className="text-sm text-muted">{categoryLabel(details.category)}</p>
          <p className="text-sm text-muted">{details.language}</p>
          <p className="text-sm text-muted">{formatDuration(details.durationMinutes)}</p>
          <p className="text-sm text-muted">{details.ageRating}</p>
          <p className="max-w-2xl">{details.description}</p>
        </div>
      </header>

      <div className="flex gap-2 overflow-x-auto">
        {nextSevenDays().map((day) => (
          <button
            key={day}
            type="button"
            aria-pressed={day === date}
            className={
              day === date
                ? 'min-h-12 shrink-0 border border-accent bg-accent px-3 font-display text-lg uppercase text-accent-ink'
                : 'min-h-12 shrink-0 border border-rule px-3 text-sm'
            }
            onClick={() => {
              const next = new URLSearchParams(params)
              next.set('date', day)
              setParams(next)
            }}
          >
            {formatDay(day)}
          </button>
        ))}
      </div>

      {shows.isLoading ? <Skeleton className="h-24" /> : null}
      {shows.data && shows.data.venues.length === 0 ? (
        <EmptyState figure="shows" title="No shows on this date" />
      ) : null}
      <div className="grid gap-6">
        {shows.data?.venues.map((venue) => (
          <section key={venue.venueId} className="grid gap-3 border-t border-rule pt-4">
            <h2>{venue.venueName}</h2>
            <p className="text-sm text-muted">{venue.city}</p>
            <div className="flex flex-wrap gap-2">
              {venue.shows.map((show) => (
                <Link
                  key={show.id}
                  to={`/shows/${show.id}`}
                  className="inline-flex min-h-12 items-center border border-ink px-4 font-display text-lg uppercase"
                >
                  {formatShowTime(show.startTime)}
                  <span className="sr-only"> {show.screenName}</span>
                </Link>
              ))}
            </div>
          </section>
        ))}
      </div>
    </article>
  )
}

export function ShowPlaceholderPage() {
  return (
    <div className="grid gap-4 py-10">
      <h1>Seat selection is coming in Step 9</h1>
      <p>The show is booked from here once the seat map is ready.</p>
      <Link to="/" className="underline">
        Back to the week
      </Link>
    </div>
  )
}

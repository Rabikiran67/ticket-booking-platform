import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState, type KeyboardEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { isApiError } from '@/api/client'
import { useSession } from '@/app/session'
import { formatShowWhen, rupees } from '@/lib/dates'
import { applySeatUpdate, availabilityKey, useSeatUpdates, type SeatUpdateMessage } from '@/lib/realtime'
import {
  createHold,
  fetchAvailability,
  fetchLayout,
  fetchShow,
  loadSelection,
  saveSelection,
  type SeatState,
  type SeatView,
} from './api'

const MAX_SEATS = 10

function spoken(row: string, seat: SeatView, status: string) {
  const state = status === 'AVAILABLE' ? 'available' : status === 'HELD' ? 'held' : status === 'BOOKED' ? 'booked' : status.toLowerCase()
  return `Row ${row}, seat ${seat.seatNumber}, ${seat.seatType}, ${rupees(seat.price)}, ${state}`
}

function paint(status: string, selected: boolean) {
  if (selected) return 'border-accent bg-accent text-accent-ink'
  if (status === 'HELD') return 'seat-held text-muted'
  if (status === 'BOOKED') return 'seat-booked text-muted'
  return 'bg-paper'
}

export function SeatMapPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { token } = useSession()
  const [selected, setSelected] = useState<string[]>(() => loadSelection(id))
  const [notice, setNotice] = useState('')
  const [scale, setScale] = useState(1)
  const [holding, setHolding] = useState(false)

  const show = useQuery({ queryKey: ['show', id], queryFn: () => fetchShow(id), enabled: Boolean(id) })
  const layout = useQuery({ queryKey: ['layout', id], queryFn: () => fetchLayout(id), enabled: Boolean(id) })
  const availability = useQuery({
    queryKey: availabilityKey(id),
    queryFn: () => fetchAvailability(id),
    enabled: Boolean(id),
    refetchInterval: () => (document.visibilityState === 'visible' ? 60_000 : false),
  })
  const byId = useMemo(() => {
    const map = new Map<string, SeatState>()
    availability.data?.seats.forEach((seat) => map.set(seat.seatId, seat))
    return map
  }, [availability.data])

  function onLive(message: SeatUpdateMessage) {
    applySeatUpdate(queryClient, id, message)
    const taken = message.changes.filter(
      (change) => selected.includes(change.seatId) && (change.status === 'HELD' || change.status === 'BOOKED'),
    )
    if (taken.length === 0) return
    setSelected((current) => current.filter((seatId) => !taken.some((change) => change.seatId === seatId)))
    const label = byId.get(taken[0].seatId)?.label.replace('-', '') ?? 'that seat'
    setNotice(`Seat ${label} was just taken`)
  }

  useSeatUpdates(id, onLive)

  function toggle(seatId: string, status: string) {
    if (status === 'HELD' || status === 'BOOKED') return
    setSelected((current) => {
      if (current.includes(seatId)) return current.filter((id) => id !== seatId)
      if (current.length >= MAX_SEATS) return current
      return [...current, seatId]
    })
  }

  const rows = layout.data?.rows ?? []
  const total = selected.reduce((sum, seatId) => sum + Number(byId.get(seatId)?.price ?? 0), 0)

  return (
    <article className="grid gap-6 pb-28">
      <header className="grid gap-2">
        <h1 className="text-[clamp(2.5rem,6vw,4.5rem)]">{show.data?.event.title ?? 'Seats'}</h1>
        {show.data ? (
          <p>
            {show.data.venueName}
            <br />
            {show.data.screenName}
            <br />
            {formatShowWhen(show.data.startTime)}
          </p>
        ) : null}
      </header>
      <div className="flex flex-wrap items-center gap-3 text-sm" aria-hidden="false">
        <Legend sample="bg-paper" label="Available" />
        <Legend sample="bg-accent" label="Selected" />
        <Legend sample="seat-held" label="Held" />
        <Legend sample="seat-booked" label="Booked" />
      </div>
      <div className="flex gap-2">
        <button type="button" className="min-h-11 min-w-11 border border-ink" onClick={() => setScale((n) => Math.min(1.8, n + 0.1))} aria-label="Zoom in">
          +
        </button>
        <button type="button" className="min-h-11 min-w-11 border border-ink" onClick={() => setScale((n) => Math.max(0.7, n - 0.1))} aria-label="Zoom out">
          −
        </button>
      </div>
      <div className="overflow-x-auto">
        <div className="mb-4 border-b border-ink py-2 text-center font-display text-xl uppercase">Screen this way</div>
        <div className="grid origin-top-left gap-2" style={{ transform: `scale(${scale})` }} onKeyDown={(event) => move(event)}>
          {rows.map((row) => (
            <div key={row.rowLabel} className="flex items-center gap-2">
              <span className="w-6 font-display text-lg">{row.rowLabel}</span>
              <div className="flex gap-1" role="group" aria-label={`Row ${row.rowLabel}`}>
                {withAisles(row.seats).map((seat, index) =>
                  seat === null ? (
                    <span key={`${row.rowLabel}-gap-${index}`} className="w-6" />
                  ) : (
                    <SeatButton
                      key={seat.id}
                      row={row.rowLabel}
                      seat={seat}
                      status={byId.get(seat.id)?.status ?? 'AVAILABLE'}
                      selected={selected.includes(seat.id)}
                      onToggle={toggle}
                    />
                  ),
                )}
              </div>
            </div>
          ))}
        </div>
      </div>
      {notice ? (
        <p role="status" className="border border-ink px-3 py-2">
          {notice}
        </p>
      ) : null}
      <div className="sticky bottom-0 flex flex-wrap items-center justify-between gap-3 border-t border-ink bg-paper py-3">
        <p>
          {selected.length === 0 ? 'No seats selected' : `${selected.length} selected`}
          <br />
          {rupees(total)}
        </p>
        <button
          type="button"
          className="min-h-12 border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink disabled:opacity-50"
          disabled={selected.length === 0 || holding}
          onClick={() => {
            if (!token) {
              saveSelection(id, selected)
              navigate(`/login?next=${encodeURIComponent(`/shows/${id}`)}`)
              return
            }
            setHolding(true)
            createHold(id, selected)
              .then((hold) => {
                saveSelection(id, [])
                navigate(`/checkout/${hold.holdId}`)
              })
              .catch((error: unknown) => {
                if (isApiError(error) && error.status === 409) {
                  setSelected((current) => current.filter((seatId) => !error.takenSeatIds.includes(seatId)))
                  setNotice(error.detail || 'Some seats were just taken')
                  void queryClient.invalidateQueries({ queryKey: availabilityKey(id) })
                } else {
                  setNotice('The hold did not start. Try again.')
                }
              })
              .finally(() => setHolding(false))
          }}
        >
          Hold seats
        </button>
      </div>
    </article>
  )
}

function SeatButton({
  row,
  seat,
  status,
  selected,
  onToggle,
}: {
  row: string
  seat: SeatView
  status: string
  selected: boolean
  onToggle: (seatId: string, status: string) => void
}) {
  const disabled = status === 'HELD' || status === 'BOOKED'
  return (
    <button
      type="button"
      data-seat={seat.id}
      aria-label={spoken(row, seat, selected ? 'selected' : status)}
      aria-pressed={selected}
      disabled={disabled}
      className={`grid min-h-11 min-w-11 place-items-center border border-ink text-xs ${paint(status, selected)}`}
      onClick={() => onToggle(seat.id, status)}
    >
      <span className="sr-only">{disabled ? status.toLowerCase() : seat.seatNumber}</span>
      {status === 'BOOKED' ? '×' : status === 'HELD' ? '–' : seat.seatNumber}
    </button>
  )
}

function Legend({ sample, label }: { sample: string; label: string }) {
  return (
    <span className="inline-flex items-center gap-2">
      <span className={`inline-block h-6 w-6 border border-ink ${sample}`} />
      {label}
    </span>
  )
}

function withAisles(seats: SeatView[]) {
  const cells: Array<SeatView | null> = []
  let previous = 0
  for (const seat of seats) {
    const gap = seat.seatNumber - previous - 1
    for (let i = 0; i < gap; i += 1) cells.push(null)
    cells.push(seat)
    previous = seat.seatNumber
  }
  return cells
}

function move(event: KeyboardEvent<HTMLDivElement>) {
  const key = event.key
  if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(key)) return
  const buttons = Array.from(event.currentTarget.querySelectorAll<HTMLButtonElement>('button'))
  const index = buttons.indexOf(document.activeElement as HTMLButtonElement)
  if (index < 0) return
  const row = buttons[index].closest('[role="group"]')
  const rows = Array.from(event.currentTarget.querySelectorAll<HTMLElement>('[role="group"]'))
  const rowIndex = rows.indexOf(row as HTMLElement)
  const inRow = row ? Array.from(row.querySelectorAll('button')) : []
  const column = inRow.indexOf(buttons[index])
  let next: HTMLButtonElement | undefined
  if (key === 'ArrowRight') next = buttons[index + 1]
  if (key === 'ArrowLeft') next = buttons[index - 1]
  if (key === 'ArrowDown') next = rows[rowIndex + 1]?.querySelectorAll('button')[column]
  if (key === 'ArrowUp') next = rows[rowIndex - 1]?.querySelectorAll('button')[column]
  if (!next) return
  event.preventDefault()
  next.focus()
}

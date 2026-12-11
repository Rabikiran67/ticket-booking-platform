import { useState } from 'react'
import { isApiError } from '@/api/client'
import { checkIn, fetchBooking, type Booking } from './api'

type Detector = {
  detect: (source: CanvasImageSource) => Promise<{ rawValue?: string }[]>
}

export function CheckInPage() {
  const [token, setToken] = useState('')
  const [message, setMessage] = useState('')
  const [booking, setBooking] = useState<Booking | null>(null)
  const canScan = typeof window !== 'undefined' && 'BarcodeDetector' in window

  async function submit(value: string) {
    setMessage('')
    setBooking(null)
    try {
      const result = await checkIn(value.trim())
      const details = await fetchBooking(result.bookingId)
      setBooking(details)
      setMessage('Checked in')
    } catch (error) {
      if (isApiError(error) && error.status === 409) setMessage('Already used')
      else setMessage('Invalid ticket')
    }
  }

  async function scan() {
    const DetectorCtor = (window as unknown as { BarcodeDetector: new (options: { formats: string[] }) => Detector }).BarcodeDetector
    const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
    const video = document.createElement('video')
    video.srcObject = stream
    await video.play()
    const detector = new DetectorCtor({ formats: ['qr_code'] })
    const found = await detector.detect(video)
    stream.getTracks().forEach((track) => track.stop())
    if (found[0]?.rawValue) {
      setToken(found[0].rawValue)
      await submit(found[0].rawValue)
    }
  }

  return (
    <article className="grid max-w-xl gap-4">
      <h1>Check in</h1>
      <form
        className="grid gap-3"
        onSubmit={(event) => {
          event.preventDefault()
          void submit(token)
        }}
      >
        <label htmlFor="ticket-token">Ticket token</label>
        <textarea id="ticket-token" className="min-h-28 border border-ink bg-paper p-2" value={token} onChange={(event) => setToken(event.target.value)} />
        <button type="submit" className="min-h-12 border border-accent bg-accent px-4 font-display text-lg uppercase text-accent-ink">
          Look up
        </button>
      </form>
      {canScan ? (
        <button type="button" className="min-h-12 w-fit border border-ink px-4" onClick={() => void scan()}>
          Scan with camera
        </button>
      ) : null}
      {message ? <p role="status">{message}</p> : null}
      {booking ? (
        <p>
          {booking.seats.map((seat) => seat.label).join(', ')}
          <br />
          {booking.status}
        </p>
      ) : null}
    </article>
  )
}

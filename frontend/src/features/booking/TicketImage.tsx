import { useEffect, useState } from 'react'
import { fetchTicketUrl } from './api'

export function TicketImage({ bookingId }: { bookingId: string }) {
  const [url, setUrl] = useState('')
  useEffect(() => {
    let objectUrl = ''
    let active = true
    fetchTicketUrl(bookingId)
      .then((next) => {
        if (!active) {
          URL.revokeObjectURL(next)
          return
        }
        objectUrl = next
        setUrl(next)
      })
      .catch(() => {
        if (active) setUrl('')
      })
    return () => {
      active = false
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [bookingId])
  if (!url) return <p>Preparing the ticket.</p>
  return <img src={url} alt="QR ticket" className="h-48 w-48 border border-ink bg-paper" />
}

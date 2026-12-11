import { useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { rupees } from '@/lib/dates'
import { payOrder, recallPayment } from './api'

export function PayPage() {
  const { bookingId = '' } = useParams()
  const navigate = useNavigate()
  const payment = recallPayment(bookingId)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')

  async function send(outcome: 'SUCCESS' | 'FAILURE') {
    if (!payment || pending) return
    setPending(true)
    try {
      await payOrder(payment.orderId, outcome)
      navigate(`/bookings/${bookingId}/status`)
    } catch {
      setError('The test gateway did not answer.')
      setPending(false)
    }
  }

  return (
    <article className="grid max-w-xl gap-6">
      <h1>Test payment gateway, no real money</h1>
      {payment ? <p className="font-display text-4xl">{rupees(payment.amount)}</p> : <p>This payment is not on this browser.</p>}
      {error ? <p className="text-danger">{error}</p> : null}
      <div className="flex flex-wrap gap-3">
        <button
          type="button"
          className="min-h-12 border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink disabled:opacity-50"
          disabled={!payment || pending}
          onClick={() => void send('SUCCESS')}
        >
          Pay successfully
        </button>
        <button
          type="button"
          className="min-h-12 border border-ink px-4 disabled:opacity-50"
          disabled={!payment || pending}
          onClick={() => void send('FAILURE')}
        >
          Simulate failure
        </button>
      </div>
    </article>
  )
}

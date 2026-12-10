import { apiClient } from '@/api/client'
import { getToken } from '@/lib/session'
import { problemFrom } from '@/api/problem'

export type SeatView = { id: string; seatNumber: number; seatType: string; price: number }
export type SeatRow = { rowLabel: string; seats: SeatView[] }
export type SeatLayout = { showId: string; screenName: string; rows: SeatRow[] }
export type SeatState = {
  seatId: string
  label: string
  seatType: string
  price: number
  status: string
}
export type Availability = { showId: string; seats: SeatState[] }
export type ShowDetails = {
  id: string
  startTime: string
  endTime: string
  event: { id: string; title: string }
  venueName: string
  screenName: string
  prices: { seatType: string; price: number }[]
}
export type HoldSeat = { seatId: string; label: string; seatType: string; price: number }
export type Hold = {
  holdId: string
  showId: string
  seats: HoldSeat[]
  totalAmount: number
  expiresAt: string
}
export type BookingSeat = { seatId: string; label: string; seatType: string; price: number }
export type Booking = {
  id: string
  showId: string
  status: string
  totalAmount: number
  seats: BookingSeat[]
  createdAt: string
}
export type BookingPage = { content: Booking[]; totalPages: number }
export type Checkout = {
  bookingId: string
  status: string
  expiresAt: string
  payment: { paymentId: string; checkoutUrl: string; amount: number } | null
}

export function fetchShow(showId: string) {
  return apiClient<ShowDetails>(`/api/v1/shows/${showId}`)
}

export function fetchLayout(showId: string) {
  return apiClient<SeatLayout>(`/api/v1/shows/${showId}/seats`)
}

export function fetchAvailability(showId: string) {
  return apiClient<Availability>(`/api/v1/shows/${showId}/availability`)
}

export function createHold(showId: string, seatIds: string[]) {
  return apiClient<Hold>(`/api/v1/shows/${showId}/holds`, {
    method: 'POST',
    body: JSON.stringify({ seatIds }),
  })
}

export function fetchHold(holdId: string) {
  return apiClient<Hold>(`/api/v1/holds/${holdId}`)
}

export function releaseHold(holdId: string) {
  return apiClient<void>(`/api/v1/holds/${holdId}`, { method: 'DELETE' })
}

export function createBooking(holdId: string, idempotencyKey: string) {
  return apiClient<Checkout>('/api/v1/bookings', {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify({ holdId }),
  })
}

export function fetchMyBookings() {
  return apiClient<BookingPage>('/api/v1/bookings/me?size=50')
}

export function fetchBooking(bookingId: string) {
  return apiClient<Booking>(`/api/v1/bookings/${bookingId}`)
}

export function cancelBooking(bookingId: string) {
  return apiClient<Booking>(`/api/v1/bookings/${bookingId}/cancel`, { method: 'POST' })
}

export function checkIn(ticketToken: string) {
  return apiClient<{ bookingId: string; checkedInAt: string }>('/api/v1/tickets/check-in', {
    method: 'POST',
    body: JSON.stringify({ ticketToken }),
  })
}

export async function payOrder(orderId: string, outcome: 'SUCCESS' | 'FAILURE') {
  const headers = new Headers({ 'Content-Type': 'application/json' })
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(`/mock-gateway/orders/${orderId}/pay`, {
    method: 'POST',
    headers,
    body: JSON.stringify({ outcome }),
  })
  if (!response.ok) throw await problemFrom(response)
}

export async function fetchTicketUrl(bookingId: string) {
  const headers = new Headers()
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(`/api/v1/bookings/${bookingId}/ticket.png`, { headers })
  if (!response.ok) throw await problemFrom(response)
  return URL.createObjectURL(await response.blob())
}

export function orderIdFrom(checkoutUrl: string) {
  const match = checkoutUrl.match(/\/mock-gateway\/orders\/([^/]+)\/pay/)
  return match?.[1] ?? ''
}

const selectionKey = (showId: string) => `tb.seats.${showId}`

export function saveSelection(showId: string, seatIds: string[]) {
  sessionStorage.setItem(selectionKey(showId), JSON.stringify(seatIds))
}

export function loadSelection(showId: string): string[] {
  try {
    const raw = sessionStorage.getItem(selectionKey(showId))
    const parsed: unknown = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed.filter((id): id is string => typeof id === 'string') : []
  } catch {
    return []
  }
}

export function idempotencyKey(holdId: string) {
  const key = `tb.idempotency.${holdId}`
  const existing = sessionStorage.getItem(key)
  if (existing) return existing
  const created = crypto.randomUUID()
  sessionStorage.setItem(key, created)
  return created
}

export function rememberPayment(bookingId: string, orderId: string, amount: number) {
  sessionStorage.setItem(`tb.pay.${bookingId}`, JSON.stringify({ orderId, amount }))
}

export function recallPayment(bookingId: string): { orderId: string; amount: number } | null {
  try {
    const raw = sessionStorage.getItem(`tb.pay.${bookingId}`)
    if (!raw) return null
    const parsed = JSON.parse(raw) as { orderId?: string; amount?: number }
    if (!parsed.orderId) return null
    return { orderId: parsed.orderId, amount: Number(parsed.amount ?? 0) }
  } catch {
    return null
  }
}

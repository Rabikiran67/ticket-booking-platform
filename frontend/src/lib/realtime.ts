import { useQueryClient, type QueryClient } from '@tanstack/react-query'
import { Client, type StompSubscription } from '@stomp/stompjs'
import { useEffect } from 'react'

export type SeatChange = { seatId: string; status: 'AVAILABLE' | 'HELD' | 'BOOKED' | string }

export type SeatUpdateMessage = {
  showId: string
  changes: SeatChange[]
  occurredAt: string
}

type Availability = {
  showId: string
  seats: { seatId: string; status: string }[]
}

const listeners = new Set<() => void>()
const messageHandlers = new Set<(message: SeatUpdateMessage) => void>()
let client: Client | null = null

export function pushSeatUpdate(message: SeatUpdateMessage) {
  messageHandlers.forEach((handler) => handler(message))
}

export function availabilityKey(showId: string) {
  return ['availability', showId] as const
}

export function applySeatUpdate(queryClient: QueryClient, showId: string, message: SeatUpdateMessage) {
  if (message.showId !== showId) return
  queryClient.setQueryData<Availability>(availabilityKey(showId), (current) => {
    if (!current) return current
    const next = new Map(message.changes.map((change) => [change.seatId, change.status]))
    return {
      ...current,
      seats: current.seats.map((seat) =>
        next.has(seat.seatId) ? { ...seat, status: next.get(seat.seatId) ?? seat.status } : seat,
      ),
    }
  })
}

function brokerUrl() {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws`
}

export function seatClient(): Client | null {
  if (import.meta.env.VITEST) return null
  if (client) return client
  const next = new Client({
    brokerURL: brokerUrl(),
    reconnectDelay: 1000,
    onConnect: () => {
      next.reconnectDelay = 1000
      listeners.forEach((listen) => listen())
    },
    onWebSocketClose: () => {
      next.reconnectDelay = Math.min(15000, Math.max(1000, next.reconnectDelay) * 2)
    },
  })
  next.activate()
  client = next
  return next
}

export function useSeatUpdates(showId: string, onMessage?: (message: SeatUpdateMessage) => void) {
  const queryClient = useQueryClient()
  useEffect(() => {
    if (!onMessage) return
    messageHandlers.add(onMessage)
    return () => {
      messageHandlers.delete(onMessage)
    }
  }, [onMessage])
  useEffect(() => {
    const socket = seatClient()
    if (!socket) return
    let subscription: StompSubscription | undefined
    const listen = () => {
      subscription?.unsubscribe()
      subscription = socket.subscribe(`/topic/shows/${showId}/seats`, (frame) => {
        const message = JSON.parse(frame.body) as SeatUpdateMessage
        applySeatUpdate(queryClient, showId, message)
        pushSeatUpdate(message)
      })
      void queryClient.invalidateQueries({ queryKey: availabilityKey(showId) })
    }
    listeners.add(listen)
    if (socket.connected) listen()
    return () => {
      listeners.delete(listen)
      subscription?.unsubscribe()
    }
  }, [queryClient, showId])
}

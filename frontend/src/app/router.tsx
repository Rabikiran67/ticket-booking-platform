import { createBrowserRouter } from 'react-router'
import { Layout, RequireAdmin, RequireAuth } from '@/app/layout'
import { LoginPage } from '@/features/auth/LoginPage'
import { ProfilePage } from '@/features/auth/ProfilePage'
import { RegisterPage } from '@/features/auth/RegisterPage'
import { BookingDetailPage } from '@/features/booking/BookingDetailPage'
import { BookingsPage } from '@/features/booking/BookingsPage'
import { CheckInPage } from '@/features/booking/CheckInPage'
import { CheckoutPage } from '@/features/booking/CheckoutPage'
import { PayPage } from '@/features/booking/PayPage'
import { SeatMapPage } from '@/features/booking/SeatMapPage'
import { StatusPage } from '@/features/booking/StatusPage'
import { EventPage } from '@/features/catalog/EventPage'
import { HomePage } from '@/features/catalog/HomePage'
import { NotFoundPage } from '@/features/catalog/NotFoundPage'
import { SearchPage } from '@/features/catalog/SearchPage'

export const routes = [
  {
    element: <Layout />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/events', element: <SearchPage /> },
      { path: '/events/:id', element: <EventPage /> },
      { path: '/shows/:id', element: <SeatMapPage /> },
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
      {
        element: <RequireAuth />,
        children: [
          { path: '/me', element: <ProfilePage /> },
          { path: '/checkout/:holdId', element: <CheckoutPage /> },
          { path: '/pay/:bookingId', element: <PayPage /> },
          { path: '/bookings', element: <BookingsPage /> },
          { path: '/bookings/:id/status', element: <StatusPage /> },
          { path: '/bookings/:id', element: <BookingDetailPage /> },
          {
            element: <RequireAdmin />,
            children: [{ path: '/admin/check-in', element: <CheckInPage /> }],
          },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]

export const router = createBrowserRouter(routes)

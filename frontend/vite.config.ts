import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import path from 'node:path'
import { defineConfig } from 'vitest/config'

const user = 'http://localhost:8081'
const catalog = 'http://localhost:8082'
const booking = 'http://localhost:8083'
const payment = 'http://localhost:8084'

// Vite matches proxy keys in order. A key that starts with ^ is a regular expression.
// The booking paths under /shows are listed before the catalog /shows prefix,
// otherwise a hold or an availability read would be sent to the wrong service.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': path.resolve(import.meta.dirname, 'src') },
  },
  server: {
    proxy: {
      '^/api/v1/shows/[^/]+/availability': { target: booking, changeOrigin: true },
      '^/api/v1/shows/[^/]+/holds': { target: booking, changeOrigin: true },
      '/api/v1/holds': { target: booking, changeOrigin: true },
      '/api/v1/bookings': { target: booking, changeOrigin: true },
      '/api/v1/tickets': { target: booking, changeOrigin: true },
      '/ws': { target: booking, ws: true, changeOrigin: true },
      '/mock-gateway': { target: payment, changeOrigin: true },
      '/api/v1/payments': { target: payment, changeOrigin: true },
      '/api/v1/admin/users': { target: user, changeOrigin: true },
      '/api/v1/auth': { target: user, changeOrigin: true },
      '/api/v1/users': { target: user, changeOrigin: true },
      '/api/v1/search': { target: catalog, changeOrigin: true },
      '/api/v1/cities': { target: catalog, changeOrigin: true },
      '/api/v1/events': { target: catalog, changeOrigin: true },
      '/api/v1/shows': { target: catalog, changeOrigin: true },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    // Playwright specs live in e2e/ and use a different test runner.
    include: ['src/**/*.{test,spec}.{ts,tsx}'],
  },
})

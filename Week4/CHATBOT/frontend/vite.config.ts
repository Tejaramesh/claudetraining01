import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// The browser only ever calls the relative path /api. In development Vite forwards it to the
// Spring Boot backend, so no CORS setup, no backend URL and no key are baked into the bundle.
// BACKEND_URL (no VITE_ prefix, so it is never exposed to client code) lets you point the dev proxy
// at a different port, for example when 8080 is already taken: BACKEND_URL=http://localhost:8081
const backendUrl = process.env.BACKEND_URL ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': backendUrl,
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./tests/setup.ts'],
  },
})

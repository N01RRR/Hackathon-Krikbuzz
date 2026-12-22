import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// /api and /ws are proxied to Spring Boot (port 8080) for the later wiring step.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/ws': { target: 'ws://localhost:8080', ws: true },
    },
  },
})

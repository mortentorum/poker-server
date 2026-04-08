import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      // Use 127.0.0.1 instead of localhost to avoid Node.js DNS resolution
      // trying IPv6 (::1) first, which fails when Quarkus binds IPv4 only.
      '/api': 'http://127.0.0.1:8080',
      '/ws': {
        target: 'ws://127.0.0.1:8080',
        ws: true,
      },
    },
  },
})

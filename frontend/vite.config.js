import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],

  // Logic that can be pulled out of a component is tested as plain .js by
  // `node --test`, which cannot parse JSX. Tests that have to mount a
  // component — the ones that catch lifecycle faults such as StrictMode's
  // double setup — live in .test.jsx and run here instead.
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.jsx'],
  },

  server: {
    proxy: {
      '/api': {
        target: 'http' + '://' + 'localhost:8080',
        changeOrigin: true,
      },
    },
  },
})

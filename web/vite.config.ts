import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  // Share the single gitignored root `.env` with the Android app.
  envDir: '..',
  envPrefix: ['VITE_', 'TMDB_', 'LIBRARY_'],
  server: {
    host: true,
  },
})

import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Le client Web n'appelle QUE l'API Gateway (VITE_API_URL, par défaut http://localhost:8888).
export default defineConfig({
  plugins: [react()],
  server: { port: 3000 },
})

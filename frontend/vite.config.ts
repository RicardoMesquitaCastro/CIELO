import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'API_')
  const proxy = { '/api': { target: env.API_PROXY_TARGET || 'http://localhost:8080' } }
  return { plugins: [react()], server: { proxy }, preview: { proxy } }
})

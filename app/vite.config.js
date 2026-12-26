import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

const apiTarget = process.env.APP_API_PROXY || 'http://localhost:8080'
const wsTarget = apiTarget.replace(/^https:/i, 'wss:').replace(/^http:/i, 'ws:')

export default defineConfig({
  base: process.env.H5_BASE || '/',
  plugins: [uni()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: apiTarget,
        changeOrigin: true,
        secure: false
      },
      // H5 开发态 WebSocket 走代理，便于接收分享链接/提醒等实时消息
      '/ws': {
        target: wsTarget,
        ws: true,
        changeOrigin: true,
        secure: false
      }
    }
  }
})

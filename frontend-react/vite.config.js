import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { posix } from 'node:path'

// El proxy evita problemas de CORS: la web llama a rutas de su mismo origen y Vite las reenvia.
//   /api y /files  -> Spring Boot (usuario)
//   /django/...    -> Django (administracion); se quita el prefijo /django
const SPRING = process.env.VITE_SPRING_URL || 'http://localhost:8080'
const DJANGO = process.env.VITE_DJANGO_URL || 'http://127.0.0.1:8000'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': SPRING,
      '/files': SPRING,
      '/django': {
        target: DJANGO,
        rewrite: (ruta) => ruta.replace(/^\/django/, ''),
        // El motor de IA y el admin de Django solo los usa Spring directamente (como en deploy/Caddyfile).
        // Por el proxy todo llega desde 127.0.0.1 y Django lo tomaría por un cliente interno.
        bypass: (req, res) => {
          let ruta
          try {
            ruta = posix.normalize(decodeURIComponent((req.url || '').split('?')[0])).toLowerCase()
          } catch {
            ruta = null // %xx mal formado: se rechaza
          }
          if (ruta === null || !ruta.startsWith('/django/') || /^\/django\/(api\/ia|admin)(\/|$)/.test(ruta)) {
            res.statusCode = 404
            res.end('No encontrado')
            return false
          }
        },
      },
    },
  },
})

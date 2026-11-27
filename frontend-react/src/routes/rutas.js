// Unica fuente de rutas de la web (equivale a Routes.kt en el movil)
export const RUTAS = {
  WELCOME: '/',
  ACCESO: '/acceso',
  TERMINOS: '/terminos',
  HOME: '/inicio',
  ESCANEAR: '/escanear',
  FICHA: '/ficha',
  JARDIN: '/jardin',
  MISIONES: '/misiones',
  LOGROS: '/logros',
  TIENDA: '/tienda',
  COLECCION: '/coleccion',
  PERFIL: '/perfil',
  EDITAR_DATOS: '/perfil/editar',
  CATALOGO: '/catalogo',
  HISTORIAL: '/historial',
  DEMO_PLANTA: '/demo-planta',
}

// Tienda abierta en una pestana: /tienda?pestana=INVERNADERO (MACETA, INVERNADERO, FONDO o ABONO)
export const rutaTienda = (pestana) => `${RUTAS.TIENDA}?pestana=${pestana}`

// Rutas del panel de administracion
export const RUTAS_ADMIN = {
  LOGIN: '/admin',
  DASHBOARD: '/admin/dashboard',
  EVENTOS: '/admin/eventos',
  CATALOGO: '/admin/catalogo',
  MISIONES: '/admin/misiones',
  LOGROS: '/admin/logros',
  TIENDA: '/admin/tienda',
  JUEGO: '/admin/juego',
  TIPOS_EVENTO: '/admin/tipos-evento',
}

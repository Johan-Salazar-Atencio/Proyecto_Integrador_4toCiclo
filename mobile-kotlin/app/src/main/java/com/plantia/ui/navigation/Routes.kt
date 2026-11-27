package com.plantia.ui.navigation

import com.plantia.ui.collection.CollectionScreen
import com.plantia.ui.detail.CollectionDetailScreen
import com.plantia.ui.detail.PlantDetailScreen
import com.plantia.ui.garden.VirtualGardenScreen
import com.plantia.ui.scan.ScanScreen

/** Rutas de la app. Las que reciben argumentos exponen un helper para construirlas. */
object Routes {
    /**
     * Pantalla con la que abre la app (QA-56): con una sesion guardada va directo al inicio; antes siempre abria la
     * bienvenida y pedia la clave aunque la sesion siguiera valida (y tras tocar una notificacion caia ahi, QA-63).
     */
    fun inicial(tokenGuardado: String): String = if (tokenGuardado.isNotBlank()) HOME else WELCOME

    // Entrada
    const val WELCOME = "welcome"
    const val TERMINOS = "terminos"

    const val ARG_MODO = "modo"
    const val AUTH = "auth/{$ARG_MODO}"

    fun auth(registro: Boolean) = "auth/${if (registro) "registro" else "login"}"

    // App
    const val HOME = "home"
    const val SCAN = "ScanScreen"
    const val HISTORIAL = "historial"
    const val VIRTUAL_GARDEN = "VirtualGardenScreen"
    const val COLLECTION = "CollectionScreen"
    /** La coleccion abierta en las plantas virtuales: a donde llevan las misiones de cuidado y de evento. */
    const val COLLECTION_DIGITALES = "CollectionScreen/digitales"
    const val TIENDA = "tienda"
    /** Pestana con que abre la tienda (MACETA, INVERNADERO, FONDO o ABONO); va en el savedStateHandle de la entrada. */
    const val ARG_PESTANA_TIENDA = "pestana"
    const val MISIONES = "misiones"
    const val LOGROS = "logros"
    const val PERFIL = "perfil"
    const val EDITAR_DATOS = "editar_datos"

    const val ARG_PLANT_ID = "plantId"
    const val PLANT_DETAIL = "PlantDetailScreen/{$ARG_PLANT_ID}"

    fun plantDetail(plantId: String) = "PlantDetailScreen/$plantId"

    const val ARG_COLECCION_ID = "coleccionId"
    const val COLLECTION_DETAIL = "CollectionDetailScreen/{$ARG_COLECCION_ID}"

    fun collectionDetail(id: Int) = "CollectionDetailScreen/$id"

    // Catalogo
    const val CATALOGO = "catalogo"
    const val ARG_CATALOGO_ID = "id"
    const val CATALOGO_DETALLE = "catalogo/{$ARG_CATALOGO_ID}"

    fun catalogoDetalle(id: Int) = "catalogo/$id"
}

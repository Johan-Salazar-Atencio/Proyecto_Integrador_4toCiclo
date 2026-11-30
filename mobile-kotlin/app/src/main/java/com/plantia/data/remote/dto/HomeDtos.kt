package com.plantia.data.remote.dto

import retrofit2.Response

/**
 * Contrato de respuesta de Spring Boot para la pantalla Home.
 *
 * Los nombres de campo replican exactamente los `record` de Java para que
 * Gson los deserialice sin anotaciones. Los endpoints que pueden devolver
 * 204 (sin contenido) se invocan con `Response<...>` para poder distinguir
 * "vacio" de "error".
 */

/** GET /api/v1/accesos */
data class QuickAccessDto(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val icon: String = "",
    val backgroundColor: String = "",
    val iconColor: String = ""
)

/** GET /api/v1/usuarios/me */
data class UserSummaryDto(
    val name: String = "",
    val level: Int = 0,
    val badge: String = "",
    val leaves: Int = 0,
    val experience: Int = 0,
    val experienceToNextLevel: Int = 0,
    val profileImageUrl: String? = null,
    val streakDays: Int = 0,
    val experienceFromLevel: Int = 0,
    val regionCode: String = "",
    val greenhouseCode: String = "SELVA",
    val email: String = ""
)

/** GET /api/v1/eventos/activo (204 si no hay desastre activo) */
data class WeatherAlertDto(
    val title: String = "",
    val description: String = "",
    val severity: String = "MEDIUM",
    val timeRemaining: String = "",
    val actionText: String = "",
    val disasterType: String = "",
    val phase: String = "PICO",
    val eventName: String? = null,
    val imageUrl: String? = null,
    val info: String? = null,
    val tip: String? = null,
    val endsInSeconds: Long? = null
)

/** GET /api/v1/plantas/activa (204 si no tiene plantas), GET /api/v1/plantas y acciones sobre una planta. */
data class PlantSummaryDto(
    val name: String = "",
    val species: String = "",
    val healthPercent: Int = 0,
    val humidityPercent: Int = 0,
    val lightPercent: Int = 0,
    val lastWatered: String = "",
    val imageUrl: String? = null,
    val id: Int? = null,
    val fotoUrl: String? = null,
    val activa: Boolean = false,
    val refugiada: Boolean = false,
    val apariencia: AparienciaDto? = null,
    val diasCuidados: Int = 0,
    val diasTotales: Int = 0,
    val fase: String? = null,
    val enRecuperacion: Boolean = false,
    val recuperacionSegundos: Long? = null,
    val golpeTipo: String? = null,
    val costoRevivir: Int? = null,
    val enBaul: Boolean = false,
    val macetaCodigo: String = "TERRACOTA",
    /** Veces que aun se puede usar "Abonar" hoy en esta planta; null si el servidor no lo manda. */
    val abonosRestantes: Int? = null,
    /** XP y logros ganados con la accion (digitalizar, cuidar); solo llega en esas respuestas. */
    val progreso: ProgresoDto? = null,
    /** true al digitalizar una especie que ya estaba en el jardin: el servidor no la reinicio (QA-04). */
    val yaEnJardin: Boolean = false
)

data class AparienciaDto(
    val forma: String? = null,
    val colorHoja: String? = null,
    val tieneFlor: Boolean? = null,
    val colorFlor: String? = null,
    val tieneFruto: Boolean? = null,
    val colorFruto: String? = null,
    val especie: String? = null
)

/** GET /api/v1/misiones/diaria (204 si no hay misiones activas) */
data class DailyMissionDto(
    val id: String = "",
    val title: String = "",
    val reward: String = "",
    val progress: Float = 0f,
    val currentCount: Int = 0,
    val targetCount: Int = 0,
    val isCompleted: Boolean = false,
    val kind: String? = null,
    val eventType: String? = null,
    val endsInSeconds: Long? = null,
    val type: String? = null
)

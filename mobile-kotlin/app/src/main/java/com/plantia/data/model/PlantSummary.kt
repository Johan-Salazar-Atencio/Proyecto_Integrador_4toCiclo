package com.plantia.data.model

data class PlantSummary(
    val name: String,
    val species: String,
    val healthPercent: Int,
    val humidityPercent: Int,
    val lightPercent: Int,
    val lastWatered: String,
    val imageUrl: String? = null,
    /** Id de la planta digital en el backend; null en datos de ejemplo. */
    val id: Int? = null,
    /** Planta que se muestra en el jardin. */
    val activa: Boolean = false,
    /** true mientras la planta esta a resguardo de un desastre. */
    val refugiada: Boolean = false,
    /** Rasgos de la planta adulta que dio la IA (forma y colores); null = dibujo por defecto. */
    val apariencia: Apariencia? = null,
    /** Dias con cuidado contados y dias necesarios para crecer del todo (0 si el servidor no los manda). */
    val diasCuidados: Int = 0,
    val diasTotales: Int = 0,
    /** Fase de la planta: SEMILLA, BROTE, ADULTA o MUERTA (vacia si el servidor no la manda). */
    val fase: String = "",
    /** Golpeada por un evento: solo el abono la salva antes de que se acabe el plazo. */
    val enRecuperacion: Boolean = false,
    /** Segundos que quedan para abonarla; null si no esta en recuperacion. */
    val recuperacionSegundos: Long? = null,
    /** Evento que la golpeo y cuya animacion aun no se vio (null = ninguna pendiente). */
    val golpeTipo: String? = null,
    /** Hojas que cuesta revivirla; solo llega cuando la planta esta muerta. */
    val costoRevivir: Int? = null,
    /** Guardada en el baul: congelada, solo ocupa espacio y no se cuida. */
    val enBaul: Boolean = false,
    /** Codigo de la maceta que tiene puesta (TERRACOTA si no eligio otra). */
    val macetaCodigo: String = "TERRACOTA",
    /** Veces que aun se puede usar "Abonar" hoy (tope diario por planta); null = sin dato, no se limita. */
    val abonosRestantes: Int? = null,
    /** Respuesta de digitalizar una especie que ya estaba: no se reinicio (QA-04). */
    val yaEnJardin: Boolean = false
) {
    /** Murio por no abonarla a tiempo: se puede revivir a cambio de hojas. */
    val muerta: Boolean get() = fase == "MUERTA"

    /** El evento ya esta prevenido (a resguardo) o la planta no se puede proteger. */
    val protegida: Boolean get() = refugiada
}

/** Apariencia que da la IA al escanear; cada campo ausente toma el valor por defecto del sprite. */
data class Apariencia(
    val forma: String? = null,
    val colorHoja: String? = null,
    val tieneFlor: Boolean? = null,
    val colorFlor: String? = null,
    val tieneFruto: Boolean? = null,
    val colorFruto: String? = null,
    /** Especie con dibujo propio en el jardin (la reconoce el servidor); null = se dibuja segun la forma. */
    val especie: String? = null
)

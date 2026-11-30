package com.plantia.ui.detail

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plantia.data.remote.dto.CuidadoSeccionDto
import com.plantia.ui.escena.tamanoPixelArt
import com.plantia.ui.logros.animacionesQuitadas
import com.plantia.ui.theme.AmberLight
import com.plantia.ui.theme.BackgroundLight
import com.plantia.ui.theme.BlueLight
import com.plantia.ui.theme.DividerColor
import com.plantia.ui.theme.GreenLight
import com.plantia.ui.theme.Primario
import com.plantia.ui.theme.RojoClaro
import com.plantia.ui.theme.SurfaceWhite
import com.plantia.ui.theme.TextPrimary
import com.plantia.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/** Etiqueta, emoji y fondo de cada tipo de cuidado: los mismos que `estiloDe` de la web (mapeo.js). */
internal data class EstiloCuidado(val texto: String, val emoji: String, val fondo: Color)

@Composable
internal fun estiloCuidado(tipo: String?): EstiloCuidado = when (tipo?.uppercase()) {
    "RIEGO" -> EstiloCuidado("Riego", "💧", BlueLight)
    "LUZ" -> EstiloCuidado("Luz solar", "☀️", AmberLight)
    "TEMPERATURA" -> EstiloCuidado("Clima", "🌡️", RojoClaro)
    "SUSTRATO" -> EstiloCuidado("Sustrato", "🌱", GreenLight)
    "PODA" -> EstiloCuidado("Poda", "✂️", GreenLight)
    "ABONO" -> EstiloCuidado("Abono", "🍃", GreenLight)
    else -> EstiloCuidado("Cuidado", "ℹ️", BackgroundLight)
}

private const val MS_ICONO = 140L
private const val MS_TOCADA = 1_600L
private val LIMA = Color(0xFFA3E635)
private val SOBRE_LIMA = Color(0xFF10231A)

/** Icono del cuidado en pixel art (16x16 a escala entera); se anima mientras [activo]. */
@Composable
private fun IconoCuidado(tipo: String?, activo: Boolean, fondo: Color, reducido: Boolean) {
    val cuadros = remember(tipo) { Array(FOTOGRAMAS_ICONO) { pixelesCuidado(tipo, it) } }
    val reposo = fotogramaReposo(tipo)
    var k by remember(tipo) { mutableIntStateOf(reposo) }
    LaunchedEffect(activo, reducido, tipo) {
        if (!activo || reducido) {
            k = reposo
            return@LaunchedEffect
        }
        k = 0
        while (true) {
            delay(MS_ICONO)
            k = (k + 1) % FOTOGRAMAS_ICONO
        }
    }
    val lado = tamanoPixelArt(LADO_ICONO, LADO_ICONO, 48.dp)
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(fondo),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(lado.width, lado.height)) {
            val u = size.width / LADO_ICONO
            for (p in cuadros[k]) drawRect(Color(p.color), Offset(p.x * u, p.y * u), Size(u, u))
        }
    }
}

/**
 * Un cuidado de la ficha, interactivo (igual que TarjetaCuidado.jsx de la web):
 * - al tocarla se eleva, su icono pixel cobra vida y se voltea: el consejo en pasos y su dato rapido;
 * (Sin "Lo hice hoy": la ficha es de una planta escaneada, que el jugador quiza ni digitalice.)
 */
@Composable
internal fun TarjetaCuidado(cuidado: CuidadoSeccionDto, modifier: Modifier = Modifier) {
    val estilo = estiloCuidado(cuidado.tipo)
    val texto = cuidado.contenido.orEmpty().trim()
    val titulo = cuidado.titulo?.takeIf { it.isNotBlank() && it != estilo.texto } ?: estilo.texto
    val pasos = remember(texto) { pasosDe(texto) }
    val dato = remember(texto) { datoRapido(texto) }
    val reducido = animacionesQuitadas()

    var volteada by remember { mutableStateOf(false) }
    var tocada by remember { mutableIntStateOf(0) }
    var activoPorToque by remember { mutableStateOf(false) }
    LaunchedEffect(tocada) {
        if (tocada == 0) return@LaunchedEffect
        activoPorToque = true
        delay(MS_TOCADA)
        activoPorToque = false
    }

    val interaccion = remember { MutableInteractionSource() }
    val presionada by interaccion.collectIsPressedAsState()
    val elevacion by animateDpAsState(if (presionada && !reducido) (-3).dp else 0.dp, label = "elevacion")
    val giro by animateFloatAsState(
        targetValue = if (volteada) 180f else 0f,
        animationSpec = if (reducido) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "giro"
    )
    val alFrente = giro <= 90f

    Box(modifier.graphicsLayer { translationY = elevacion.toPx() }) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
            border = BorderStroke(1.dp, DividerColor),
            elevation = CardDefaults.cardElevation(defaultElevation = if (presionada) 6.dp else 0.dp)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Las dos caras ocupan el mismo hueco: la tarjeta mide lo que la mas alta, como en la web
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            rotationY = giro
                            cameraDistance = 12f * density
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(interactionSource = interaccion, indication = null, role = Role.Button) {
                            volteada = !volteada
                            tocada++
                        }
                        .semantics {
                            contentDescription = "${estilo.texto}: $titulo"
                            stateDescription = if (volteada) "Mostrando los pasos. Toca para volver" else "Toca para ver los pasos"
                        }
                ) {
                    Frente(
                        estilo, titulo, texto, cuidado.tipo, activo = presionada || activoPorToque, reducido = reducido,
                        modifier = Modifier
                            .graphicsLayer { alpha = if (alFrente) 1f else 0f }
                            .then(if (alFrente) Modifier else Modifier.clearAndSetSemantics { })
                    )
                    Reverso(
                        estilo, dato, pasos,
                        modifier = Modifier
                            .graphicsLayer {
                                rotationY = 180f
                                alpha = if (alFrente) 0f else 1f
                            }
                            .then(if (alFrente) Modifier.clearAndSetSemantics { } else Modifier)
                    )
                }
            }
        }
    }
}

@Composable
private fun Frente(
    estilo: EstiloCuidado,
    titulo: String,
    texto: String,
    tipo: String?,
    activo: Boolean,
    reducido: Boolean,
    modifier: Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconoCuidado(tipo, activo, estilo.fondo, reducido)
            Column {
                Etiqueta(estilo.texto)
                Text(titulo, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        }
        Text(texto, fontSize = 14.5.sp, lineHeight = 22.sp, color = TextSecondary)
        Pista("↻ Ver pasos")
    }
}

@Composable
private fun Reverso(estilo: EstiloCuidado, dato: String?, pasos: List<String>, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Etiqueta(estilo.texto)
            if (dato != null) {
                Text(
                    dato,
                    modifier = Modifier.clip(CircleShape).background(LIMA).padding(horizontal = 12.dp, vertical = 4.dp),
                    color = SOBRE_LIMA,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            pasos.forEachIndexed { i, paso ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}.", fontSize = 14.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, color = Primario)
                    Text(paso, fontSize = 14.5.sp, lineHeight = 21.sp, color = TextPrimary)
                }
            }
        }
        Pista("↺ Volver")
    }
}

@Composable
private fun Etiqueta(texto: String) {
    Text(texto.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = TextSecondary)
}

@Composable
private fun Pista(texto: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(texto, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Primario)
    }
}

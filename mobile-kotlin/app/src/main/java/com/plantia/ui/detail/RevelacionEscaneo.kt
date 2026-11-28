package com.plantia.ui.detail

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.plantia.data.mapper.toDomain
import com.plantia.data.remote.dto.ScanResultDto
import com.plantia.ui.escena.tamanoPixelArt
import com.plantia.ui.logros.PausarLogros
import com.plantia.ui.logros.animacionesQuitadas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

// Lo primero que se ve al escanear (igual que RevelacionEscaneo.jsx de la web): la foto se escanea, se pixela y se
// revela su gemela pixel adulta ("Asi crecera"), y sube una carta con lo esencial y una sola accion principal:
// adoptarla en el jardin. La ficha completa queda detras, a un toque ("Ver ficha completa").
//
// Fases: escanea -> pixela -> revela -> carta. Tocar en cualquier momento salta a la carta; con las animaciones
// del sistema quitadas se abre directamente en la carta.

private enum class Fase { ESCANEA, PIXELA, REVELA, CARTA }

private const val MS_ESCANEA = 1_100L
private val PASOS_PIXEL = intArrayOf(48, 32, 20, 12, 8) // lado de la foto en pixeles: cada paso mas grueso
private const val MS_PASO = 160L
private const val MS_REVELA = 650L

private val Fondo = Brush.radialGradient(listOf(Color(0xFF1D3B2C), Color(0xFF0C1712)), radius = 1400f)
private val FondoEscena = Brush.radialGradient(0f to Color(0xFF2F5B3F), 0.6f to Color(0xFF183326), 1f to Color(0xFF10241A))
private val TintaCarta = Color(0xFF10231A)
private val Lima = Color(0xFFA3E635)
private val LimaSombra = Color(0xFF65A30D)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RevelacionEscaneo(
    resultado: ScanResultDto,
    avisoJardin: String?,
    yaEnJardin: Boolean,
    puedeDigitalizar: Boolean,
    ocupado: Boolean,
    onAdoptar: () -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    val reducido = animacionesQuitadas()
    var fase by rememberSaveable { mutableStateOf(if (reducido) Fase.CARTA else Fase.ESCANEA) }
    val enCarta = fase == Fase.CARTA

    // Los logros del escaneo esperan a que se cierre la revelacion (si no, las dos pantallas se tapan)
    PausarLogros()
    // Atras abre la ficha completa, como Escape en la web
    BackHandler(onBack = onCerrar)

    // Fondo oscuro: iconos claros en la barra de estado mientras esta abierta
    val vista = LocalView.current
    if (!vista.isInEditMode) {
        DisposableEffect(Unit) {
            val control = (vista.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, vista) }
            val antes = control?.isAppearanceLightStatusBars
            control?.isAppearanceLightStatusBars = false
            onDispose { antes?.let { control.isAppearanceLightStatusBars = it } }
        }
    }

    // Linea de tiempo (una sola vez): saltar a la carta no la reinicia
    LaunchedEffect(Unit) {
        if (fase != Fase.ESCANEA) return@LaunchedEffect
        delay(MS_ESCANEA)
        if (fase == Fase.CARTA) return@LaunchedEffect
        fase = Fase.PIXELA
        delay(PASOS_PIXEL.size * MS_PASO)
        if (fase == Fase.CARTA) return@LaunchedEffect
        fase = Fase.REVELA
        delay(MS_REVELA)
        fase = Fase.CARTA
    }

    val saltar = { if (!enCarta) fase = Fase.CARTA }
    Box(
        Modifier
            .fillMaxSize()
            .background(Fondo)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { saltar() }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
        ) {
            Spacer(Modifier.height(8.dp))
            Escena(resultado, fase)
            if (!enCarta) {
                Text(
                    if (fase == Fase.ESCANEA) "Analizando tu planta…" else "Creando su gemela pixel…",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = Color(0xFFB9D3C1),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            AnimatedVisibility(
                visible = enCarta,
                enter = if (reducido) fadeIn(tween(0)) else slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(tween(300))
            ) {
                Carta(resultado, avisoJardin, yaEnJardin, puedeDigitalizar, ocupado, onAdoptar, onGuardar, onCerrar)
            }
        }
        if (!enCarta) {
            Text(
                "Saltar",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .systemBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable { saltar() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = Color(0xFFD7E7DC),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Escena de 256 dp (la gemela de 64x64 a escala entera): foto, pixelado, destello y gemela. */
@Composable
private fun Escena(resultado: ScanResultDto, fase: Fase) {
    val contexto = LocalContext.current
    val foto = resultado.imagenUrl?.takeIf { it.isNotBlank() }
    val apariencia = remember(resultado.apariencia) { resultado.apariencia?.toDomain() }

    // La foto, cargada como Bitmap para pixelarla: un cuadro por paso (centro cuadrado, cada vez mas chico)
    var pasos by remember(foto) { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(foto) {
        if (foto == null) return@LaunchedEffect
        val bitmap = runCatching {
            val r = contexto.imageLoader.execute(ImageRequest.Builder(contexto).data(foto).allowHardware(false).build())
            (r as? SuccessResult)?.drawable?.toBitmap()
        }.getOrNull() ?: return@LaunchedEffect
        pasos = withContext(Dispatchers.Default) {
            val lado = min(bitmap.width, bitmap.height)
            val cuadrado = Bitmap.createBitmap(bitmap, (bitmap.width - lado) / 2, (bitmap.height - lado) / 2, lado, lado)
            PASOS_PIXEL.map { n -> Bitmap.createScaledBitmap(cuadrado, n, n, true).asImageBitmap() }
        }
    }
    var paso by remember { mutableIntStateOf(0) }
    LaunchedEffect(fase) {
        if (fase != Fase.PIXELA) return@LaunchedEffect
        paso = 0
        while (paso < PASOS_PIXEL.size - 1) {
            delay(MS_PASO)
            paso++
        }
    }

    val sinFoto = foto == null || pasos.isEmpty()
    val verFoto = foto != null && (fase == Fase.ESCANEA || (fase == Fase.PIXELA && pasos.isEmpty()))
    val verPixel = fase == Fase.PIXELA && pasos.isNotEmpty()
    val verGemela = fase == Fase.REVELA || fase == Fase.CARTA || (fase == Fase.PIXELA && sinFoto && foto == null)
    val alfaFoto by animateFloatAsState(if (verFoto) 1f else 0f, tween(250), label = "foto")
    val alfaGemela by animateFloatAsState(if (verGemela) 1f else 0f, tween(350), label = "gemela")
    val escalaGemela by animateFloatAsState(
        if (verGemela) 1f else 0.6f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow), label = "escala"
    )

    val lado = tamanoPixelArt(64, 64, 256.dp)
    Box(
        Modifier
            .size(lado.width, lado.height)
            .shadow(24.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(FondoEscena)
            .border(2.dp, Color(0xFF2F5B3F), RoundedCornerShape(28.dp))
    ) {
        if (foto != null) {
            AsyncImage(
                model = foto,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().alpha(alfaFoto)
            )
        }
        if (verPixel) {
            val cuadro = pasos[paso.coerceIn(0, pasos.lastIndex)]
            Canvas(Modifier.matchParentSize()) {
                drawImage(
                    cuadro,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.None
                )
            }
        }
        if (fase == Fase.ESCANEA) LineaEscaneo()
        if (fase == Fase.REVELA) Destello()
        GemelaPixel(
            apariencia,
            "Gemela pixel de ${resultado.nombreComun}",
            Modifier.matchParentSize().graphicsLayer {
                alpha = alfaGemela
                scaleX = escalaGemela
                scaleY = escalaGemela
            }
        )
        if (verGemela) {
            Text(
                "Así crecerá",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .clip(CircleShape)
                    .background(Color(0xB80C1712))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                color = Color(0xFFD9F99D),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/** Linea lima que barre la foto de arriba abajo en 1,1 s. */
@Composable
private fun LineaEscaneo() {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { avance.animateTo(1f, tween(MS_ESCANEA.toInt(), easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        val alto = size.height * 0.26f
        // De -100 % a 390 % de su propio alto, como la web
        val y = -alto + avance.value * alto * 4.9f
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.85f to Color(0x8CA3E635), 1f to Color(0xFFD9F99D),
                startY = y, endY = y + alto
            ),
            topLeft = androidx.compose.ui.geometry.Offset(0f, y),
            size = androidx.compose.ui.geometry.Size(size.width, alto)
        )
        drawRect(
            Color(0xFFECFCCB),
            topLeft = androidx.compose.ui.geometry.Offset(0f, y + alto - 2.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())
        )
    }
}

/** Destello blanco al aparecer la gemela. */
@Composable
private fun Destello() {
    val alfa = remember { Animatable(0.95f) }
    LaunchedEffect(Unit) { alfa.animateTo(0f, tween(MS_REVELA.toInt(), easing = LinearEasing)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = alfa.value }.background(Color.White))
}

/** Carta con lo esencial y una sola accion principal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Carta(
    resultado: ScanResultDto,
    avisoJardin: String?,
    yaEnJardin: Boolean,
    puedeDigitalizar: Boolean,
    ocupado: Boolean,
    onAdoptar: () -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    val nueva = resultado.nuevoEnColeccion
    val progreso = resultado.progreso
    val premio = listOfNotNull(
        progreso?.xpGanado?.takeIf { it > 0 }?.let { "+$it XP" },
        progreso?.monedasGanadas?.takeIf { it > 0 }?.let { "+$it 🍃" }
    )
    val precision = resultado.etiquetaPrecision()
    val cuidados = resultado.tarjetasCuidado().take(3)
    Column(
        Modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .shadow(28.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFFF8FBF7))
            // La carta no salta a ningun lado: consume el toque
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (nueva) "✨ ¡Especie nueva!" else "📖 Ya la conocías",
            modifier = Modifier
                .clip(CircleShape)
                .background(if (nueva) Color(0xFFECFCCB) else Color(0xFFE7EFE9))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            color = if (nueva) Color(0xFF3F6212) else Color(0xFF3F5A4A),
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            resultado.nombreComun.orEmpty(),
            color = TintaCarta,
            fontSize = 26.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        resultado.nombreCientifico?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = Color(0xFF5B7465), fontStyle = FontStyle.Italic, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        if (precision != null || premio.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                precision?.let { Dato("🎯 $it", Color(0xFFEEF4EF), Color(0xFF46604F)) }
                if (premio.isNotEmpty()) Dato(premio.joinToString(" · "), Color(0xFFFEF3C7), Color(0xFF92400E))
            }
        }
        if (cuidados.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                cuidados.forEach { c ->
                    val estilo = estiloCuidado(c.tipo)
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(estilo.fondo)
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(estilo.emoji, fontSize = 18.sp)
                        Text(
                            c.titulo?.takeIf { it.isNotBlank() } ?: estilo.texto,
                            color = TintaCarta,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        avisoJardin?.let {
            Text(it, color = Color(0xFF3F5A4A), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        BotonAdoptar(
            texto = when {
                ocupado -> "Un momento…"
                yaEnJardin -> "🪴 Ver en mi jardín"
                else -> "🌱 Adoptar en mi jardín"
            },
            enabled = puedeDigitalizar && !ocupado,
            onClick = onAdoptar
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Secundario("💾 Solo guardar", !ocupado, onGuardar, Modifier.weight(1f))
            Secundario("Ver ficha completa", true, onCerrar, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Dato(texto: String, fondo: Color, color: Color) {
    Text(
        texto,
        modifier = Modifier.clip(CircleShape).background(fondo).padding(horizontal = 10.dp, vertical = 3.dp),
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
}

/** Boton lima con "suelo" de 6 dp que se hunde al pulsarlo, como .revelacion-adoptar. */
@Composable
private fun BotonAdoptar(texto: String, enabled: Boolean, onClick: () -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    val pulsado by interaccion.collectIsPressedAsState()
    val hundido = if (pulsado && enabled) 4.dp else 0.dp
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .alpha(if (enabled) 1f else 0.6f)
    ) {
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LimaSombra)
        )
        Box(
            Modifier
                .fillMaxWidth()
                .offset(y = hundido)
                .clip(RoundedCornerShape(18.dp))
                .background(Lima)
                .clickable(interactionSource = interaccion, indication = null, enabled = enabled, onClick = onClick)
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(texto, color = TintaCarta, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Secundario(texto: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFFD5E2D8), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = Color(0xFF24402F), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

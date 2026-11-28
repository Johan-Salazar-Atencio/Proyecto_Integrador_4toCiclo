package com.plantia.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.plantia.data.mapper.toDomain
import com.plantia.data.model.Apariencia
import com.plantia.data.remote.dto.ScanResultDto
import com.plantia.ui.escena.PlantaPixel
import com.plantia.ui.escena.tamanoPixelArt
import com.plantia.ui.theme.AmberLight
import com.plantia.ui.theme.DividerColor
import com.plantia.ui.theme.GreenLight
import com.plantia.ui.theme.Primario
import com.plantia.ui.theme.RojoClaro
import com.plantia.ui.theme.SobrePrimario
import com.plantia.ui.theme.SuperficieElevada
import com.plantia.ui.theme.SurfaceWhite
import com.plantia.ui.theme.TextPrimary
import com.plantia.ui.theme.TextSecondary
import com.plantia.ui.theme.Tinte

// Ficha de una planta, igual que FichaPlanta.jsx de la web: la foto junto a su gemela pixel, el nombre con sus
// etiquetas, "Como cuidarla" con tarjetas interactivas, el diagnostico (solo si hay algo) y las acciones al final.

private const val LARGO_DIAGNOSTICO = 180

/** Fondo de la escena de la gemela pixel (el mismo degradado que .ficha-gemela de la web). */
internal val FondoGemela = Brush.radialGradient(
    0f to Color(0xFF2F5B3F), 0.6f to Color(0xFF183326), 1f to Color(0xFF10241A)
)

/** La gemela pixel adulta (etapa 5, con su maceta), a escala entera y centrada en el hueco. */
@Composable
internal fun GemelaPixel(apariencia: Apariencia?, descripcion: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val tamano = tamanoPixelArt(64, 64, maxWidth, maxHeight)
        PlantaPixel(
            apariencia = apariencia,
            diasCuidados = 1,
            diasTotales = 1, // avance completo: la planta adulta
            marchita = false,
            descripcion = descripcion,
            modifier = Modifier.size(tamano.width, tamano.height),
            enEstante = true
        )
    }
}

/** Pildora oscura sobre la foto o la gemela ("Tu foto", "Su gemela pixel"). */
@Composable
private fun Pie(texto: String, modifier: Modifier) {
    Text(
        texto,
        modifier = modifier
            .padding(10.dp)
            .clip(CircleShape)
            .background(Color(0xB30C1712))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = Color(0xFFF1F7F2),
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold
    )
}

/** Cabecera: la foto real y su gemela pixel lado a lado (una sola si no hay gemela), y el nombre con etiquetas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Cabecera(resultado: ScanResultDto, fallida: Boolean) {
    val apariencia = remember(resultado.apariencia) { resultado.apariencia?.toDomain() }
    val conGemela = apariencia != null && !fallida
    val precision = resultado.etiquetaPrecision()
    val toxica = resultado.esToxica()
    val sinProblemas = resultado.textoDiagnostico() == null
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        border = BorderStroke(1.dp, DividerColor)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(if (conGemela) 1f else 16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Tinte),
                    contentAlignment = Alignment.Center
                ) {
                    if (resultado.imagenUrl.isNullOrBlank()) {
                        Text("🪴", fontSize = 56.sp)
                    } else {
                        AsyncImage(
                            model = resultado.imagenUrl,
                            contentDescription = resultado.nombreComun ?: "Planta",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Pie("Tu foto", Modifier.align(Alignment.BottomStart))
                    }
                }
                if (conGemela) {
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(FondoGemela)
                    ) {
                        GemelaPixel(apariencia, "Gemela pixel de ${resultado.nombreComun}", Modifier.fillMaxSize())
                        Pie("Su gemela pixel", Modifier.align(Alignment.BottomStart))
                    }
                }
            }
            Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
                Text(
                    if (fallida) "Planta no identificada" else resultado.nombreComun.orEmpty(),
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                if (!fallida) {
                    resultado.nombreCientifico?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(top = 4.dp),
                            fontSize = 15.sp,
                            fontStyle = FontStyle.Italic,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (precision != null || toxica || sinProblemas) {
                        FlowRow(
                            modifier = Modifier.padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            precision?.let { EtiquetaFicha("🎯 $it", SuperficieElevada, TextPrimary) }
                            if (toxica) EtiquetaFicha("⚠️ Tóxica para mascotas", AmberLight, Color(0xFF92400E))
                            if (sinProblemas) EtiquetaFicha("✅ Sin problemas detectados", GreenLight, TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EtiquetaFicha(texto: String, fondo: Color, color: Color) {
    Text(
        texto,
        modifier = Modifier.clip(CircleShape).background(fondo).padding(horizontal = 10.dp, vertical = 4.dp),
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
}

/** Guia de cuidados y diagnostico; con la identificacion fallida, el aviso para reintentar. */
@Composable
internal fun Informacion(resultado: ScanResultDto, fallida: Boolean, onReintentar: () -> Unit = {}) {
    if (fallida) {
        FalloIdentificacion(onReintentar)
        return
    }
    val tarjetas = resultado.tarjetasCuidado()
    if (tarjetas.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Cómo cuidarla", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            tarjetas.forEach { c ->
                TarjetaCuidado(c, idCatalogo = resultado.idCatalogo, conTarea = resultado.idCatalogo != null)
            }
        }
    }
    resultado.textoDiagnostico()?.let { DiagnosticoBotanico(it) }
}

@Composable
private fun DiagnosticoBotanico(texto: String) {
    var expandido by remember(texto) { mutableStateOf(false) }
    val largo = texto.length > LARGO_DIAGNOSTICO
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = AmberLight),
        border = BorderStroke(1.dp, DividerColor)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🩺 Diagnóstico botánico", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(
                texto,
                fontSize = 14.5.sp,
                lineHeight = 22.sp,
                color = TextSecondary,
                maxLines = if (expandido || !largo) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis
            )
            if (largo) {
                Text(
                    if (expandido) "Leer menos" else "Leer más…",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Primario,
                    modifier = Modifier.clickable { expandido = !expandido }
                )
            }
        }
    }
}

@Composable
private fun FalloIdentificacion(onReintentar: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = RojoClaro),
        border = BorderStroke(1.dp, DividerColor)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("⚠️", fontSize = 38.sp)
            Text("Fallo en la identificación", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(
                "No pudimos reconocer la planta. Intenta de nuevo con una foto más clara y bien iluminada.",
                fontSize = 14.5.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            BotonFicha("Volver a escanear", onReintentar, Modifier.padding(top = 8.dp))
        }
    }
}

/** Boton principal de la ficha (verde, 18 dp de radio, como .ficha .boton-principal). */
@Composable
internal fun BotonFicha(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Primario, contentColor = SobrePrimario),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
    ) { Text(texto, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
}

/**
 * Acciones al final de la ficha: adoptar en el jardin, solo guardar y cancelar (las dos ultimas, solo para un
 * escaneo nuevo). Si la especie ya esta en el jardin, el boton lo dice y un aviso explica que no se reinicia.
 */
@Composable
internal fun AccionesFicha(
    mostrarGuardar: Boolean,
    onDigitalize: () -> Unit,
    onSave: () -> Unit,
    onCancelar: () -> Unit,
    avisoJardin: String? = null,
    puedeDigitalizar: Boolean = true,
    ocupado: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BotonFicha(
            if (avisoJardin != null) "🪴 Ver en mi jardín" else "🌱 Adoptar en mi jardín",
            onDigitalize,
            Modifier.fillMaxWidth(),
            enabled = puedeDigitalizar && !ocupado
        )
        if (mostrarGuardar) {
            BotonFicha(if (ocupado) "Guardando…" else "💾 Solo guardar", onSave, Modifier.fillMaxWidth(), enabled = !ocupado)
            Button(
                onClick = onCancelar,
                enabled = !ocupado,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuperficieElevada, contentColor = TextPrimary),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
            ) { Text("Cancelar", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
        }
        if (avisoJardin != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Tinte,
                border = BorderStroke(1.dp, DividerColor)
            ) {
                Text(avisoJardin, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), fontSize = 14.sp, color = TextPrimary)
            }
        }
    }
}

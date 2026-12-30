package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Popup "+ adicionar cor" (ou editar cor): roda de cores (ou HEX colado) + nome. */
@Composable
fun DialogoNovaCor(
    aoFechar: () -> Unit,
    titulo: String = "Nova cor",
    nomeInicial: String = "",
    hexInicial: String? = null,
    textoBotao: String = "Adicionar",
    /** Diz se o nome já existe (aí o botão fica desligado). */
    nomeRepetido: (String) -> Boolean = { false },
    /** Espaço extra no fim do popup (ex.: escolher a família). */
    extra: (@Composable () -> Unit)? = null,
    aoSalvar: (nome: String, hex: String) -> Unit,
) {
    val hsvInicial = remember {
        FloatArray(3).also { hsv ->
            val c = hexInicial?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
            if (c != null) android.graphics.Color.colorToHSV(c, hsv) else { hsv[0] = 200f; hsv[1] = 0.6f; hsv[2] = 0.85f }
        }
    }
    var matiz by remember { mutableFloatStateOf(hsvInicial[0]) }
    var saturacao by remember { mutableFloatStateOf(hsvInicial[1]) }
    var brilho by remember { mutableFloatStateOf(hsvInicial[2].coerceAtLeast(0.05f)) }
    var nome by remember { mutableStateOf(nomeInicial) }
    fun hexAtual() = String.format("#%06X", 0xFFFFFF and android.graphics.Color.HSVToColor(floatArrayOf(matiz, saturacao, brilho)))
    var hexTexto by remember { mutableStateOf(hexAtual()) }

    fun escolher(pos: Offset, raio: Float, centro: Offset) {
        val dx = pos.x - centro.x
        val dy = pos.y - centro.y
        matiz = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
        saturacao = (sqrt(dx * dx + dy * dy) / raio).coerceIn(0f, 1f)
        hexTexto = hexAtual()
    }

    val cor = Color.hsv(matiz, saturacao, brilho)
    val repetido = nome.isNotBlank() && nomeRepetido(nome.trim())
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    Modifier.size(200.dp)
                        .pointerInput(Unit) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val r = min(size.width, size.height) / 2f
                            detectTapGestures { escolher(it, r, c) }
                        }
                        .pointerInput(Unit) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val r = min(size.width, size.height) / 2f
                            detectDragGestures { mudanca, _ -> escolher(mudanca.position, r, c) }
                        }
                ) {
                    val r = size.minDimension / 2f
                    val matizes = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    drawCircle(Brush.sweepGradient(matizes, center), r)
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, r), r)
                    drawCircle(Color.Black.copy(alpha = 1f - brilho), r)
                    val ang = Math.toRadians(matiz.toDouble())
                    val marcador = Offset(center.x + cos(ang).toFloat() * r * saturacao, center.y + sin(ang).toFloat() * r * saturacao)
                    drawCircle(cor, 12.dp.toPx(), marcador)
                    drawCircle(Color.White, 12.dp.toPx(), marcador, style = Stroke(3.dp.toPx()))
                }
                Text("Brilho")
                Slider(brilho, { brilho = it; hexTexto = hexAtual() }, valueRange = 0.05f..1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Bolinha(hexAtual(), 32)
                    OutlinedTextField(
                        hexTexto,
                        { t ->
                            hexTexto = t
                            val limpo = if (t.startsWith("#")) t else "#$t"
                            runCatching { android.graphics.Color.parseColor(limpo) }.getOrNull()?.let { c ->
                                if (limpo.length == 7) {
                                    val hsv = FloatArray(3)
                                    android.graphics.Color.colorToHSV(c, hsv)
                                    matiz = hsv[0]; saturacao = hsv[1]; brilho = hsv[2].coerceAtLeast(0.05f)
                                }
                            }
                        },
                        label = { Text("HEX") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    )
                }
                OutlinedTextField(nome, { nome = it.replace(",", "") }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Nome da cor") }, isError = repetido,
                    supportingText = if (repetido) ({ Text("Já existe uma cor com esse nome") }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                extra?.invoke()
            }
        },
        confirmButton = { TextButton({ aoSalvar(nome.trim(), hexAtual()) }, enabled = nome.isNotBlank() && !repetido) { Text(textoBotao) } },
        dismissButton = { TextButton(aoFechar) { Text("Cancelar") } },
    )
}

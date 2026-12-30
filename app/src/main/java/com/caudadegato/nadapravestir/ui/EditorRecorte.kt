package com.caudadegato.nadapravestir.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min

/** Um traço do pincel, guardado em coordenadas da imagem para poder desfazer/refazer. */
private class Traco(val restaurar: Boolean, val raio: Float, val pontos: MutableList<Offset> = mutableListOf())

/**
 * Pincel de retoque do recorte.
 * - [fundo]: a foto original, com fundo (é de onde o modo "Restaurar" puxa os pixels).
 * - [inicial]: o recorte do MESMO tamanho da foto (transparente onde não tem peça).
 * Devolve em [aoConcluir] uma imagem nova do tamanho da foto.
 */
@Composable
fun EditorRecorte(fundo: Bitmap, inicial: Bitmap, aoCancelar: () -> Unit, aoConcluir: (Bitmap) -> Unit) {
    val densidade = LocalDensity.current

    // Imagem em que o pincel pinta de verdade.
    val trabalho = remember(inicial) { inicial.copy(Bitmap.Config.ARGB_8888, true) }
    val imgTrabalho = remember(trabalho) { trabalho.asImageBitmap() }
    val imgFundo = remember(fundo) { fundo.asImageBitmap() }
    val tela = remember(trabalho) { android.graphics.Canvas(trabalho) }
    val tintaApagar = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
    }
    val tintaRestaurar = remember(fundo) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            shader = BitmapShader(fundo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
    }

    val feitos = remember { mutableStateListOf<Traco>() }
    val desfeitos = remember { mutableStateListOf<Traco>() }
    var versao by remember { mutableIntStateOf(0) } // muda a cada pincelada para redesenhar

    var restaurar by remember { mutableStateOf(false) }
    var tamanhoDp by remember { mutableFloatStateOf(36f) }
    var mostrarFundo by remember { mutableStateOf(true) }

    // Zoom e posição: ponto na tela = ponto na imagem * escala + origem
    var areaTela by remember { mutableStateOf(IntSize.Zero) }
    var escala by remember { mutableFloatStateOf(0f) }
    var escalaInicial by remember { mutableFloatStateOf(1f) }
    var origem by remember { mutableStateOf(Offset.Zero) }
    var dedo by remember { mutableStateOf<Offset?>(null) }

    fun pintarSegmento(t: Traco, de: Offset, ate: Offset) {
        val tinta = if (t.restaurar) tintaRestaurar else tintaApagar
        tinta.strokeWidth = t.raio * 2
        if (de == ate) {
            tinta.style = Paint.Style.FILL
            tela.drawCircle(ate.x, ate.y, t.raio, tinta)
            tinta.style = Paint.Style.STROKE
        } else {
            tela.drawLine(de.x, de.y, ate.x, ate.y, tinta)
        }
    }

    fun pintarTraco(t: Traco) {
        if (t.pontos.size == 1) { pintarSegmento(t, t.pontos[0], t.pontos[0]); return }
        val tinta = if (t.restaurar) tintaRestaurar else tintaApagar
        tinta.strokeWidth = t.raio * 2
        val caminho = Path().apply {
            moveTo(t.pontos[0].x, t.pontos[0].y)
            for (i in 1 until t.pontos.size) lineTo(t.pontos[i].x, t.pontos[i].y)
        }
        tela.drawPath(caminho, tinta)
    }

    /** Refaz a imagem do zero: recorte inicial + todos os traços que valem. */
    fun redesenharTudo() {
        tela.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        tela.drawBitmap(inicial, 0f, 0f, null)
        feitos.forEach { pintarTraco(it) }
        versao++
    }

    fun paraImagem(p: Offset) = (p - origem) / escala

    BackHandler(onBack = aoCancelar)

    Column(Modifier.fillMaxSize().background(Cores.Barra).statusBarsPadding().navigationBarsPadding()) {
        // Topo
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoCancelar) { Text("Cancelar", color = Cores.Creme) }
            Text("🖌️ Retocar recorte", style = MaterialTheme.typography.titleMedium, color = Cores.Creme,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton({ aoConcluir(trabalho.copy(Bitmap.Config.ARGB_8888, false)) }) {
                Text("Pronto ✓", color = Cores.Mostarda, style = MaterialTheme.typography.titleMedium)
            }
        }
        Text("1 dedo pinta · 2 dedos dão zoom e arrastam", style = MaterialTheme.typography.bodySmall,
            color = Cores.Creme.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)

        // Área de pintura
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .background(Cores.CremeClaro)
                .onSizeChanged { tam ->
                    if (areaTela == IntSize.Zero || escala == 0f) {
                        val e = min(tam.width.toFloat() / trabalho.width, tam.height.toFloat() / trabalho.height) * 0.94f
                        escala = e; escalaInicial = e
                        origem = Offset((tam.width - trabalho.width * e) / 2, (tam.height - trabalho.height * e) / 2)
                    }
                    areaTela = tam
                }
                .pointerInput(trabalho) {
                    val folga = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val primeiro = awaitFirstDown(requireUnconsumed = false)
                        val inicio = primeiro.position
                        val comeco = System.currentTimeMillis()
                        var traco: Traco? = null      // só começa a pintar depois que o dedo mexe ou segura
                        var transformando = false
                        var ultimo = paraImagem(inicio)
                        dedo = inicio

                        fun comecarTraco() {
                            val t = Traco(restaurar, with(densidade) { tamanhoDp.dp.toPx() } / 2f / escala)
                            t.pontos += ultimo
                            pintarSegmento(t, ultimo, ultimo)
                            traco = t
                            versao++
                        }

                        while (true) {
                            val ev = awaitPointerEvent()
                            val apertados = ev.changes.count { it.pressed }
                            if (apertados == 0) break
                            if (apertados >= 2) {
                                if (!transformando) {
                                    transformando = true
                                    dedo = null
                                    if (traco != null) { traco = null; redesenharTudo() } // descarta o pedacinho pintado
                                }
                                val zoom = ev.calculateZoom()
                                val arrasto = ev.calculatePan()
                                val centro = ev.calculateCentroid()
                                val nova = (escala * zoom).coerceIn(escalaInicial * 0.5f, escalaInicial * 12f)
                                origem = centro - (centro - origem) * (nova / escala) + arrasto
                                escala = nova
                                ev.changes.forEach { it.consume() }
                            } else if (!transformando) {
                                val ch = ev.changes.firstOrNull { it.id == primeiro.id && it.pressed } ?: continue
                                dedo = ch.position
                                val p = paraImagem(ch.position)
                                if (traco == null) {
                                    val mexeu = (ch.position - inicio).getDistance() > folga
                                    if (mexeu || System.currentTimeMillis() - comeco > 120) comecarTraco()
                                }
                                traco?.let { t ->
                                    if (p != ultimo) {
                                        pintarSegmento(t, ultimo, p)
                                        t.pontos += p
                                        versao++
                                    }
                                }
                                ultimo = p
                                ch.consume()
                            }
                        }
                        // Um toque rápido (sem arrastar) vira um pontinho.
                        if (!transformando && traco == null) comecarTraco()
                        if (!transformando) traco?.let { feitos += it; desfeitos.clear() }
                        dedo = null
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                if (versao < 0 || escala == 0f) return@Canvas // lê "versao" para redesenhar a cada pincelada
                desenharImagem(imgFundo, imgTrabalho, origem, escala, mostrarFundo)

                val raioTela = with(densidade) { tamanhoDp.dp.toPx() } / 2f
                dedo?.let { d ->
                    drawCircle(Color.White, raioTela, d, style = Stroke(3f))
                    drawCircle(Cores.Tinta, raioTela, d, style = Stroke(1.5f))
                    // Lupa: mostra a área debaixo do dedo, ampliada, no canto oposto.
                    val r = 64.dp.toPx()
                    val margem = 12.dp.toPx()
                    val esquerda = d.x > size.width / 2 || d.y > r * 2 + margem * 2
                    val c = Offset(if (esquerda) margem + r else size.width - margem - r, margem + r)
                    val aumento = 2.2f
                    val circulo = androidx.compose.ui.graphics.Path().apply {
                        addOval(Rect(c, r))
                    }
                    clipPath(circulo) {
                        drawRect(Cores.CremeClaro, Offset(c.x - r, c.y - r), Size(r * 2, r * 2))
                        val escalaLupa = escala * aumento
                        val pontoImg = (d - origem) / escala
                        desenharImagem(imgFundo, imgTrabalho, c - pontoImg * escalaLupa, escalaLupa, mostrarFundo,
                            Rect(c, r))
                        drawCircle(Color.White, raioTela * aumento, c, style = Stroke(3f))
                        drawCircle(Cores.Tinta, raioTela * aumento, c, style = Stroke(1.5f))
                    }
                    drawCircle(Cores.Mostarda, r, c, style = Stroke(4.dp.toPx()))
                }
            }
        }

        // Ferramentas
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    val cores = SegmentedButtonDefaults.colors(
                        activeContainerColor = Cores.Coral, activeContentColor = Color.White,
                        inactiveContainerColor = Cores.Barra, inactiveContentColor = Cores.Creme,
                    )
                    SegmentedButton(!restaurar, { restaurar = false }, SegmentedButtonDefaults.itemShape(0, 2), colors = cores) { Text("Apagar") }
                    SegmentedButton(restaurar, { restaurar = true }, SegmentedButtonDefaults.itemShape(1, 2), colors = cores) { Text("Restaurar") }
                }
                TextButton({
                    if (feitos.isNotEmpty()) { desfeitos += feitos.removeAt(feitos.lastIndex); redesenharTudo() }
                }, enabled = feitos.isNotEmpty()) {
                    Text("↶", style = MaterialTheme.typography.headlineSmall, color = if (feitos.isNotEmpty()) Cores.Creme else Cores.Creme.copy(alpha = 0.3f))
                }
                TextButton({
                    if (desfeitos.isNotEmpty()) {
                        val t = desfeitos.removeAt(desfeitos.lastIndex)
                        feitos += t; pintarTraco(t); versao++
                    }
                }, enabled = desfeitos.isNotEmpty()) {
                    Text("↷", style = MaterialTheme.typography.headlineSmall, color = if (desfeitos.isNotEmpty()) Cores.Creme else Cores.Creme.copy(alpha = 0.3f))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tamanho", color = Cores.Creme, style = MaterialTheme.typography.bodyMedium)
                Slider(
                    tamanhoDp, { tamanhoDp = it }, Modifier.weight(1f), valueRange = 6f..120f,
                    colors = SliderDefaults.colors(thumbColor = Cores.Mostarda, activeTrackColor = Cores.Mostarda),
                )
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((tamanhoDp.coerceAtMost(56f)).dp).clip(CircleShape)
                        .background(if (restaurar) Cores.VerdeAgua else Cores.Coral))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mostrar fundo apagadinho", color = Cores.Creme, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
                Switch(mostrarFundo, { mostrarFundo = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Cores.VerdeAgua))
                Box(Modifier.width(4.dp))
            }
        }
    }
}

/** Xadrez (para ver o transparente) + fundo apagadinho + recorte. */
private fun DrawScope.desenharImagem(
    fundo: ImageBitmap, recorte: ImageBitmap, origem: Offset, escala: Float, mostrarFundo: Boolean,
    limite: Rect = Rect(Offset.Zero, size),
) {
    val area = Rect(origem, Size(recorte.width * escala, recorte.height * escala)).intersect(limite)
    if (area.width <= 0f || area.height <= 0f) return
    clipRect(area.left, area.top, area.right, area.bottom) {
        val q = 12.dp.toPx()
        val x0 = floor(area.left / q).toInt(); val x1 = floor(area.right / q).toInt()
        val y0 = floor(area.top / q).toInt(); val y1 = floor(area.bottom / q).toInt()
        drawRect(Color.White, area.topLeft, area.size)
        for (y in y0..y1) for (x in x0..x1) {
            if ((x + y) % 2 == 0) drawRect(Color(0xFFE6E0D6), Offset(x * q, y * q), Size(q, q))
        }
        translate(origem.x, origem.y) {
            withTransform({ scale(escala, escala, Offset.Zero) }) {
                if (mostrarFundo) drawImage(fundo, alpha = 0.28f)
                drawImage(recorte)
            }
        }
    }
}

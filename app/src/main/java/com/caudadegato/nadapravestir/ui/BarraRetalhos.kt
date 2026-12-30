package com.caudadegato.nadapravestir.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

data class Aba(val nome: String, val icone: String)

val ABAS = listOf(
    Aba("Hoje", "☀️"),
    Aba("Guarda-roupa", "👕"),
    Aba("Looks", "👗"),
    Aba("Calendário", "📅"),
    Aba("Mais", "✨"),
)

// Geometria dos trapézios (numa largura de 400): bordas de cima e de baixo de cada retalho.
private val TOPO = floatArrayOf(0f, 100f, 144f, 256f, 300f, 400f)
private val BASE = floatArrayOf(0f, 56f, 188f, 212f, 344f, 400f)

private val LINGUETA = 10.dp
private val ALTURA = 70.dp

/**
 * Barra inferior "Retalhos": cinco trapézios coloridos separados por costuras onduladas,
 * pesponto pontilhado, a aba ativa sobe uma lingueta e o ícone dá um pulinho.
 * Abas ímpares têm o nome em cima e o ícone embaixo; as pares, o contrário.
 */
@Composable
fun BarraRetalhos(selecionada: Int, aoSelecionar: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(ALTURA + LINGUETA)
                .pointerInput(Unit) {
                    detectTapGestures { toque ->
                        val escala = size.width / 400f
                        val topo = LINGUETA.toPx()
                        val f = ((toque.y - topo) / (size.height - topo)).coerceIn(0f, 1f)
                        for (i in 0 until 5) {
                            val esq = (TOPO[i] + (BASE[i] - TOPO[i]) * f) * escala
                            val dir = (TOPO[i + 1] + (BASE[i + 1] - TOPO[i + 1]) * f) * escala
                            if (toque.x in esq..dir) { aoSelecionar(i); break }
                        }
                    }
                }
        ) {
            val subida = List(5) { i ->
                animateFloatAsState(if (i == selecionada) 1f else 0f, spring(dampingRatio = 0.5f), label = "aba$i").value
            }
            Canvas(Modifier.fillMaxSize()) { desenharBarra(subida) }

            val larguraTotal = constraints.maxWidth.toFloat()
            val densidade = LocalDensity.current
            val alturaPx = with(densidade) { (ALTURA + LINGUETA).toPx() }
            val topoPx = with(densidade) { LINGUETA.toPx() }
            val caixa = 110.dp
            val caixaPx = with(densidade) { caixa.toPx() }

            for (i in 0 until 5) {
                val nomeEmCima = i % 2 == 0
                val ativa = i == selecionada
                fun centroX(f: Float): Float {
                    val e = TOPO[i] + (BASE[i] - TOPO[i]) * f
                    val d = TOPO[i + 1] + (BASE[i + 1] - TOPO[i + 1]) * f
                    return (e + d) / 2f * larguraTotal / 400f
                }
                val fNome = if (nomeEmCima) 0.12f else 0.62f
                val fIcone = if (nomeEmCima) 0.52f else 0.08f
                val yNome = topoPx + (alturaPx - topoPx) * fNome - topoPx * subida[i] * 0.6f
                val yIcone = topoPx + (alturaPx - topoPx) * fIcone - topoPx * subida[i] * 0.6f

                Box(
                    Modifier
                        .offset { IntOffset((centroX(fNome + 0.08f) - caixaPx / 2).roundToInt(), yNome.roundToInt()) }
                        .width(caixa),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ABAS[i].nome,
                        fontFamily = Fredoka,
                        fontWeight = if (ativa) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (i == 1 || i == 3) 11.sp else 13.sp,
                        color = if (ativa) Cores.Tinta else Cores.Creme,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
                IconePulante(
                    icone = ABAS[i].icone,
                    ativa = ativa,
                    modifier = Modifier
                        .offset { IntOffset((centroX(fIcone + 0.12f) - caixaPx / 2).roundToInt(), yIcone.roundToInt()) }
                        .width(caixa),
                )
            }
        }
        // Área dos botões do sistema, na mesma cor da barra
        Spacer(Modifier.fillMaxWidth().background(Cores.Barra).navigationBarsPadding())
    }
}

@Composable
private fun IconePulante(icone: String, ativa: Boolean, modifier: Modifier) {
    val pulo = remember { Animatable(0f) }
    LaunchedEffect(ativa) {
        if (ativa) {
            pulo.animateTo(-9f, spring(stiffness = Spring.StiffnessMedium))
            pulo.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    Box(modifier.graphicsLayer { translationY = pulo.value * density }, contentAlignment = Alignment.Center) {
        Text(icone, fontSize = if (ativa) 22.sp else 19.sp, modifier = Modifier.graphicsLayer { alpha = if (ativa) 1f else 0.85f })
    }
}

private fun DrawScope.desenharBarra(subida: List<Float>) {
    val escala = size.width / 400f
    val topo = LINGUETA.toPx()
    val fundo = size.height
    val creme = Cores.Costura
    val tracejado = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))

    // Fundo escuro da barra (a parte acima da linha reta fica transparente)
    drawRect(Cores.Barra, topLeft = Offset(0f, topo), size = androidx.compose.ui.geometry.Size(size.width, fundo - topo))

    val folga = 2.5f * escala // costura escura aparecendo entre os retalhos
    val passos = 18
    for (i in 0 until 5) {
        val yTopo = topo - topo * subida[i] + 3f
        val caminho = Path().apply {
            moveTo(TOPO[i] * escala + folga, yTopo)
            for (s in 0..passos) pontoCostura(i + 1, s.toFloat() / passos, yTopo, fundo, escala, -folga).let { lineTo(it.x, it.y) }
            for (s in passos downTo 0) pontoCostura(i, s.toFloat() / passos, yTopo, fundo, escala, folga).let { lineTo(it.x, it.y) }
            close()
        }
        val cor = Cores.Abas[i]
        drawPath(caminho, lerp(cor.copy(alpha = 0.55f), cor, subida[i]))
    }

    // Pesponto dos dois lados de cada costura ondulada e na linha de cima
    for (k in 1 until 5) {
        for (lado in listOf(-1f, 1f)) {
            val p = Path()
            for (s in 0..passos) {
                val pt = pontoCostura(k, s.toFloat() / passos, topo + 6f, fundo, escala, lado * 6f * escala)
                if (s == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
            }
            drawPath(p, creme.copy(alpha = 0.8f), style = Stroke(width = 1.3f * density, pathEffect = tracejado))
        }
    }
    drawLine(creme.copy(alpha = 0.8f), Offset(0f, topo + 6f), Offset(size.width, topo + 6f), strokeWidth = 1.3f * density, pathEffect = tracejado)
}

/** Ponto na costura k (0 = borda esquerda ... 5 = borda direita), t de 0 (em cima) a 1 (embaixo), levemente ondulado. */
private fun pontoCostura(k: Int, t: Float, yTopo: Float, yFundo: Float, escala: Float, deslocX: Float): Offset {
    val x0 = TOPO[k] * escala
    val x1 = BASE[k] * escala
    val x = x0 + (x1 - x0) * t
    val y = yTopo + (yFundo - yTopo) * t
    if (k == 0 || k == 5) return Offset(x + deslocX, y)
    val onda = sin(t * 4f * PI.toFloat() + k * 1.3f) * 3.2f * escala * sin(t * PI.toFloat())
    return Offset(x + deslocX + onda, y)
}


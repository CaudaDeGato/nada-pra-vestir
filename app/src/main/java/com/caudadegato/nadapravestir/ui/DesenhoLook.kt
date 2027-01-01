package com.caudadegato.nadapravestir.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.dados.Fileira
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.TipoImagem
import kotlinx.coroutines.delay

/** Proporção (largura / altura) do desenho de um look. */
const val PROPORCAO_LOOK = 0.75f

/**
 * Onde cada peça fica no desenho do look (valores de 0 a 1), como se estivesse vestida:
 * roupas empilhadas no meio, casaco do lado da parte de cima, acessórios na lateral direita.
 */
fun lugaresDoLook(pecas: List<Peca>): List<Pair<Peca, Rect>> {
    val corpo = listOf(Fileira.CASACOS, Fileira.CIMA, Fileira.VESTIDOS, Fileira.BAIXO, Fileira.CALCADOS)
    val porFileira = pecas.groupBy { Fileira.da(it.categoria) }
    val lateral = pecas.filter { Fileira.da(it.categoria) !in corpo }
    val larguraCorpo = when { lateral.isEmpty() -> 1f; lateral.size == pecas.size -> 0f; else -> 0.74f }

    // Cada faixa do corpo é uma lista de peças lado a lado; o casaco divide a faixa com a peça de cima ou o vestido.
    val casacos = porFileira[Fileira.CASACOS].orEmpty()
    val parceira = listOf(Fileira.CIMA, Fileira.VESTIDOS).firstOrNull { it in porFileira }
    val faixas = corpo.mapNotNull { f ->
        val daqui = porFileira[f].orEmpty()
        when {
            f == Fileira.CASACOS && parceira != null -> null
            f == parceira -> f to casacos + daqui
            daqui.isEmpty() -> null
            else -> f to daqui
        }
    }
    val total = faixas.sumOf { it.first.altura.toDouble() }.toFloat()
    val lugares = ArrayList<Pair<Peca, Rect>>()
    var y = 0f
    for ((fileira, lista) in faixas) {
        val h = fileira.altura / total
        val w = larguraCorpo / lista.size
        lista.forEachIndexed { i, p -> lugares += p to Rect(i * w, y, (i + 1) * w, y + h) }
        y += h
    }
    val colunas = if (larguraCorpo == 0f) minOf(2, lateral.size) else 1
    val linhas = if (lateral.isEmpty()) 1 else (lateral.size + colunas - 1) / colunas
    val w = (1f - larguraCorpo) / colunas
    val h = (1f / linhas).coerceAtMost(if (larguraCorpo == 0f) 1f else 0.34f)
    lateral.forEachIndexed { i, p ->
        val x = larguraCorpo + (i % colunas) * w
        val topo = (i / colunas) * h
        lugares += p to Rect(x, topo, x + w, topo + h)
    }
    return lugares
}

/**
 * Desenha o look com os recortes das peças.
 * [queda] = número do sorteio: quando muda, as peças caem no lugar uma a uma (0 = sem animação).
 */
@Composable
fun DesenhoLook(
    pecas: List<Peca>,
    modifier: Modifier = Modifier,
    ladoMax: Int = 360,
    queda: Int = 0,
    travadas: Set<Long> = emptySet(),
    folga: Dp = 4.dp,
    aoTocar: ((Peca) -> Unit)? = null,
) {
    BoxWithConstraints(modifier.aspectRatio(PROPORCAO_LOOK)) {
        val w = maxWidth
        val h = maxHeight
        lugaresDoLook(pecas).forEachIndexed { i, (p, r) ->
            key(p.id) {
                val altura = remember { Animatable(if (queda > 0 && p.id !in travadas) 1f else 0f) }
                LaunchedEffect(queda) {
                    if (queda > 0 && p.id !in travadas) {
                        altura.snapTo(1f)
                        delay(i * 90L)
                        altura.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
                    }
                }
                Box(
                    Modifier
                        .offset(w * r.left, h * r.top)
                        .size(w * r.width, h * r.height)
                        .graphicsLayer {
                            translationY = -altura.value * (h.toPx() * r.bottom + size.height)
                            rotationZ = altura.value * (if (i % 2 == 0) 50f else -50f)
                        }
                        .then(
                            if (p.id in travadas) Modifier.clip(RoundedCornerShape(12.dp)).background(Cores.VerdeAgua.copy(alpha = 0.22f))
                            else Modifier
                        )
                        .then(if (aoTocar != null) Modifier.clickable { aoTocar(p) } else Modifier)
                        .padding(folga),
                ) {
                    FotoPeca(p.id, TipoImagem.RECORTE, ladoMax, Modifier.fillMaxSize())
                    if (p.id in travadas) {
                        Text("🔒", style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
    }
}

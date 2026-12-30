package com.caudadegato.nadapravestir.ui

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.imagem.ProcessadorImagem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pesponto: linha tracejada por dentro da borda, como costura. */
fun Modifier.pesponto(cor: Color = Cores.Costura, raio: Dp = 14.dp, recuo: Dp = 5.dp, espessura: Dp = 1.6.dp) =
    drawWithContent {
        drawContent()
        val r = recuo.toPx()
        drawRoundRect(
            color = cor,
            topLeft = Offset(r, r),
            size = Size(size.width - 2 * r, size.height - 2 * r),
            cornerRadius = CornerRadius((raio.toPx() - r).coerceAtLeast(0f)),
            style = Stroke(width = espessura.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))),
        )
    }

/** Botão de retalho: cor chapada, pesponto e sombra "carimbada" deslocada. */
@Composable
fun BotaoRetalho(
    texto: String,
    modifier: Modifier = Modifier,
    cor: Color = Cores.Coral,
    forma: CornerBasedShape = RoundedCornerShape(16.dp),
    habilitado: Boolean = true,
    onClick: () -> Unit,
) {
    Box(modifier.padding(end = 4.dp, bottom = 4.dp), propagateMinConstraints = true) {
        Box(
            Modifier.matchParentSize().offset(4.dp, 4.dp).clip(forma).background(Cores.Tinta)
        )
        Box(
            Modifier
                .clip(forma)
                .background(if (habilitado) cor else cor.copy(alpha = 0.45f))
                .pesponto(raio = 16.dp)
                .clickable(enabled = habilitado, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(texto, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
        }
    }
}

/** Tela vazia simpática para o que ainda não existe. */
@Composable
fun TelaVazia(emoji: String, titulo: String, texto: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, style = MaterialTheme.typography.displayLarge)
        Text(titulo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(texto, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Guarda as imagens já abertas para a grade rolar sem engasgar. */
object CacheImagens {
    val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Muda quando alguma foto é trocada, para as telas lerem de novo do banco. */
    var versao by mutableIntStateOf(0)
        private set

    fun esquecerPeca(pecaId: Long) {
        cache.snapshot().keys.filter { it.startsWith("$pecaId-") }.forEach { cache.remove(it) }
        versao++
    }
}

/** Mostra a foto de uma peça, lida direto do banco. */
@Composable
fun FotoPeca(pecaId: Long, tipo: String, ladoMax: Int, modifier: Modifier = Modifier, escala: ContentScale = ContentScale.Fit) {
    val app = LocalContext.current.applicationContext as NadaPraVestirApp
    val chave = "$pecaId-$tipo-$ladoMax"
    val imagem by produceState(CacheImagens.cache.get(chave), chave, CacheImagens.versao) {
        value = CacheImagens.cache.get(chave)
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                app.banco.pecas().dadosImagem(pecaId, tipo)
                    ?.let { ProcessadorImagem.decodificar(it, ladoMax) }
                    ?.asImageBitmap()
                    ?.also { CacheImagens.cache.put(chave, it) }
            }
        }
    }
    val bmp = imagem
    if (bmp != null) {
        Image(bmp, contentDescription = null, modifier = modifier, contentScale = escala)
    } else {
        Box(modifier)
    }
}

/** Ordem alfabética do jeito brasileiro: ignora maiúsculas e acentos ("Árvore" fica junto do "A"). */
val ordemAlfabetica: Comparator<String> = java.text.Collator.getInstance(java.util.Locale("pt", "BR"))
    .apply { strength = java.text.Collator.PRIMARY }
    .let { c -> Comparator { a, b -> c.compare(a, b) } }

/** Brilho rápido (pisca 3 vezes) para o usuário achar um item que acabou de aparecer. */
@Composable
fun Modifier.brilhar(ligado: Boolean): Modifier {
    val nivel = remember { Animatable(0f) }
    LaunchedEffect(ligado) {
        if (ligado) repeat(3) {
            nivel.animateTo(1f, tween(320))
            nivel.animateTo(0f, tween(420))
        }
    }
    return this
        .graphicsLayer { val e = 1f + 0.08f * nivel.value; scaleX = e; scaleY = e }
        .drawBehind {
            if (nivel.value > 0f) {
                val folga = 5.dp.toPx()
                drawRoundRect(
                    Cores.Mostarda.copy(alpha = 0.85f * nivel.value),
                    topLeft = Offset(-folga, -folga),
                    size = Size(size.width + 2 * folga, size.height + 2 * folga),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                )
            }
        }
}

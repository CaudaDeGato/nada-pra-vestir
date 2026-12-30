package com.caudadegato.nadapravestir.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Grupo de símbolos da etiqueta. Em grupos "um só" marcar um símbolo desmarca o outro. */
enum class GrupoLavagem(val titulo: String, val varios: Boolean = false) {
    LAVAR("Lavar"),
    ALVEJAR("Alvejante"),
    SECADORA("Secadora"),
    SECAGEM("Secagem natural", varios = true),
    PASSAR("Passar"),
    A_SECO("Lavagem a seco"),
}

/** Um símbolo de lavagem: [curto] aparece embaixo do botão; [legenda] na página da peça. */
class SimboloLavagem(
    val codigo: String,
    val grupo: GrupoLavagem,
    val curto: String,
    val legenda: String,
    val desenho: DrawScope.(Color) -> Unit,
)

private fun DrawScope.traco(cor: Color) = Stroke(width = size.minDimension * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.p(x: Float, y: Float) = Offset(size.width * x, size.height * y)

private fun DrawScope.linha(cor: Color, x1: Float, y1: Float, x2: Float, y2: Float) =
    drawLine(cor, p(x1, y1), p(x2, y2), strokeWidth = size.minDimension * 0.06f, cap = StrokeCap.Round)

/** O "X" por cima = não pode. */
private fun DrawScope.proibido(cor: Color) {
    linha(cor, 0.1f, 0.12f, 0.9f, 0.9f)
    linha(cor, 0.9f, 0.12f, 0.1f, 0.9f)
}

private fun DrawScope.texto(cor: Color, t: String, x: Float, y: Float, tamanho: Float) {
    val paint = Paint().apply {
        color = cor.toArgb()
        textSize = size.minDimension * tamanho
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(t, size.width * x, size.height * y, paint)
}

private fun DrawScope.ponto(cor: Color, x: Float, y: Float) =
    drawCircle(cor, size.minDimension * 0.055f, p(x, y))

/** Bacia de lavar (com a ondinha da água). */
private fun DrawScope.bacia(cor: Color) {
    val c = Path().apply {
        moveTo(size.width * 0.1f, size.height * 0.28f)
        lineTo(size.width * 0.22f, size.height * 0.8f)
        lineTo(size.width * 0.78f, size.height * 0.8f)
        lineTo(size.width * 0.9f, size.height * 0.28f)
    }
    drawPath(c, cor, style = traco(cor))
    val onda = Path().apply {
        moveTo(size.width * 0.12f, size.height * 0.38f)
        var x = 0.12f
        var cima = true
        while (x < 0.86f) {
            quadraticTo(size.width * (x + 0.0625f), size.height * (if (cima) 0.3f else 0.46f), size.width * (x + 0.125f), size.height * 0.38f)
            x += 0.125f
            cima = !cima
        }
    }
    drawPath(onda, cor, style = traco(cor))
}

private fun DrawScope.triangulo(cor: Color) {
    val t = Path().apply {
        moveTo(size.width * 0.5f, size.height * 0.14f)
        lineTo(size.width * 0.1f, size.height * 0.84f)
        lineTo(size.width * 0.9f, size.height * 0.84f)
        close()
    }
    drawPath(t, cor, style = traco(cor))
}

private fun DrawScope.quadrado(cor: Color) =
    drawRect(cor, p(0.16f, 0.16f), Size(size.width * 0.68f, size.height * 0.68f), style = traco(cor))

private fun DrawScope.ferro(cor: Color) {
    val f = Path().apply {
        moveTo(size.width * 0.1f, size.height * 0.78f)
        lineTo(size.width * 0.88f, size.height * 0.78f)
        lineTo(size.width * 0.88f, size.height * 0.42f)
        lineTo(size.width * 0.38f, size.height * 0.42f)
        quadraticTo(size.width * 0.14f, size.height * 0.48f, size.width * 0.1f, size.height * 0.78f)
        close()
        // alça
        moveTo(size.width * 0.46f, size.height * 0.42f)
        lineTo(size.width * 0.52f, size.height * 0.24f)
        lineTo(size.width * 0.84f, size.height * 0.24f)
        lineTo(size.width * 0.88f, size.height * 0.42f)
    }
    drawPath(f, cor, style = traco(cor))
}

private fun DrawScope.circulo(cor: Color, raio: Float = 0.34f) =
    drawCircle(cor, size.minDimension * raio, p(0.5f, 0.5f), style = traco(cor))

val SIMBOLOS_LAVAGEM: List<SimboloLavagem> = listOf(
    SimboloLavagem("lavar-mao", GrupoLavagem.LAVAR, "À mão", "Lavar à mão (água fria ou morna)") { c ->
        bacia(c); texto(c, "✋", 0.5f, 0.74f, 0.3f)
    },
    SimboloLavagem("lavar-30-delicado", GrupoLavagem.LAVAR, "30° delicado", "Máquina até 30°C, ciclo delicado") { c ->
        bacia(c); texto(c, "30", 0.5f, 0.72f, 0.26f); linha(c, 0.22f, 0.92f, 0.78f, 0.92f)
    },
    SimboloLavagem("lavar-30", GrupoLavagem.LAVAR, "Máquina 30°", "Máquina até 30°C") { c ->
        bacia(c); texto(c, "30", 0.5f, 0.72f, 0.26f)
    },
    SimboloLavagem("lavar-40", GrupoLavagem.LAVAR, "Máquina 40°", "Máquina até 40°C") { c ->
        bacia(c); texto(c, "40", 0.5f, 0.72f, 0.26f)
    },
    SimboloLavagem("lavar-60", GrupoLavagem.LAVAR, "Máquina 60°", "Máquina até 60°C") { c ->
        bacia(c); texto(c, "60", 0.5f, 0.72f, 0.26f)
    },
    SimboloLavagem("lavar-nao", GrupoLavagem.LAVAR, "Não lavar", "Não lavar com água") { c ->
        bacia(c); proibido(c)
    },

    SimboloLavagem("alvejar", GrupoLavagem.ALVEJAR, "Pode", "Pode usar alvejante (até água sanitária)") { c ->
        triangulo(c)
    },
    SimboloLavagem("alvejar-sem-cloro", GrupoLavagem.ALVEJAR, "Sem cloro", "Só alvejante sem cloro (nada de água sanitária)") { c ->
        triangulo(c); linha(c, 0.4f, 0.4f, 0.28f, 0.74f); linha(c, 0.56f, 0.4f, 0.44f, 0.74f)
    },
    SimboloLavagem("alvejar-nao", GrupoLavagem.ALVEJAR, "Não usar", "Não usar alvejante") { c ->
        triangulo(c); proibido(c)
    },

    SimboloLavagem("secadora", GrupoLavagem.SECADORA, "Pode", "Pode usar secadora") { c ->
        quadrado(c); circulo(c, 0.24f)
    },
    SimboloLavagem("secadora-baixa", GrupoLavagem.SECADORA, "Temp. baixa", "Secadora só em temperatura baixa") { c ->
        quadrado(c); circulo(c, 0.24f); ponto(c, 0.5f, 0.5f)
    },
    SimboloLavagem("secadora-nao", GrupoLavagem.SECADORA, "Não usar", "Não usar secadora") { c ->
        quadrado(c); circulo(c, 0.24f); proibido(c)
    },

    SimboloLavagem("varal", GrupoLavagem.SECAGEM, "Varal", "Secar no varal") { c ->
        quadrado(c)
        val a = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.24f)
            quadraticTo(size.width * 0.5f, size.height * 0.6f, size.width * 0.84f, size.height * 0.24f)
        }
        drawPath(a, c, style = traco(c))
    },
    SimboloLavagem("pingando", GrupoLavagem.SECAGEM, "Pingando", "Secar pingando, sem torcer") { c ->
        quadrado(c); linha(c, 0.36f, 0.3f, 0.36f, 0.7f); linha(c, 0.5f, 0.3f, 0.5f, 0.7f); linha(c, 0.64f, 0.3f, 0.64f, 0.7f)
    },
    SimboloLavagem("horizontal", GrupoLavagem.SECAGEM, "Deitada", "Secar deitada, na horizontal") { c ->
        quadrado(c); linha(c, 0.3f, 0.5f, 0.7f, 0.5f)
    },
    SimboloLavagem("sombra", GrupoLavagem.SECAGEM, "À sombra", "Secar à sombra (longe do sol)") { c ->
        quadrado(c); linha(c, 0.16f, 0.38f, 0.38f, 0.16f); linha(c, 0.16f, 0.52f, 0.52f, 0.16f)
    },

    SimboloLavagem("passar-baixa", GrupoLavagem.PASSAR, "Baixo", "Ferro baixo (até 110°C), sem vapor") { c ->
        ferro(c); ponto(c, 0.6f, 0.6f)
    },
    SimboloLavagem("passar-media", GrupoLavagem.PASSAR, "Médio", "Ferro médio (até 150°C)") { c ->
        ferro(c); ponto(c, 0.5f, 0.6f); ponto(c, 0.7f, 0.6f)
    },
    SimboloLavagem("passar-alta", GrupoLavagem.PASSAR, "Alto", "Ferro alto (até 200°C)") { c ->
        ferro(c); ponto(c, 0.42f, 0.6f); ponto(c, 0.6f, 0.6f); ponto(c, 0.78f, 0.6f)
    },
    SimboloLavagem("passar-nao", GrupoLavagem.PASSAR, "Não passar", "Não passar a ferro") { c ->
        ferro(c); proibido(c)
    },

    SimboloLavagem("seco", GrupoLavagem.A_SECO, "Pode", "Pode lavar a seco (lavanderia)") { c ->
        circulo(c)
    },
    SimboloLavagem("seco-nao", GrupoLavagem.A_SECO, "Não pode", "Não lavar a seco") { c ->
        circulo(c); proibido(c)
    },
)

fun simboloLavagem(codigo: String) = SIMBOLOS_LAVAGEM.firstOrNull { it.codigo == codigo }

/** Lê a coluna "lavagem" da peça na ordem da lista de símbolos. */
fun simbolosDaPeca(lavagem: String): List<SimboloLavagem> {
    val codigos = lavagem.split(",").map { it.trim() }.toSet()
    return SIMBOLOS_LAVAGEM.filter { it.codigo in codigos }
}

/** Marca/desmarca um símbolo, respeitando os grupos de escolha única. */
fun alternarSimbolo(marcados: List<String>, s: SimboloLavagem): List<String> {
    if (s.codigo in marcados) return marcados - s.codigo
    val semOutrosDoGrupo = if (s.grupo.varios) marcados
    else marcados.filter { simboloLavagem(it)?.grupo != s.grupo }
    // "Não usar secadora" não combina com as outras de secadora, mas varal etc. podem somar.
    return semOutrosDoGrupo + s.codigo
}

@Composable
fun DesenhoSimbolo(s: SimboloLavagem, cor: Color, tamanho: Dp = 40.dp) {
    Canvas(Modifier.size(tamanho)) { s.desenho(this, cor) }
}

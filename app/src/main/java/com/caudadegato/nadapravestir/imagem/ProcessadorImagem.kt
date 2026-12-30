package com.caudadegato.nadapravestir.imagem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.caudadegato.nadapravestir.dados.TODAS_CORES_PADRAO
import com.caudadegato.nadapravestir.dados.CorNomeada
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ProcessadorImagem {
    private const val LADO_MAXIMO = 1600

    private val segmentador by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        )
    }

    /** Abre a foto já reduzida (lado maior até 1600 px) e na posição certa. */
    suspend fun carregar(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, limites) }
        var amostra = 1
        while (max(limites.outWidth, limites.outHeight) / (amostra * 2) >= LADO_MAXIMO) amostra *= 2
        val opcoes = BitmapFactory.Options().apply {
            inSampleSize = amostra
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opcoes) }
            ?: error("Não consegui abrir essa foto")

        val rotacao = runCatching {
            cr.openInputStream(uri).use { ExifInterface(it!!).rotationDegrees }
        }.getOrDefault(0)
        if (rotacao != 0) {
            val m = Matrix().apply { postRotate(rotacao.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val maior = max(bmp.width, bmp.height)
        if (maior > LADO_MAXIMO) {
            val f = LADO_MAXIMO.toFloat() / maior
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
        }
        bmp
    }

    /**
     * Remove o fundo no próprio celular (ML Kit). Devolve a peça sem fundo, do MESMO tamanho
     * da foto (para o pincel conseguir "restaurar" pegando os pixels da foto original).
     * Para guardar, use [cortarBordasVazias].
     */
    suspend fun removerFundo(foto: Bitmap): Bitmap {
        val resultado = segmentador.process(InputImage.fromBitmap(foto, 0)).await()
        val frente = resultado.foregroundBitmap ?: error("Não achei nenhuma peça na foto")
        if (cortarBordasVazias(frente) == null) error("Não achei nenhuma peça na foto")
        return frente
    }

    /**
     * Encaixa um recorte já guardado (sem as bordas vazias) de volta na posição dele dentro da
     * foto com fundo, procurando o lugar onde os pixels batem. Devolve uma imagem do tamanho da foto.
     */
    fun encaixarRecorte(fundo: Bitmap, recorte: Bitmap): Bitmap {
        val fw = fundo.width; val fh = fundo.height
        val rw = recorte.width; val rh = recorte.height
        val cheio = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
        val tela = android.graphics.Canvas(cheio)
        if (rw > fw || rh > fh) {
            tela.drawBitmap(recorte, ((fw - rw) / 2).toFloat(), ((fh - rh) / 2).toFloat(), null)
            return cheio
        }
        val fpx = IntArray(fw * fh).also { fundo.getPixels(it, 0, fw, 0, 0, fw, fh) }
        val rpx = IntArray(rw * rh).also { recorte.getPixels(it, 0, rw, 0, 0, rw, rh) }
        // Pontos de amostra: pixels bem opacos do recorte, espalhados.
        val opacos = ArrayList<Int>()
        for (i in rpx.indices) if (Color.alpha(rpx[i]) >= 250) opacos += i
        if (opacos.isEmpty()) {
            tela.drawBitmap(recorte, 0f, 0f, null)
            return cheio
        }
        val passoAmostra = max(1, opacos.size / 400)
        val amostras = opacos.filterIndexed { i, _ -> i % passoAmostra == 0 }
        val ax = IntArray(amostras.size) { amostras[it] % rw }
        val ay = IntArray(amostras.size) { amostras[it] / rw }

        fun diferenca(dx: Int, dy: Int, limite: Long): Long {
            var soma = 0L
            for (k in ax.indices) {
                val a = rpx[ay[k] * rw + ax[k]]
                val b = fpx[(ay[k] + dy) * fw + ax[k] + dx]
                soma += kotlin.math.abs(Color.red(a) - Color.red(b)) +
                    kotlin.math.abs(Color.green(a) - Color.green(b)) +
                    kotlin.math.abs(Color.blue(a) - Color.blue(b))
                if (soma >= limite) return soma
            }
            return soma
        }

        var melhor = Long.MAX_VALUE; var mx = 0; var my = 0
        val grosso = 3
        var dy = 0
        while (dy <= fh - rh) {
            var dx = 0
            while (dx <= fw - rw) {
                val d = diferenca(dx, dy, melhor)
                if (d < melhor) { melhor = d; mx = dx; my = dy }
                dx += grosso
            }
            dy += grosso
        }
        // Ajuste fino em volta do melhor ponto.
        val cx = mx; val cy = my
        for (y in (cy - grosso)..(cy + grosso)) for (x in (cx - grosso)..(cx + grosso)) {
            if (x < 0 || y < 0 || x > fw - rw || y > fh - rh) continue
            val d = diferenca(x, y, melhor)
            if (d < melhor) { melhor = d; mx = x; my = y }
        }
        tela.drawBitmap(recorte, mx.toFloat(), my.toFloat(), null)
        return cheio
    }

    /** Corta as bordas transparentes. Devolve null se não sobrou nada visível. */
    fun cortarBordasVazias(bmp: Bitmap): Bitmap? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (Color.alpha(px[y * w + x]) > 20) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < 0) return null
        val margem = 12
        minX = (minX - margem).coerceAtLeast(0)
        minY = (minY - margem).coerceAtLeast(0)
        maxX = (maxX + margem).coerceAtMost(w - 1)
        maxY = (maxY + margem).coerceAtMost(h - 1)
        return Bitmap.createBitmap(bmp, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    fun paraWebp(bmp: Bitmap, qualidade: Int = 88): ByteArray {
        val saida = ByteArrayOutputStream()
        val formato = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        bmp.compress(formato, qualidade, saida)
        return saida.toByteArray()
    }

    /** Sugere a cor da peça: a cor mais frequente entre os pixels visíveis do recorte. */
    fun sugerirCor(recorte: Bitmap): CorNomeada {
        val passo = max(1, max(recorte.width, recorte.height) / 120)
        val contagem = HashMap<Int, IntArray>() // chave = cor reduzida; valor = [qtd, somaR, somaG, somaB]
        var y = 0
        while (y < recorte.height) {
            var x = 0
            while (x < recorte.width) {
                val c = recorte.getPixel(x, y)
                if (Color.alpha(c) > 200) {
                    val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
                    val chave = (r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)
                    val a = contagem.getOrPut(chave) { IntArray(4) }
                    a[0]++; a[1] += r; a[2] += g; a[3] += b
                }
                x += passo
            }
            y += passo
        }
        val melhor = contagem.values.maxByOrNull { it[0] } ?: return TODAS_CORES_PADRAO.first()
        val r = melhor[1] / melhor[0]; val g = melhor[2] / melhor[0]; val b = melhor[3] / melhor[0]
        return TODAS_CORES_PADRAO.minBy {
            val c = Color.parseColor(it.hex)
            val dr = Color.red(c) - r; val dg = Color.green(c) - g; val db = Color.blue(c) - b
            2 * dr * dr + 4 * dg * dg + 3 * db * db
        }
    }

    /** Abre só o tamanho necessário para mostrar na tela. */
    fun decodificar(dados: ByteArray, ladoMax: Int): Bitmap? {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(dados, 0, dados.size, limites)
        var amostra = 1
        while (max(limites.outWidth, limites.outHeight) / (amostra * 2) >= ladoMax) amostra *= 2
        return BitmapFactory.decodeByteArray(dados, 0, dados.size, BitmapFactory.Options().apply { inSampleSize = amostra })
    }
}

package com.caudadegato.nadapravestir.imagem

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.MimeTypeMap
import com.caudadegato.nadapravestir.dados.CalendarioDao
import com.caudadegato.nadapravestir.dados.Selfie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** As selfies ficam em files/selfies, do jeito que saíram da câmera (sem comprimir). O banco só guarda o nome do arquivo. */
object Selfies {
    fun pasta(c: Context) = File(c.filesDir, "selfies").apply { mkdirs() }
    fun arquivo(c: Context, s: Selfie) = File(pasta(c), s.nomeArquivo)
    private fun miniatura(c: Context, nomeArquivo: String) = File(File(c.cacheDir, "miniaturas").apply { mkdirs() }, "$nomeArquivo.webp")

    fun apagarMiniaturas(c: Context) { File(c.cacheDir, "miniaturas").deleteRecursively() }

    /** Guarda uma cópia exata da foto e põe ela no dia. */
    suspend fun guardar(c: Context, dao: CalendarioDao, origem: Uri, dia: String, registroId: Long?): Selfie = withContext(Dispatchers.IO) {
        val tipo = c.contentResolver.getType(origem)
        val extensao = tipo?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "jpg"
        val nome = "selfie-$dia-${UUID.randomUUID().toString().take(8)}.$extensao"
        val destino = File(pasta(c), nome)
        try {
            c.contentResolver.openInputStream(origem)!!.use { entra -> destino.outputStream().use { entra.copyTo(it) } }
            check(destino.length() > 0) { "foto vazia" }
            val s = Selfie(dia = dia, registroId = registroId, nomeArquivo = nome)
            s.copy(id = dao.inserirSelfie(s))
        } catch (e: Exception) {
            destino.delete()
            throw e
        }
    }

    suspend fun apagar(c: Context, dao: CalendarioDao, s: Selfie) = withContext(Dispatchers.IO) {
        dao.apagarSelfie(s.id)
        arquivo(c, s).delete()
        miniatura(c, s.nomeArquivo).delete()
    }

    /** Abre a selfie pequena; na primeira vez guarda a miniatura, para não reabrir a foto original toda hora. */
    suspend fun abrirMiniatura(c: Context, s: Selfie): Bitmap? = withContext(Dispatchers.IO) {
        val mini = miniatura(c, s.nomeArquivo)
        if (mini.exists()) ProcessadorImagem.decodificar(mini.readBytes(), 360)?.let { return@withContext it }
        abrir(c, s, 360)?.also { bmp -> runCatching { mini.writeBytes(ProcessadorImagem.paraWebp(bmp, 80)) } }
    }

    suspend fun abrir(c: Context, s: Selfie, ladoMax: Int): Bitmap? =
        runCatching { ProcessadorImagem.carregar(c, Uri.fromFile(arquivo(c, s)), ladoMax) }.getOrNull()
}

package com.caudadegato.nadapravestir.exportar

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.imagem.Selfies
import com.caudadegato.nadapravestir.lembrete.Lembrete
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/** Um problema que dá para explicar na tela. */
class ErroDeImportacao(mensagem: String) : Exception(mensagem)

/** O que tem num ZIP (ou no app). */
data class Conteudo(val pecas: Int, val looks: Int, val dias: Int, val selfies: Int) {
    val vazio get() = pecas + looks + dias + selfies == 0

    override fun toString() = listOf(
        "$pecas ${if (pecas == 1) "peça" else "peças"}",
        "$looks ${if (looks == 1) "look salvo" else "looks salvos"}",
        "$dias ${if (dias == 1) "look" else "looks"} no calendário",
        "$selfies ${if (selfies == 1) "selfie" else "selfies"}",
    ).joinToString("\n") { "• $it" }
}

/** [selfiesFaltando] = selfies que o banco conhece, mas cuja foto não veio no ZIP. */
data class Preparado(val noZip: Conteudo, val noApp: Conteudo, val selfiesFaltando: Int)

/**
 * "Importar dados": lê o ZIP do "Exportar tudo" e põe no lugar do que está no app.
 * [preparar] só confere o arquivo, sem mexer em nada; [aplicar] faz a troca, que vale inteira ou não vale.
 */
object Importador {
    private fun pasta(c: Context) = File(c.filesDir, "importando")
    private fun bancoDoZip(c: Context) = File(pasta(c), BancoDeDados.NOME_ARQUIVO)
    private fun selfiesDoZip(c: Context) = File(pasta(c), "selfies")
    private fun configDoZip(c: Context) = File(pasta(c), "configuracoes.json")

    fun descartar(c: Context) { pasta(c).deleteRecursively() }

    suspend fun preparar(c: Context, banco: BancoDeDados, origem: Uri): Preparado = withContext(Dispatchers.IO) {
        descartar(c)
        try {
            extrair(c, origem)
            conferirVersao(bancoDoZip(c))
            lerBancoDoZip(c) { doZip ->
                val fotos = nomesDasSelfies(doZip)
                Preparado(contar(doZip), contar(banco.openHelper.writableDatabase),
                    fotos.count { !File(selfiesDoZip(c), it).exists() })
            }
        } catch (e: Exception) {
            descartar(c)
            throw e
        }
    }

    /** Troca os dados do app pelos do ZIP já conferido. Se algo falhar, o app continua como estava. */
    suspend fun aplicar(c: Context, banco: BancoDeDados) = withContext(Dispatchers.IO + NonCancellable) {
        val config = configDoZip(c).takeIf { it.exists() }?.let { JSONObject(it.readText()) }
        val copiadas = ArrayList<File>()
        try {
            val manter = HashSet<String>()
            lerBancoDoZip(c) { doZip ->
                for (nome in nomesDasSelfies(doZip)) {
                    manter += nome
                    val foto = File(selfiesDoZip(c), nome)
                    val destino = File(Selfies.pasta(c), nome)
                    // O nome é único por foto: se já existe, é a mesma.
                    if (!foto.exists() || destino.exists()) continue
                    copiadas += destino
                    if (!foto.renameTo(destino)) foto.copyTo(destino)
                }
                banco.runInTransaction { trocarTabelas(doZip, banco.openHelper.writableDatabase) }
            }
            // Daqui em diante os dados novos já valem: só falta limpar as fotos antigas.
            copiadas.clear()
            Selfies.pasta(c).listFiles()?.filter { it.name !in manter }?.forEach { it.delete() }
            Selfies.apagarMiniaturas(c)
        } catch (e: Throwable) {
            copiadas.forEach { it.delete() }
            throw e
        } finally {
            descartar(c)
        }
        if (config != null) Configuracoes.trocarPor(c, config) // o tema novo aparece quando a tela reabre
        Lembrete.agendar(c)
    }

    private fun extrair(c: Context, origem: Uri) {
        selfiesDoZip(c).mkdirs()
        try {
            c.contentResolver.openInputStream(origem)!!.use { entrada ->
                ZipInputStream(entrada.buffered()).use { zip ->
                    while (true) {
                        val item = zip.nextEntry ?: break
                        if (item.isDirectory) continue
                        // Só o nome final é usado, então um ZIP estranho não consegue escrever fora da pasta.
                        val nome = item.name.substringAfterLast('/')
                        val destino = when {
                            item.name == "banco/${BancoDeDados.NOME_ARQUIVO}" -> bancoDoZip(c)
                            item.name == "configuracoes.json" -> configDoZip(c)
                            item.name.startsWith("selfies/") && nomeSeguro(nome) -> File(selfiesDoZip(c), nome)
                            else -> continue // as outras partes repetem o que já está no banco
                        }
                        destino.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        } catch (e: IOException) {
            if (c.filesDir.usableSpace < 20_000_000) throw ErroDeImportacao("Falta espaço no celular para importar.")
            throw ErroDeImportacao("Não consegui ler o arquivo. Ele pode estar incompleto ou não ser um ZIP.")
        }
        if (!bancoDoZip(c).exists()) throw ErroDeImportacao("Esse arquivo não é um ZIP do \"Exportar tudo\".")
    }

    private fun nomeSeguro(nome: String) = nome.isNotEmpty() && nome != "." && nome != ".." && '/' !in nome && '\\' !in nome

    private fun conferirVersao(arquivo: File) {
        val versao = try {
            SQLiteDatabase.openDatabase(arquivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                val ok = db.rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                if (ok) db.version else 0
            }
        } catch (e: RuntimeException) { 0 }
        if (versao < 1) throw ErroDeImportacao("A cópia dos dados dentro do ZIP está estragada.")
        if (versao > BancoDeDados.VERSAO) throw ErroDeImportacao("Esse ZIP veio de uma versão mais nova do app. Atualize o app e tente de novo.")
    }

    /** Abre o banco do ZIP pelo mesmo caminho do app, que já atualiza os de versões antigas e confere as tabelas. */
    private fun <T> lerBancoDoZip(c: Context, bloco: (SupportSQLiteDatabase) -> T): T {
        val banco = BancoDeDados.abrir(c, bancoDoZip(c).path)
        try {
            val db = try { banco.openHelper.writableDatabase } catch (e: RuntimeException) {
                throw ErroDeImportacao("Os dados desse ZIP não são deste app.")
            }
            return bloco(db)
        } finally {
            banco.close()
        }
    }

    private fun contar(db: SupportSQLiteDatabase): Conteudo {
        fun linhas(tabela: String) = db.query("SELECT COUNT(*) FROM `$tabela`").use { it.moveToFirst(); it.getInt(0) }
        return Conteudo(linhas("pecas"), linhas("looks"), linhas("registros"), linhas("selfies"))
    }

    private fun nomesDasSelfies(db: SupportSQLiteDatabase) = db.query("SELECT nomeArquivo FROM selfies").use { c ->
        buildList { while (c.moveToNext()) c.getString(0).takeIf(::nomeSeguro)?.let { add(it) } }
    }

    /** Copia todas as tabelas, com os mesmos ids. A lista vem do próprio banco, então tabela nova entra sozinha. */
    private fun trocarTabelas(de: SupportSQLiteDatabase, para: SupportSQLiteDatabase) {
        val tabelas = para.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' " +
            "AND name NOT IN ('android_metadata', 'room_master_table')").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        para.execSQL("PRAGMA defer_foreign_keys = ON") // a ordem das tabelas não importa; confere tudo no fim
        tabelas.forEach { para.execSQL("DELETE FROM `$it`") }
        for (tabela in tabelas) de.query("SELECT * FROM `$tabela`").use { c ->
            while (c.moveToNext()) para.insert(tabela, SQLiteDatabase.CONFLICT_ABORT, linha(c))
        }
    }

    private fun linha(c: Cursor) = ContentValues().apply {
        for (i in 0 until c.columnCount) when (c.getType(i)) {
            Cursor.FIELD_TYPE_NULL -> putNull(c.getColumnName(i))
            Cursor.FIELD_TYPE_INTEGER -> put(c.getColumnName(i), c.getLong(i))
            Cursor.FIELD_TYPE_FLOAT -> put(c.getColumnName(i), c.getDouble(i))
            Cursor.FIELD_TYPE_BLOB -> put(c.getColumnName(i), c.getBlob(i))
            else -> put(c.getColumnName(i), c.getString(i))
        }
    }
}

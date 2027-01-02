package com.caudadegato.nadapravestir

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.dados.Imagem
import com.caudadegato.nadapravestir.dados.Look
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.Registro
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.exportar.Conteudo
import com.caudadegato.nadapravestir.exportar.ErroDeImportacao
import com.caudadegato.nadapravestir.exportar.Exportador
import com.caudadegato.nadapravestir.exportar.Importador
import com.caudadegato.nadapravestir.imagem.Selfies
import com.caudadegato.nadapravestir.lembrete.Lembrete
import com.caudadegato.nadapravestir.ui.Cores
import com.caudadegato.nadapravestir.ui.Jeans
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ImportarTest {
    private val c: Context = ApplicationProvider.getApplicationContext()
    private var banco = BancoDeDados.abrir(c)
    private val zip = File(c.cacheDir, "tudo.zip")
    private val prefs get() = c.getSharedPreferences("config", Context.MODE_PRIVATE)

    @After
    fun fechar() { banco.close() }

    /** Todas as linhas de todas as tabelas, para comparar antes e depois. */
    private fun retrato(): Map<String, List<String>> {
        val db = banco.openHelper.writableDatabase
        fun lista(sql: String) = db.query(sql).use { q ->
            buildList {
                while (q.moveToNext()) add((0 until q.columnCount).joinToString("|") {
                    if (q.getType(it) == android.database.Cursor.FIELD_TYPE_BLOB) q.getBlob(it).contentHashCode().toString() else q.getString(it) ?: "null"
                })
            }
        }
        return lista("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata','room_master_table')")
            .associateWith { lista("SELECT * FROM $it").sorted() }
    }

    private suspend fun encher() {
        val a = banco.pecas().inserir(Peca(nome = "Saia, \"midi\"", categoria = "Saias", cor = "Preto", corHex = "#000000",
            tags = "Casual", preco = 59.9, status = "cesto", arquivada = true, tecido = "Linho", dataCompra = 1_700_000_000_000, lavagem = "varal"))
        val apagada = banco.pecas().inserir(Peca(nome = "x", categoria = "Blusas", cor = "", corHex = ""))
        val b = banco.pecas().inserir(Peca(nome = "Blusa", categoria = "Blusas", cor = "", corHex = ""))
        banco.pecas().apagar(banco.pecas().todasAgora().first { it.id == apagada })
        listOf("recorte", "fundo", "etiqueta").forEach { t ->
            banco.pecas().inserirImagem(Imagem(pecaId = a, tipo = t, nomeArquivo = "$a-$t.webp", dados = ByteArray(400_000) { (it * t.length).toByte() }))
        }
        banco.openHelper.writableDatabase.execSQL("INSERT INTO opcoes (tipo, nome, hex, ordem, familia) VALUES ('cor', 'Minha cor', '#123456', 999, 'f0')")
        banco.looks().salvar(Look(nome = "Look 1"), setOf(a, b))
        val look = banco.looks().todosAgora().single().look.id
        banco.calendario().salvar(Registro(dia = "2027-01-01", situacao = "usado", lookId = look, nome = "Look 1"), setOf(a, b))
        banco.calendario().salvar(Registro(dia = "2027-02-01", situacao = "planejado"), setOf(b))
        val registro = banco.calendario().todosAgora().first { it.registro.lookId == look }.registro.id
        listOf("s1.jpg" to registro, "s2.heic" to null).forEach { (nome, r) ->
            File(Selfies.pasta(c), nome).writeBytes(nome.toByteArray())
            banco.calendario().inserirSelfie(Selfie(dia = "2027-01-01", registroId = r, nomeArquivo = nome))
        }
        Cores.escolher(c, Jeans)
        Lembrete.configurar(c, true, 1234)
        prefs.edit().putString("fileiras", "CIMA,BAIXO").putBoolean("calendario_semana", true).apply()
    }

    /** Como se fosse outra instalação: sem dados, só com uma peça e uma selfie que devem sumir. */
    private suspend fun appNovo() {
        banco.close()
        c.deleteDatabase(BancoDeDados.NOME_ARQUIVO)
        Selfies.pasta(c).deleteRecursively()
        prefs.edit().clear().commit()
        banco = BancoDeDados.abrir(c)
        banco.pecas().inserir(Peca(nome = "Velha", categoria = "Blusas", cor = "", corHex = ""))
        File(Selfies.pasta(c), "velha.jpg").writeText("velha")
        banco.calendario().inserirSelfie(Selfie(dia = "2026-01-01", nomeArquivo = "velha.jpg"))
    }

    private suspend fun exportar() = Exportador.exportarTudo(c, banco, Uri.fromFile(zip))
    private suspend fun preparar() = Importador.preparar(c, banco, Uri.fromFile(zip))
    private suspend fun erro(): String = try { preparar(); "" } catch (e: ErroDeImportacao) { e.message!! }

    /** Refaz o ZIP trocando ou tirando (null) partes dele. */
    private fun mexerNoZip(troca: (String, ByteArray) -> ByteArray?) {
        val partes = ZipInputStream(zip.inputStream()).use { z ->
            generateSequence { z.nextEntry }.map { it.name to z.readBytes() }.toList()
        }
        ZipOutputStream(zip.outputStream()).use { z ->
            partes.forEach { (n, d) -> troca(n, d)?.let { z.putNextEntry(ZipEntry(n)); z.write(it); z.closeEntry() } }
        }
    }

    @Test
    fun exportarEImportarTrazTudoIgual() = runBlocking {
        encher()
        val antes = retrato()
        val config = prefs.all.toMap()
        assertTrue("toda tabela tem algo para comparar", antes.values.none { it.isEmpty() })
        exportar()
        appNovo()

        val p = preparar()
        assertEquals(Conteudo(2, 1, 2, 2), p.noZip)
        assertEquals(Conteudo(1, 0, 0, 1), p.noApp)
        assertEquals(0, p.selfiesFaltando)
        assertEquals("só conferir não muda nada", "Velha", banco.pecas().todasAgora().single().nome)

        Importador.aplicar(c, banco)
        assertEquals(antes, retrato())
        assertEquals(config, prefs.all.toMap())
        assertEquals(setOf("s1.jpg", "s2.heic"), Selfies.pasta(c).list()!!.toSet())
        assertArrayEquals("s2.heic".toByteArray(), File(Selfies.pasta(c), "s2.heic").readBytes())
        assertFalse(File(c.filesDir, "importando").exists())

        // Importar de novo por cima dele mesmo também não perde nada.
        preparar(); Importador.aplicar(c, banco)
        assertEquals(antes, retrato())
        assertEquals(2, Selfies.pasta(c).list()!!.size)
    }

    /** O app que já está no celular exporta sem configuracoes.json, e um mais antigo tem banco sem calendário. */
    @Test
    fun zipAntigoTambemEntra() = runBlocking {
        encher()
        exportar()
        val db = File(c.cacheDir, "v7.db")
        mexerNoZip { nome, dados ->
            when {
                nome == "configuracoes.json" || nome.startsWith("selfies/") -> null
                nome.startsWith("banco/") -> {
                    db.writeBytes(dados)
                    SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                        listOf("selfies", "registro_pecas", "registros").forEach { t -> it.execSQL("DROP TABLE $t") }
                        it.version = 7
                    }
                    db.readBytes()
                }
                else -> dados
            }
        }
        appNovo()
        prefs.edit().putString("tema", "fica").commit()
        assertEquals(Conteudo(2, 1, 0, 0), preparar().noZip)
        Importador.aplicar(c, banco)
        assertEquals(2, banco.pecas().todasAgora().size)
        assertEquals("fica", prefs.getString("tema", null))
    }

    @Test
    fun arquivoRuimNaoMudaNada() = runBlocking {
        encher()
        exportar()
        val bom = zip.readBytes()
        appNovo()
        val antes = retrato()

        zip.writeBytes(bom.copyOf(bom.size / 2)); assertTrue(erro().isNotEmpty())
        zip.writeText("isto não é um zip"); assertTrue(erro().isNotEmpty())
        zip.writeBytes(bom); mexerNoZip { n, d -> if (n.startsWith("banco/")) null else d }
        assertTrue("Exportar tudo" in erro())
        zip.writeBytes(bom); mexerNoZip { n, d -> if (n.startsWith("banco/")) ByteArray(5000) { 7 } else d }
        assertTrue("estragada" in erro())
        zip.writeBytes(bom); mexerNoZip { n, d -> if (n.startsWith("banco/")) d.also { it[63] = 99 } else d } // versão do banco
        assertTrue("mais nova" in erro())
        zip.writeBytes(bom); mexerNoZip { n, d -> if (n == "selfies/s1.jpg") null else d }
        assertEquals(1, preparar().selfiesFaltando)
        Importador.descartar(c)

        assertEquals(antes, retrato())
        assertTrue(File(Selfies.pasta(c), "velha.jpg").exists())
        assertFalse(File(c.filesDir, "importando").exists())
    }
}

package com.caudadegato.nadapravestir

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.dados.CorNomeada
import com.caudadegato.nadapravestir.dados.Opcao
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.TipoOpcao
import com.caudadegato.nadapravestir.dados.coresParaSugerir
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Criar, editar e apagar cores, com um banco de verdade na memória. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoresTest {
    private val banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BancoDeDados::class.java)
        .allowMainThreadQueries().build()
    private val dao = banco.pecas()

    @After
    fun fechar() = banco.close()

    private suspend fun peca(cor: String, hex: String) = dao.inserir(Peca(nome = "x", categoria = "Blusas", cor = cor, corHex = hex))
    private suspend fun cores() = dao.todasAgora().map { it.cor to it.corHex }
    private suspend fun criar(nome: String, hex: String): Opcao {
        dao.criarCor(Opcao(tipo = TipoOpcao.COR, nome = nome, hex = hex, familia = "f9"))
        return dao.opcao(TipoOpcao.COR, nome)!!
    }

    @Test
    fun corNovaNaoMexeNasPecasSalvas() = runBlocking {
        peca("Azul, Branco", "#0000FF,#FFFFFF"); peca("", "")
        criar("Goiaba", "#FF5566")
        assertEquals(listOf("Azul, Branco" to "#0000FF,#FFFFFF", "" to ""), cores())
    }

    @Test
    fun corApagadaSaiDasPecasESoEla() = runBlocking {
        val azul = criar("Azul", "#0000FF"); criar("Azul-claro", "#AAAAFF")
        peca("Preto, Azul, Branco", "#000000,#0000FF,#FFFFFF"); peca("Azul", "#0000FF"); peca("Azul-claro", "#AAAAFF")
        dao.apagarCor(azul)
        assertEquals(listOf("Preto, Branco" to "#000000,#FFFFFF", "" to "", "Azul-claro" to "#AAAAFF"), cores())
        assertEquals(listOf("Azul-claro"), dao.opcoesAgora(TipoOpcao.COR).map { it.nome })
    }

    @Test
    fun recriarCorApagadaNaoVoltaParaAsPecas() = runBlocking {
        peca("Goiaba, Preto", "#FF5566,#000000") // sobra de uma cor apagada na versão antiga
        criar("goiaba", "#FF0000")
        assertEquals(listOf("Preto" to "#000000"), cores())
    }

    @Test
    fun editarCorAcompanhaNasPecasSemPegarSobras() = runBlocking {
        val azul = criar("Azul", "#0000FF")
        peca("Preto, Azul", "#000000,#0000FF"); peca("Anil", "#111199")
        dao.editarCor(azul, "Anil", "#2222AA")
        assertEquals(listOf("Preto, Anil" to "#000000,#2222AA", "" to ""), cores())
        dao.editarCor(dao.opcao(TipoOpcao.COR, "Anil")!!, "ANIL", "#2222AA")
        assertEquals("Preto, ANIL", cores().first().first)
    }

    @Test
    fun sugestaoSoUsaCorProntaQueAindaEstaNaLista() {
        val lista = listOf(CorNomeada("Azul", "#0000FF"), CorNomeada("Goiaba", "#FF5566"))
        assertEquals(listOf(lista[0]), coresParaSugerir(lista))
    }
}

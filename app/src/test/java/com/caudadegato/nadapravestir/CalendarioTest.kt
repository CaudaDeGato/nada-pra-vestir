package com.caudadegato.nadapravestir

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.dados.Look
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.Registro
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.Situacao
import com.caudadegato.nadapravestir.dados.semanasDoMes
import com.caudadegato.nadapravestir.dados.usos
import com.caudadegato.nadapravestir.lembrete.Lembrete
import com.caudadegato.nadapravestir.lembrete.avisoDoDia
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CalendarioTest {
    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private var banco = BancoDeDados.abrir(contexto)
    private val dao get() = banco.calendario()
    private val hoje = LocalDate.of(2027, 1, 1)

    @After
    fun fechar() { banco.close(); contexto.deleteDatabase(BancoDeDados.NOME_ARQUIVO) }

    private suspend fun peca(nome: String = "x") = banco.pecas().inserir(Peca(nome = nome, categoria = "Blusas", cor = "", corHex = ""))

    /** Volta o banco para como era na versão 7 e abre de novo: a atualização não pode perder nada. */
    @Test
    fun atualizarDaVersao7NaoPerdeDados() = runBlocking {
        val p = peca("Camiseta")
        banco.looks().salvar(Look(nome = "Look 1"), setOf(p))
        banco.close()
        SQLiteDatabase.openDatabase(contexto.getDatabasePath(BancoDeDados.NOME_ARQUIVO).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            listOf("selfies", "registro_pecas", "registros").forEach { t -> it.execSQL("DROP TABLE $t") }
            it.version = 7
        }
        banco = BancoDeDados.abrir(contexto)
        assertEquals(listOf("Camiseta"), banco.pecas().todasAgora().map { it.nome })
        assertEquals(setOf(p), banco.looks().todosAgora().single().pecaIds)
        dao.salvar(Registro(dia = "2027-01-01", situacao = Situacao.USADO), setOf(p))
        assertEquals(1, dao.todosAgora().size)
    }

    @Test
    fun soOConfirmadoContaNosUsos() = runBlocking {
        val p = peca()
        dao.salvar(Registro(dia = "2026-12-30", situacao = Situacao.USADO), setOf(p))
        dao.salvar(Registro(dia = "2026-12-30", situacao = Situacao.USADO), setOf(p)) // dois looks no mesmo dia = um uso
        val plano = dao.salvar(Registro(dia = "2026-12-31", situacao = Situacao.PLANEJADO), setOf(p))
        assertEquals(1, dao.todosAgora().usos { p in it.pecaIds }.vezes)
        assertEquals(1, dao.contarPendentes(hoje.toString()))
        dao.mudarSituacao(plano, Situacao.USADO)
        val usos = dao.todosAgora().usos { p in it.pecaIds }
        assertEquals(2, usos.vezes)
        assertEquals(LocalDate.of(2026, 12, 31), usos.ultima)
        assertEquals(0, dao.contarPendentes(hoje.toString()))
    }

    @Test
    fun apagarLookSalvoNaoApagaOHistorico() = runBlocking {
        val p = peca()
        val look = Look(nome = "Festa")
        val id = banco.looks().salvar(look, setOf(p))
        dao.salvar(Registro(dia = "2027-01-01", situacao = Situacao.USADO, lookId = id, nome = "Festa"), setOf(p))
        banco.looks().apagar(look.copy(id = id))
        val r = dao.todosAgora().single()
        assertNull(r.registro.lookId)
        assertEquals("Festa", r.registro.nome)
        assertEquals(setOf(p), r.pecaIds)
    }

    @Test
    fun selfiesAcompanhamOLook() = runBlocking {
        dao.inserirSelfie(Selfie(dia = "2027-01-01", nomeArquivo = "a.jpg"))
        val id = dao.salvar(Registro(dia = "2027-01-01", situacao = Situacao.USADO), setOf(peca()))
        assertEquals(id, dao.selfiesAgora().single().registroId)
        dao.mover(dao.todosAgora().single().registro, LocalDate.of(2026, 12, 25), hoje)
        assertEquals("2026-12-25", dao.selfiesAgora().single().dia)
        dao.apagar(id)
        assertEquals(1, dao.selfiesAgora().size) // tirar o look do dia não apaga a selfie
        assertNull(dao.selfiesAgora().single().registroId)
    }

    @Test
    fun usadoMovidoParaOFuturoViraPlano() = runBlocking {
        dao.salvar(Registro(dia = "2027-01-01", situacao = Situacao.USADO), setOf(peca()))
        dao.mover(dao.todosAgora().single().registro, hoje.plusDays(2), hoje)
        assertEquals(Situacao.PLANEJADO, dao.todosAgora().single().registro.situacao)
    }

    @Test
    fun semanasComecamNoDomingo() {
        val janeiro = semanasDoMes(LocalDate.of(2027, 1, 15))
        assertEquals(LocalDate.of(2026, 12, 27), janeiro.first().first())
        assertEquals(6, janeiro.size)
        assertEquals(LocalDate.of(2027, 2, 6), janeiro.last().last())
        assertEquals(4, semanasDoMes(LocalDate.of(2026, 2, 1)).size) // fevereiro que cabe certinho
    }

    @Test
    fun proximoLembrete() {
        val agora = LocalDateTime.of(2027, 1, 1, 20, 0)
        assertEquals(LocalDateTime.of(2027, 1, 1, 21, 0), Lembrete.proximo(agora, 21 * 60))
        assertEquals(LocalDateTime.of(2027, 1, 2, 20, 0), Lembrete.proximo(agora, 20 * 60))
    }

    @Test
    fun textoDoLembrete() = runBlocking {
        val p = peca()
        assertEquals("O que você vestiu hoje?", avisoDoDia(dao.doDia("2027-01-01"), 0)!!.titulo)
        val id = dao.salvar(Registro(dia = "2027-01-01", situacao = Situacao.PLANEJADO, nome = "Festa"), setOf(p))
        val aviso = avisoDoDia(dao.doDia("2027-01-01"), 0)!!
        assertEquals("Foi de \"Festa\" mesmo?", aviso.titulo)
        assertEquals(id, aviso.confirmar)
        dao.mudarSituacao(id, Situacao.USADO)
        assertNull(avisoDoDia(dao.doDia("2027-01-01"), 0)) // já registrou: não incomoda
        assertEquals(2, avisoDoDia(dao.doDia("2027-01-01"), 2)!!.pendentes)
    }
}

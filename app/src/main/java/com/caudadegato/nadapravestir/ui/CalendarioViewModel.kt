package com.caudadegato.nadapravestir.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.Look
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Registro
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.Situacao
import com.caudadegato.nadapravestir.dados.situacaoPara
import com.caudadegato.nadapravestir.imagem.Selfies
import com.caudadegato.nadapravestir.lembrete.Lembrete
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Qual visão o Calendário mostra ao abrir o app (em Configurações). */
enum class VisaoInicial(val nome: String) {
    MES("Mês"), SEMANA("Semana"), ULTIMA("A última que usei");

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)
        fun escolhida(c: Context) = entries.firstOrNull { it.name == prefs(c).getString("calendario_visao", null) } ?: MES
        fun escolher(c: Context, v: VisaoInicial) = prefs(c).edit().putString("calendario_visao", v.name).apply()
        fun abreNaSemana(c: Context) = when (escolhida(c)) {
            MES -> false
            SEMANA -> true
            ULTIMA -> prefs(c).getBoolean("calendario_semana", false)
        }
        fun lembrarUltima(c: Context, semana: Boolean) = prefs(c).edit().putBoolean("calendario_semana", semana).apply()
    }
}

/** Estado da aba Calendário e tudo o que ela grava. */
class CalendarioViewModel(app: Application) : AndroidViewModel(app) {
    private val banco = (app as NadaPraVestirApp).banco
    private val dao = banco.calendario()

    /** true = semana; false = mês */
    var semana by mutableStateOf(VisaoInicial.abreNaSemana(app))
        private set
    /** Um dia qualquer do mês (ou da semana) que está na tela. */
    var ancora: LocalDate by mutableStateOf(LocalDate.now())
    /** Quantas selfies estão sendo guardadas agora. */
    var guardandoSelfie by mutableStateOf(false)
        private set

    fun mudarVisao(paraSemana: Boolean, hoje: LocalDate) {
        // Do mês para a semana: se o mês é o atual, vai para a semana de hoje.
        if (paraSemana && ancora.withDayOfMonth(1) == hoje.withDayOfMonth(1)) ancora = hoje
        semana = paraSemana
        VisaoInicial.lembrarUltima(getApplication(), paraSemana)
    }

    private fun lancar(bloco: suspend () -> Unit) {
        viewModelScope.launch {
            bloco()
            Lembrete.apagarAviso(getApplication()) // o que ele perguntava pode já ter sido respondido
        }
    }

    /** O look salvo com exatamente essas peças, para contar nos usos dele mesmo se foi montado na hora. */
    private fun lookIgual(ids: Set<Long>, looks: List<LookComPecas>) = looks.firstOrNull { it.pecaIds == ids }

    fun porNoDia(dia: LocalDate, hoje: LocalDate, ids: Set<Long>, look: LookComPecas?, looks: List<LookComPecas>, aoTerminar: () -> Unit) {
        if (ids.isEmpty()) return
        val salvo = (look ?: lookIgual(ids, looks))?.look
        lancar {
            dao.salvar(Registro(dia = dia.toString(), situacao = situacaoPara(dia, hoje), lookId = salvo?.id, nome = salvo?.nome ?: ""), ids)
            ancora = dia
            aoTerminar()
        }
    }

    /** Troca o look de um registro. Se era um plano que já passou, a troca é a resposta ("troquei"): conta como usado. */
    fun trocar(r: Registro, hoje: LocalDate, ids: Set<Long>, look: LookComPecas?, looks: List<LookComPecas>, aoTerminar: () -> Unit) {
        if (ids.isEmpty()) return
        val salvo = (look ?: lookIgual(ids, looks))?.look
        lancar {
            dao.salvar(r.copy(lookId = salvo?.id, nome = salvo?.nome ?: "",
                situacao = if (r.pendente(hoje)) Situacao.USADO else r.situacao), ids)
            aoTerminar()
        }
    }

    fun mudarSituacao(r: Registro, situacao: String) = lancar { dao.mudarSituacao(r.id, situacao) }

    fun tirar(r: Registro) = lancar { dao.apagar(r.id) }

    fun mover(r: Registro, dia: LocalDate, hoje: LocalDate) = lancar { dao.mover(r, dia, hoje) }

    fun salvarEmMeusLooks(r: RegistroComPecas, nome: String) = lancar {
        val id = banco.looks().salvar(Look(nome = nome), r.pecaIds)
        dao.ligarAoLook(r.registro.id, id, nome)
    }

    /** [temporario] = arquivo da câmera, apagado depois de copiado. */
    fun guardarSelfies(fotos: List<Uri>, dia: LocalDate, registroId: Long?, temporario: File? = null) {
        viewModelScope.launch {
            guardandoSelfie = true
            val falhas = fotos.count { uri ->
                runCatching { Selfies.guardar(getApplication(), dao, uri, dia.toString(), registroId) }.isFailure
            }
            if (falhas == 0) temporario?.delete()
            guardandoSelfie = false
            if (falhas > 0) Toast.makeText(getApplication(), "Não consegui guardar a foto", Toast.LENGTH_LONG).show()
        }
    }

    fun apagarSelfie(s: Selfie) { viewModelScope.launch { Selfies.apagar(getApplication(), dao, s) } }
}

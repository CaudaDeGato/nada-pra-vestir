package com.caudadegato.nadapravestir.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.Fileira
import com.caudadegato.nadapravestir.dados.Look
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.StatusPeca
import com.caudadegato.nadapravestir.dados.sortearLook
import kotlinx.coroutines.launch

/** Filtros do "Testar a sorte". Vazio = vale tudo. */
data class FiltroSorte(val cores: Set<String> = emptySet(), val tags: Set<String> = emptySet()) {
    val vazio get() = cores.isEmpty() && tags.isEmpty()

    /** Precisa ter pelo menos uma das cores E pelo menos uma das tags marcadas. */
    fun aceita(p: Peca) =
        (cores.isEmpty() || coresDaPeca(p).any { it.nome in cores }) && (tags.isEmpty() || tagsDaPeca(p).any { it in tags })
}

fun tagsDaPeca(p: Peca) = p.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }

/** Estado da aba Looks: fica vivo ao trocar de aba e ao abrir outras telas. */
class MontarViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as NadaPraVestirApp).banco.looks()
    private val prefs = app.getSharedPreferences("config", Context.MODE_PRIVATE)

    /** 0 = Montar, 1 = Meus looks, 2 = Colagens */
    var subAba by mutableIntStateOf(0)

    var visiveis by mutableStateOf(carregarFileiras())
        private set
    /** Peça escolhida em cada fileira (sem entrada ou null = nenhuma). */
    var escolhas by mutableStateOf<Map<Fileira, Long?>>(emptyMap())
        private set
    var travadas by mutableStateOf<Set<Fileira>>(emptySet())
        private set
    /** Aumenta quando as escolhas mudam sem ser pelo dedo; as fileiras deslizam até a peça nova. */
    var pedido by mutableIntStateOf(0)
        private set
    /** Look salvo que está sendo editado, ou null se for um novo. */
    var editando by mutableStateOf<Look?>(null)
        private set
    /** Peças do look em edição: aparecem nas fileiras mesmo se estiverem arquivadas. */
    private var pecasDoEditado by mutableStateOf<Set<Long>>(emptySet())
    /** Peças do look em edição que não couberam nas fileiras (duas na mesma): são mantidas ao salvar. */
    private var sobras: Set<Long> = emptySet()
    private var comecou = false
    /** false = as fileiras ligadas aqui valem só desta vez (ao montar um look direto no calendário). */
    var lembrarFileiras = true

    private fun carregarFileiras(): List<Fileira> {
        val salvas = prefs.getString("fileiras", null)?.split(",")
        return Fileira.entries.filter { if (salvas == null) it.padrao else it.name in salvas }
    }

    /** Na primeira vez, já mostra uma peça de cima, uma de baixo e um calçado. */
    fun comecar(pecas: List<Peca>) {
        if (comecou || pecas.isEmpty()) return
        comecou = true
        if (escolhas.isNotEmpty()) return
        escolhas = listOf(Fileira.CIMA, Fileira.BAIXO, Fileira.CALCADOS).filter { it in visiveis }
            .associateWith { daFileira(it, pecas).firstOrNull()?.id }
        pedido++
    }

    /** Como [comecar], mas já com estas peças. */
    fun comecarCom(ids: Set<Long>, pecas: List<Peca>) {
        if (comecou || pecas.isEmpty()) return
        porNasFileiras(ids, pecas)
    }

    /** Peças que aparecem numa fileira. */
    fun daFileira(f: Fileira, pecas: List<Peca>) =
        pecas.filter { Fileira.da(it.categoria) == f && (!it.arquivada || it.id in pecasDoEditado) }

    /** As peças do look montado agora, só as que ainda existem. */
    fun montadas(pecas: List<Peca>): List<Peca> =
        visiveis.mapNotNull { f -> escolhas[f]?.let { id -> daFileira(f, pecas).firstOrNull { it.id == id } } }

    fun escolher(f: Fileira, id: Long?) { escolhas = escolhas + (f to id) }

    fun alternarTrava(f: Fileira) { travadas = if (f in travadas) travadas - f else travadas + f }

    fun alternarFileira(f: Fileira) {
        if (f in visiveis) {
            visiveis = visiveis - f
            travadas = travadas - f
            escolhas = escolhas - f
        } else {
            visiveis = Fileira.entries.filter { it in visiveis || it == f }
        }
        if (lembrarFileiras) prefs.edit().putString("fileiras", visiveis.joinToString(",") { it.name }).apply()
    }

    // ---- Salvar e editar ----

    fun editar(look: LookComPecas, pecas: List<Peca>) {
        editando = look.look
        porNasFileiras(look.pecaIds, pecas)
    }

    /** Põe estas peças nas fileiras (liga as fileiras que faltarem). */
    fun porNasFileiras(ids: Set<Long>, pecas: List<Peca>) {
        comecou = true
        val doLook = pecas.filter { it.id in ids }.sortedBy { Fileira.da(it.categoria).ordinal }
        val umaPorFileira = doLook.distinctBy { Fileira.da(it.categoria) }
        pecasDoEditado = ids
        sobras = (doLook - umaPorFileira.toSet()).map { it.id }.toSet()
        travadas = emptySet()
        escolhas = umaPorFileira.associate { Fileira.da(it.categoria) to it.id }
        visiveis = Fileira.entries.filter { it in visiveis || it in escolhas }
        pedido++
        subAba = 0
    }

    fun pararDeEditar() {
        editando = null
        pecasDoEditado = emptySet()
        sobras = emptySet()
    }

    /** Ids do look montado, do jeito que vão ser salvos. */
    fun idsParaSalvar(pecas: List<Peca>): Set<Long> {
        val existentes = pecas.map { it.id }.toSet()
        return montadas(pecas).map { it.id }.toSet() + sobras.filter { it in existentes }
    }

    fun salvar(nome: String, pecas: List<Peca>, comoNovo: Boolean, aoTerminar: () -> Unit) {
        val base = editando?.takeIf { !comoNovo }
        val ids = idsParaSalvar(pecas)
        viewModelScope.launch {
            dao.salvar(base?.copy(nome = nome) ?: Look(nome = nome), ids)
            pararDeEditar()
            aoTerminar()
        }
    }

    // ---- Testar a sorte ----

    var filtro by mutableStateOf(FiltroSorte())
        private set
    var sorteadas by mutableStateOf<Map<Fileira, Long?>>(emptyMap())
        private set
    var travadasSorte by mutableStateOf<Set<Fileira>>(emptySet())
        private set
    /** Número do sorteio (dispara a animação). */
    var rodada by mutableIntStateOf(0)
        private set
    /** Fileiras que ficaram vazias porque nenhuma peça serve. */
    var semOpcao by mutableStateOf<List<Fileira>>(emptyList())
        private set

    /** Começa um sorteio novo a partir do que está travado na tela Montar. */
    fun abrirSorte(pecas: List<Peca>) {
        travadasSorte = travadas
        sorteadas = escolhas
        // Filtro por cor ou tag que foi apagada não serve mais (e nem apareceria na tela para desmarcar).
        val ativas = pecas.filter { !it.arquivada }
        if (ativas.none { p -> coresDaPeca(p).any { it.nome in filtro.cores } }) filtro = filtro.copy(cores = emptySet())
        if (ativas.none { p -> tagsDaPeca(p).any { it in filtro.tags } }) filtro = filtro.copy(tags = emptySet())
        sortear(pecas)
    }

    fun mudarFiltro(novo: FiltroSorte) { filtro = novo }

    fun alternarTravaSorte(f: Fileira) { travadasSorte = if (f in travadasSorte) travadasSorte - f else travadasSorte + f }

    fun sortear(pecas: List<Peca>) {
        // Peça no cesto, no conserto ou arquivada não entra no sorteio.
        val servem = pecas.filter { !it.arquivada && it.status == StatusPeca.NORMAL && filtro.aceita(it) }
            .groupBy({ Fileira.da(it.categoria) }, { it.id })
        val resultado = sortearLook(visiveis, servem, travadasSorte.associateWith { sorteadas[it] }, sorteadas)
        sorteadas = resultado
        val temVestido = resultado[Fileira.VESTIDOS] != null
        semOpcao = visiveis.filter {
            it !in travadasSorte && servem[it].isNullOrEmpty() && !(temVestido && it in listOf(Fileira.CIMA, Fileira.BAIXO))
        }
        rodada++
    }

    /** As peças sorteadas que ainda existem. */
    fun idsSorteados(pecas: List<Peca>): Set<Long> {
        val existentes = pecas.map { it.id }.toSet()
        return sorteadas.values.filterNotNull().filter { it in existentes }.toSet()
    }

    /** O look sorteado vai para as fileiras. */
    fun aceitarSorte() {
        escolhas = sorteadas
        travadas = travadasSorte
        pedido++
        subAba = 0
    }
}

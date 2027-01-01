@file:OptIn(ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.DE_TUDO
import com.caudadegato.nadapravestir.dados.Fileira
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.TipoOpcao
import com.caudadegato.nadapravestir.dados.agruparFamilias
import java.time.LocalDate

/** "Testar a sorte": as peças caem no lugar; tocar numa peça trava ela para o próximo sorteio. */
@Composable
fun TelaSorte(vm: MontarViewModel, pecas: List<Peca>, hoje: LocalDate, aoVestir: (dia: LocalDate, pecas: Set<Long>) -> Unit, aoVoltar: () -> Unit) {
    var perguntarDia by remember { mutableStateOf(false) }
    val doLook = vm.sorteadas.values.filterNotNull().mapNotNull { id -> pecas.firstOrNull { it.id == id } }
        .sortedBy { Fileira.da(it.categoria).ordinal }
    val travadas = vm.travadasSorte.mapNotNull { vm.sorteadas[it] }.toSet()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Testar a sorte", style = MaterialTheme.typography.titleLarge)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
                    .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                DesenhoLook(doLook, Modifier.fillMaxWidth(0.88f), ladoMax = 720, queda = vm.rodada, travadas = travadas) {
                    vm.alternarTravaSorte(Fileira.da(it.categoria))
                }
                if (doLook.isEmpty()) {
                    Text("Nada pra vestir mesmo, hein?\nNenhuma peça serve pra esse sorteio.",
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
            if (doLook.isNotEmpty()) {
                Text("Gostou de uma peça? Toque nela pra travar e sorteie só o resto.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.semOpcao.isNotEmpty()) {
                Text("Sem opção em: " + vm.semOpcao.joinToString(", ") { it.nome.lowercase() } + ".",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Filtros(vm, pecas)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotaoRetalho("🍀 De novo", Modifier.weight(1f), cor = Cores.Lilas) { vm.sortear(pecas) }
            BotaoRetalho("Vou Assim Mesmo!", Modifier.weight(1.35f), cor = Cores.Coral, habilitado = doLook.isNotEmpty(),
                forma = CutCornerShape(topEnd = 14.dp, bottomStart = 4.dp, topStart = 4.dp, bottomEnd = 4.dp)) {
                perguntarDia = true
            }
        }
    }
    if (perguntarDia) {
        DialogoQuando(hoje, "Vou Assim Mesmo! 😒", aoFechar = { perguntarDia = false },
            aoFileiras = { perguntarDia = false; vm.aceitarSorte(); aoVoltar() },
        ) { perguntarDia = false; aoVestir(it, vm.idsSorteados(pecas)) }
    }
}

/** Uma opção de cor no filtro: a família inteira (todos os tons dela). */
private class OpcaoCor(val nome: String, val hex: String, val tons: Set<String>)

@Composable
private fun Filtros(vm: MontarViewModel, pecas: List<Peca>) {
    val dao = (LocalContext.current.applicationContext as NadaPraVestirApp).banco.pecas()
    val linhas by remember { dao.opcoes(TipoOpcao.COR) }.collectAsState(initial = emptyList())
    // Só aparecem cores e tags que alguma peça usa.
    val ativas = pecas.filter { !it.arquivada }
    val usadas = ativas.flatMap { coresDaPeca(it) }.distinctBy { it.nome }
    val familias = agruparFamilias(linhas).map { f -> OpcaoCor(f.first().nome, f.first().hex, f.map { it.nome }.toSet()) }
    val conhecidas = familias.flatMap { it.tons }.toSet()
    val cores = familias.filter { f -> usadas.any { it.nome in f.tons } } +
        usadas.filter { it.nome !in conhecidas && it.nome != DE_TUDO.nome }.map { OpcaoCor(it.nome, it.hex, setOf(it.nome)) } +
        usadas.filter { it.nome == DE_TUDO.nome }.map { OpcaoCor(it.nome, it.hex, setOf(it.nome)) }
    val tags = ativas.flatMap(::tagsDaPeca).distinct().sortedWith(ordemAlfabetica)
    val filtro = vm.filtro

    val resumo = if (filtro.vazio) "Qualquer cor e qualquer tag" else
        (cores.filter { c -> c.tons.any { it in filtro.cores } }.map { it.nome } + filtro.tags).joinToString(" · ")
    SecaoDobravel("Filtros do sorteio", resumo) {
        if (cores.isEmpty() && tags.isEmpty()) {
            Text("Suas peças ainda não têm cores nem tags.", style = MaterialTheme.typography.bodyMedium)
        }
        if (cores.isNotEmpty()) {
            Text("Só estas cores", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cores.forEach { c ->
                    val marcada = c.tons.any { it in filtro.cores }
                    Chip(c.nome, marcada, { Bolinha(c.hex) }) {
                        vm.mudarFiltro(filtro.copy(cores = if (marcada) filtro.cores - c.tons else filtro.cores + c.tons))
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            Text("Só estas tags", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { t ->
                    val marcada = t in filtro.tags
                    Chip(t, marcada) { vm.mudarFiltro(filtro.copy(tags = if (marcada) filtro.tags - t else filtro.tags + t)) }
                }
            }
        }
        if (!filtro.vazio) TextButton({ vm.mudarFiltro(FiltroSorte()) }) { Text("Limpar filtros") }
    }
}

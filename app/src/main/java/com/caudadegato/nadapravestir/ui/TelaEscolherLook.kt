package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import java.time.LocalDate

/** Escolhe o look de um dia: um já salvo ou montado na hora. [trocando] = look do dia que vai ser substituído. */
@Composable
fun TelaEscolherLook(
    montar: MontarViewModel,
    vm: CalendarioViewModel,
    dia: LocalDate,
    hoje: LocalDate,
    trocando: RegistroComPecas?,
    pecas: List<Peca>,
    looks: List<LookComPecas>,
    aoAbrirPeca: (Long) -> Unit,
    aoVoltar: () -> Unit,
) {
    var naHora by rememberSaveable { mutableStateOf(looks.isEmpty()) }
    var escolherFileiras by remember { mutableStateOf(false) }
    var gravando by remember { mutableStateOf(false) }
    LaunchedEffect(pecas, trocando?.registro?.id) {
        montar.lembrarFileiras = false
        if (trocando != null) montar.comecarCom(trocando.pecaIds, pecas) else montar.comecar(pecas)
    }
    fun usar(ids: Set<Long>, look: LookComPecas?) {
        if (gravando || ids.isEmpty()) return // dois toques seguidos não põem o look duas vezes
        gravando = true
        if (trocando != null) vm.trocar(trocando.registro, hoje, ids, look, looks, aoVoltar)
        else vm.porNoDia(dia, hoje, ids, look, looks, aoVoltar)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
            Box(Modifier.weight(1f))
            if (naHora) TextButton({ escolherFileiras = true }) { Text("⚙️ Fileiras") }
        }
        Text(when {
            trocando != null -> "Trocar o look de ${dia.diaEMes()}"
            dia > hoje -> "Planejar ${dia.diaEMes()}"
            else -> "O que você vestiu em ${dia.diaEMes()}?"
        }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (looks.isEmpty()) "Meus looks" else "Meus looks (${looks.size})", !naHora) { naHora = false }
            Chip("Montar na hora", naHora) { naHora = true }
        }
        when {
            !naHora -> MeusLooks(pecas, looks, { id -> looks.firstOrNull { it.look.id == id }?.let { usar(it.pecaIds, it) } }, Modifier.weight(1f))
            pecas.none { !it.arquivada } -> TelaVazia("👗", "Sem peça não tem look", "Adicione umas roupas na aba Guarda-roupa e volte aqui.", Modifier.weight(1f))
            else -> {
                FileirasParaMontar(montar, pecas, aoAbrirPeca, Modifier.weight(1f))
                BotaoRetalho(if (dia > hoje) "Planejar esse look" else "Foi esse!",
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                    cor = Cores.Coral, habilitado = !gravando && montar.montadas(pecas).isNotEmpty()) { usar(montar.idsParaSalvar(pecas), null) }
            }
        }
    }
    if (escolherFileiras) DialogoFileiras(montar, pecas) { escolherFileiras = false }
}

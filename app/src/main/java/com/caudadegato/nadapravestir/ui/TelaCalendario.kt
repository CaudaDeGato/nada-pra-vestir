package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.inicioDaSemana
import com.caudadegato.nadapravestir.dados.semanasDoMes
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// As páginas vão de 2000 a 2099.
private val PRIMEIRO_MES = LocalDate.of(2000, 1, 1)
private val PRIMEIRA_SEMANA = LocalDate.of(2000, 1, 2)
private const val MESES = 1200
private const val SEMANAS = 5217
private val NOMES_DOS_DIAS = listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb")

private fun paginaDoMes(d: LocalDate) = ChronoUnit.MONTHS.between(PRIMEIRO_MES, d.withDayOfMonth(1)).toInt().coerceIn(0, MESES - 1)
private fun paginaDaSemana(d: LocalDate) = ChronoUnit.WEEKS.between(PRIMEIRA_SEMANA, inicioDaSemana(d)).toInt().coerceIn(0, SEMANAS - 1)

/** O que tem em cada dia, já separado por data. */
private class Dias(registros: List<RegistroComPecas>, selfies: List<Selfie>) {
    private val porDia = registros.groupBy { it.registro.dia }
    private val selfiesPorDia = selfies.groupBy { it.dia }
    fun looks(d: LocalDate) = porDia[d.toString()].orEmpty()
    fun selfies(d: LocalDate) = selfiesPorDia[d.toString()].orEmpty()
}

/** Aba Calendário: o que foi vestido e o que está planejado, por mês ou por semana. */
@Composable
fun TelaCalendario(
    vm: CalendarioViewModel,
    hoje: LocalDate,
    registros: List<RegistroComPecas>,
    selfies: List<Selfie>,
    pecas: List<Peca>,
    aoAbrirDia: (LocalDate) -> Unit,
    aoEscolherLook: (LocalDate) -> Unit,
    aoAbrirConfiguracoes: () -> Unit,
) {
    val dias = remember(registros, selfies) { Dias(registros, selfies) }
    val pendentes = registros.filter { it.registro.pendente(hoje) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Calendário", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(aoAbrirConfiguracoes) { Text("🔔 Lembrete") }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Mês", !vm.semana) { vm.mudarVisao(false, hoje) }
            Chip("Semana", vm.semana) { vm.mudarVisao(true, hoje) }
        }
        if (pendentes.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp))
                    .background(Cores.Coral.copy(alpha = 0.22f)).clickable { aoAbrirDia(pendentes.first().registro.data) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("❓ " + if (pendentes.size == 1) "1 look planejado quer saber: usou?" else "${pendentes.size} looks planejados querem saber: usou?",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Responder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (vm.semana) {
            val estado = rememberPagerState(paginaDaSemana(vm.ancora)) { SEMANAS }
            val inicio = PRIMEIRA_SEMANA.plusWeeks(estado.currentPage.toLong())
            LaunchedEffect(estado) {
                snapshotFlow { estado.settledPage }.collect { p ->
                    if (paginaDaSemana(vm.ancora) != p) vm.ancora = PRIMEIRA_SEMANA.plusWeeks(p.toLong())
                }
            }
            val fim = inicio.plusDays(6)
            Navegacao(estado, if (inicio.month == fim.month) "${inicio.dayOfMonth} a ${fim.diaEMes()}" else "${inicio.diaEMes()} a ${fim.diaEMes()}",
                hoje, inicio, ::paginaDaSemana)
            HorizontalPager(estado, Modifier.weight(1f).fillMaxWidth()) { p ->
                Semana(PRIMEIRA_SEMANA.plusWeeks(p.toLong()), hoje, dias, pecas, aoAbrirDia, aoEscolherLook)
            }
        } else {
            val estado = rememberPagerState(paginaDoMes(vm.ancora)) { MESES }
            val mes = PRIMEIRO_MES.plusMonths(estado.currentPage.toLong())
            LaunchedEffect(estado) {
                snapshotFlow { estado.settledPage }.collect { p ->
                    if (paginaDoMes(vm.ancora) != p) vm.ancora = PRIMEIRO_MES.plusMonths(p.toLong())
                }
            }
            Navegacao(estado, mes.mesEAno(), hoje, mes, ::paginaDoMes)
            HorizontalPager(estado, Modifier.weight(1f).fillMaxWidth()) { p ->
                Mes(PRIMEIRO_MES.plusMonths(p.toLong()), hoje, dias, pecas, aoAbrirDia)
            }
            Legenda()
        }
    }
}

/** ‹ Janeiro de 2027 ›; tocar no nome escolhe uma data. */
@Composable
private fun Navegacao(estado: PagerState, titulo: String, hoje: LocalDate, atual: LocalDate, pagina: (LocalDate) -> Int) {
    val escopo = rememberCoroutineScope()
    var escolher by remember { mutableStateOf(false) }
    fun ir(p: Int) { escopo.launch { estado.animateScrollToPage(p.coerceIn(0, estado.pageCount - 1)) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ ir(estado.currentPage - 1) }, Modifier.semantics { contentDescription = "Anterior" }) {
            Text("‹", style = MaterialTheme.typography.headlineSmall)
        }
        Text(titulo, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { escolher = true }.padding(vertical = 8.dp))
        if (estado.currentPage != pagina(hoje)) TextButton({ ir(pagina(hoje)) }) { Text("Ir pra hoje") }
        TextButton({ ir(estado.currentPage + 1) }, Modifier.semantics { contentDescription = "Próximo" }) {
            Text("›", style = MaterialTheme.typography.headlineSmall)
        }
    }
    if (escolher) {
        DialogoData(if (estado.currentPage == pagina(hoje)) hoje else atual, { escolher = false }) { escolher = false; ir(pagina(it)) }
    }
}

@Composable
private fun Mes(mes: LocalDate, hoje: LocalDate, dias: Dias, pecas: List<Peca>, aoAbrirDia: (LocalDate) -> Unit) {
    val semanas = remember(mes) { semanasDoMes(mes) }
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row {
            NOMES_DOS_DIAS.forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // As semanas dividem a altura da tela; em tela baixa (celular deitado) ficam num mínimo e rolam.
            val altura = maxOf(maxHeight / semanas.size, 72.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                semanas.forEach { semana ->
                    Row(Modifier.height(altura)) {
                        semana.forEach { d ->
                            CasaDoDia(d, d.month == mes.month, hoje, dias, pecas, Modifier.weight(1f).fillMaxHeight()) { aoAbrirDia(d) }
                        }
                    }
                }
            }
        }
    }
}

/** Aparência de um look no calendário: usado (retalho costurado), planejado (só o alinhavo) ou esperando resposta. */
@Composable
private fun Modifier.retalhoDoDia(r: RegistroComPecas?, hoje: LocalDate): Modifier {
    val cor = when {
        r == null -> return background(Cores.CremeClaro.copy(alpha = 0.55f))
        r.registro.usado -> Cores.VerdeAgua
        r.registro.pendente(hoje) -> Cores.Coral
        else -> Cores.Mostarda
    }
    return if (r.registro.usado) background(Cores.CremeClaro).background(cor.copy(alpha = 0.22f)).border(1.5.dp, cor, RoundedCornerShape(10.dp))
    else background(Cores.CremeClaro).background(cor.copy(alpha = 0.14f)).pesponto(cor, raio = 10.dp, recuo = 2.dp)
}

@Composable
private fun CasaDoDia(d: LocalDate, doMes: Boolean, hoje: LocalDate, dias: Dias, pecas: List<Peca>, modifier: Modifier, aoTocar: () -> Unit) {
    val looks = dias.looks(d)
    val selfies = dias.selfies(d)
    val principal = looks.firstOrNull { it.registro.usado } ?: looks.firstOrNull()
    val descricao = d.comprido() + when {
        principal == null -> ", vazio"
        principal.registro.usado -> ", usado"
        principal.registro.pendente(hoje) -> ", usou?"
        else -> ", planejado"
    } + if (looks.size > 1) ", ${looks.size} looks" else ""
    Box(
        modifier.padding(2.dp).alpha(if (doMes) 1f else 0.4f).clip(RoundedCornerShape(10.dp)).retalhoDoDia(principal, hoje)
            .clickable(onClick = aoTocar).semantics { contentDescription = descricao },
    ) {
        Column(Modifier.fillMaxSize().padding(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(if (d == hoje) Cores.Coral else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = if (d == hoje) Color.White else Cores.Tinta)
                }
                Box(Modifier.weight(1f))
                if (looks.any { it.registro.pendente(hoje) }) Text("❓", style = MaterialTheme.typography.labelSmall)
                else if (looks.size > 1) Text("+${looks.size - 1}", style = MaterialTheme.typography.labelSmall)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (principal != null) DesenhoLook(principal.pecas(pecas), ladoMax = 160, folga = 1.dp)
                else selfies.firstOrNull()?.let { MiniaturaSelfie(it, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp))) }
                if (principal != null && selfies.isNotEmpty()) {
                    Text("🤳", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }
}

@Composable
private fun Legenda() {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        listOf("usado" to Cores.VerdeAgua, "planejado" to Cores.Mostarda, "usou?" to Cores.Coral).forEach { (nome, cor) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(cor))
                Text(nome, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Semana(inicio: LocalDate, hoje: LocalDate, dias: Dias, pecas: List<Peca>, aoAbrirDia: (LocalDate) -> Unit, aoEscolherLook: (LocalDate) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(7) { i ->
            val d = inicio.plusDays(i.toLong())
            val looks = dias.looks(d)
            val selfies = dias.selfies(d)
            val forma = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().clip(forma).background(Cores.CremeClaro)
                    .pesponto(if (d == hoje) Cores.Coral else Cores.Tinta.copy(alpha = 0.25f), raio = 16.dp, recuo = 3.dp, espessura = if (d == hoje) 2.dp else 1.dp)
                    .clickable { aoAbrirDia(d) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(NOMES_DOS_DIAS[i], style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = if (d == hoje) Cores.Coral else Cores.Tinta)
                }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    looks.forEach { r ->
                        Column(Modifier.width(84.dp).clickable { aoAbrirDia(d) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(84.dp, 108.dp).clip(RoundedCornerShape(10.dp)).retalhoDoDia(r, hoje).padding(4.dp), contentAlignment = Alignment.Center) {
                                DesenhoLook(r.pecas(pecas), ladoMax = 160, folga = 2.dp)
                            }
                            Text(textoDaSituacao(r, hoje), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    selfies.forEach { s ->
                        MiniaturaSelfie(s, Modifier.size(81.dp, 108.dp).clip(RoundedCornerShape(10.dp)))
                    }
                    if (looks.isEmpty() && selfies.isEmpty()) {
                        Text(if (d > hoje) "Nada planejado" else "Nada registrado", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 10.dp))
                    }
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Cores.Mostarda).clickable { aoEscolherLook(d) }
                        .semantics { contentDescription = "Pôr look em ${d.comprido()}" },
                    contentAlignment = Alignment.Center,
                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

fun textoDaSituacao(r: RegistroComPecas, hoje: LocalDate) = when {
    r.registro.usado -> "Usado"
    r.registro.pendente(hoje) -> "Usou?"
    else -> "Planejado"
}

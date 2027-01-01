@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.Usos
import com.caudadegato.nadapravestir.imagem.Selfies
import com.caudadegato.nadapravestir.lembrete.Lembrete
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BR = Locale("pt", "BR")
private fun formato(f: String) = DateTimeFormatter.ofPattern(f, BR)
private val CURTO = formato("dd/MM/yyyy")
private val COMPRIDO = formato("d 'de' MMMM 'de' yyyy")
private val MES_E_ANO = formato("MMMM 'de' yyyy")
private val DIA_E_MES = formato("d 'de' MMMM")
private val DIA_DA_SEMANA = formato("EEEE")

fun LocalDate.curto(): String = format(CURTO)
fun LocalDate.comprido(): String = format(COMPRIDO)
fun LocalDate.mesEAno(): String = format(MES_E_ANO).replaceFirstChar { it.titlecase(BR) }
fun LocalDate.diaEMes(): String = format(DIA_E_MES)
fun LocalDate.diaDaSemana(): String = format(DIA_DA_SEMANA).replaceFirstChar { it.titlecase(BR) }

/** O dia de hoje; se o app ficou aberto de um dia para o outro, atualiza quando ele volta para a tela. */
@Composable
fun lembrarHoje(): LocalDate {
    var hoje by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        hoje = LocalDate.now()
        onPauseOrDispose { }
    }
    return hoje
}

/** Calendário para escolher um dia. */
@Composable
fun DialogoData(inicial: LocalDate, aoFechar: () -> Unit, aoEscolher: (LocalDate) -> Unit) {
    // O DatePicker trabalha com meia-noite UTC.
    val estado = rememberDatePickerState(initialSelectedDateMillis = inicial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = aoFechar,
        confirmButton = {
            TextButton({
                estado.selectedDateMillis?.let { aoEscolher(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: aoFechar()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(aoFechar) { Text("Cancelar") } },
    ) { DatePicker(estado) }
}

/** Pergunta em que dia o look vai: hoje, outro dia ou (no sorteio) só levar às fileiras. */
@Composable
fun DialogoQuando(hoje: LocalDate, titulo: String, aoFechar: () -> Unit, aoFileiras: (() -> Unit)? = null, aoEscolher: (LocalDate) -> Unit) {
    var escolherDia by remember { mutableStateOf(false) }
    if (escolherDia) {
        DialogoData(hoje.plusDays(1), { escolherDia = false }, aoEscolher)
        return
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pra qual dia?", style = MaterialTheme.typography.bodyLarge)
                BotaoRetalho("Hoje", Modifier.fillMaxWidth(), cor = Cores.Coral) { aoEscolher(hoje) }
                BotaoRetalho("Outro dia", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua, forma = RoundedCornerShape(4.dp)) { escolherDia = true }
                if (aoFileiras != null) {
                    BotaoRetalho("Só levar às fileiras", Modifier.fillMaxWidth(), cor = Cores.Lilas, onClick = aoFileiras)
                }
                Text("Hoje ou dia que já passou conta como usado. Dia que ainda vem fica planejado.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(aoFechar) { Text("Cancelar") } },
    )
}

/** "Usou 3 vezes · última em 01/01/2027"; tocar abre o último dia. */
@Composable
fun LinhaDeUsos(usos: Usos, nenhum: String, aoAbrirDia: (LocalDate) -> Unit, preco: Double? = null) {
    val ultima = usos.ultima
    val texto = if (ultima == null) nenhum else listOfNotNull(
        if (usos.vezes == 1) "Usou 1 vez" else "Usou ${usos.vezes} vezes",
        "última em ${ultima.curto()}",
        preco?.let { "R$ " + String.format(BR, "%.2f", it / usos.vezes) + " por uso" },
    ).joinToString("  ·  ")
    Text("📅 $texto", style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Cores.Mostarda.copy(alpha = if (ultima == null) 0.15f else 0.35f))
            .then(if (ultima != null) Modifier.clickable { aoAbrirDia(ultima) } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp))
}

// ---- Selfies ----

@Composable
fun MiniaturaSelfie(s: Selfie, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val chave = "selfie-${s.nomeArquivo}"
    val imagem by produceState(CacheImagens.cache.get(chave), chave) {
        if (value == null) value = Selfies.abrirMiniatura(contexto, s)?.asImageBitmap()?.also { CacheImagens.cache.put(chave, it) }
    }
    val bmp = imagem
    if (bmp != null) Image(bmp, "Selfie de ${LocalDate.parse(s.dia).comprido()}", modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Cores.Tinta.copy(alpha = 0.08f)))
}

/** Selfies lado a lado; tocar abre em tela cheia. */
@Composable
fun FaixaDeSelfies(selfies: List<Selfie>, aoApagar: ((Selfie) -> Unit)? = null) {
    if (selfies.isEmpty()) return
    var aberta by remember { mutableStateOf<Selfie?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        selfies.forEach { s ->
            MiniaturaSelfie(s, Modifier.size(84.dp, 112.dp).clip(RoundedCornerShape(12.dp)).clickable { aberta = s })
        }
    }
    aberta?.let { s ->
        SelfieInteira(s, aoFechar = { aberta = null }, aoApagar = aoApagar?.let { apagar -> { aberta = null; apagar(s) } })
    }
}

@Composable
private fun SelfieInteira(s: Selfie, aoFechar: () -> Unit, aoApagar: (() -> Unit)?) {
    val contexto = LocalContext.current
    var confirmar by remember { mutableStateOf(false) }
    val imagem by produceState<ImageBitmap?>(null, s.id) { value = Selfies.abrir(contexto, s, 2400)?.asImageBitmap() }
    Dialog(aoFechar, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14101C)).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(aoFechar) { Text("✕ Fechar", color = Color.White) }
                Text(LocalDate.parse(s.dia).curto(), color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (aoApagar != null) TextButton({ confirmar = true }) { Text("🗑️ Apagar", color = Color.White) }
            }
            imagem?.let { Image(it, "Selfie", Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit) }
        }
        if (confirmar && aoApagar != null) {
            AlertDialog(
                onDismissRequest = { confirmar = false },
                title = { Text("Apagar essa selfie?") },
                text = { Text("Não dá para desfazer.") },
                confirmButton = { TextButton({ confirmar = false; aoApagar() }) { Text("Apagar") } },
                dismissButton = { TextButton({ confirmar = false }) { Text("Cancelar") } },
            )
        }
    }
}

// ---- Configurações ----

/** Parte do Calendário na tela de Configurações: visão ao abrir e lembrete diário. */
@Composable
fun CartaoCalendario() {
    val contexto = LocalContext.current
    var visao by remember { mutableStateOf(VisaoInicial.escolhida(contexto)) }
    var ligado by remember { mutableStateOf(Lembrete.ligado(contexto)) }
    var minutos by remember { mutableIntStateOf(Lembrete.minutos(contexto)) }
    var permitido by remember { mutableStateOf(Lembrete.temPermissao(contexto)) }
    var escolherHora by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        permitido = Lembrete.temPermissao(contexto) // pode ter mudado nos ajustes do celular
        onPauseOrDispose { }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitido = Lembrete.temPermissao(contexto)
    }
    val hora = "%02d:%02d".format(minutos / 60, minutos % 60)

    Cartao("📅 Calendário") {
        Text("Ao abrir, mostrar", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VisaoInicial.entries.forEach { v ->
                Chip(v.nome, v == visao) { visao = v; VisaoInicial.escolher(contexto, v) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lembrete diário", style = MaterialTheme.typography.titleSmall)
                Text("Pergunta o que você vestiu, só se ainda faltar registrar.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(ligado, {
                ligado = it
                Lembrete.configurar(contexto, it, minutos)
                if (it && !permitido && Build.VERSION.SDK_INT >= 33) pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        if (ligado) {
            Chip("⏰ Às $hora", false) { escolherHora = true }
            if (!permitido) {
                Text("O Android está bloqueando as notificações do app, então o lembrete não vai aparecer.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Cores.Mostarda.copy(alpha = 0.35f)).padding(12.dp))
                BotaoRetalho("Permitir notificações", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua) {
                    contexto.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName))
                }
            }
        }
    }

    if (escolherHora) {
        val estado = rememberTimePickerState(minutos / 60, minutos % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { escolherHora = false },
            title = { Text("Lembrar a que horas?") },
            text = { Box(Modifier.verticalScroll(rememberScrollState())) { TimePicker(estado) } },
            confirmButton = {
                TextButton({
                    minutos = estado.hour * 60 + estado.minute
                    Lembrete.configurar(contexto, ligado, minutos)
                    escolherHora = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ escolherHora = false }) { Text("Cancelar") } },
        )
    }
}

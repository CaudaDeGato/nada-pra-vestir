package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.TipoImagem
import com.caudadegato.nadapravestir.dados.usos
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Página de um look salvo. */
@Composable
fun TelaLook(
    look: LookComPecas?,
    pecas: List<Peca>,
    registros: List<RegistroComPecas>,
    selfies: List<Selfie>,
    hoje: LocalDate,
    aoVestir: (LocalDate, LookComPecas) -> Unit,
    aoAbrirDia: (LocalDate) -> Unit,
    aoEditar: (LookComPecas) -> Unit,
    aoAbrirPeca: (Long) -> Unit,
    aoVoltar: () -> Unit,
) {
    val dao = (LocalContext.current.applicationContext as NadaPraVestirApp).banco.looks()
    val escopo = rememberCoroutineScope()
    var confirmarApagar by remember { mutableStateOf(false) }
    var perguntarDia by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
            Box(Modifier.weight(1f))
            TextButton({ confirmarApagar = true }) { Text("🗑️ Apagar") }
        }
        if (look == null) return@Column
        val doLook = look.pecas(pecas)
        Text(look.look.nome, style = MaterialTheme.typography.titleLarge)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
                .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp).padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            DesenhoLook(doLook, Modifier.fillMaxWidth(0.88f), ladoMax = 720) { aoAbrirPeca(it.id) }
            if (doLook.isEmpty()) Text("As peças desse look foram apagadas.", style = MaterialTheme.typography.bodyLarge)
        }
        val doCalendario = registros.filter { it.registro.lookId == look.look.id }
        LinhaDeUsos(doCalendario.usos { true }, "Ainda não usou esse look", aoAbrirDia)
        val idsDoCalendario = doCalendario.map { it.registro.id }.toSet()
        FaixaDeSelfies(selfies.filter { it.registroId in idsDoCalendario })
        BotaoRetalho("📅 Vestir", Modifier.fillMaxWidth(), cor = Cores.Coral, habilitado = doLook.isNotEmpty()) { perguntarDia = true }
        BotaoRetalho("Editar nas fileiras", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua) { aoEditar(look) }
        doLook.forEach { p ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Cores.CremeClaro)
                    .clickable { aoAbrirPeca(p.id) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FotoPeca(p.id, TipoImagem.RECORTE, 360, Modifier.size(52.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.nome, style = MaterialTheme.typography.titleSmall)
                    Text(p.categoria, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                seloDaPeca(p)?.let { Text(it) }
            }
        }
    }

    if (perguntarDia && look != null) {
        DialogoQuando(hoje, "Vestir \"${look.look.nome}\"", aoFechar = { perguntarDia = false }) { perguntarDia = false; aoVestir(it, look) }
    }
    if (confirmarApagar && look != null) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar \"${look.look.nome}\"?") },
            text = { Text("O look some, mas as peças continuam no guarda-roupa e os dias em que você usou continuam no calendário.") },
            confirmButton = {
                TextButton({ confirmarApagar = false; escopo.launch { dao.apagar(look.look); aoVoltar() } }) { Text("Apagar") }
            },
            dismissButton = { TextButton({ confirmarApagar = false }) { Text("Cancelar") } },
        )
    }
}

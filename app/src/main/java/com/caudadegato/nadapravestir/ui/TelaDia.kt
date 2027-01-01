@file:OptIn(ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.Selfie
import com.caudadegato.nadapravestir.dados.Situacao
import java.io.File
import java.time.LocalDate

/** Um dia do calendário: os looks (usados ou planejados) e as selfies. */
@Composable
fun TelaDia(
    vm: CalendarioViewModel,
    diaInicial: LocalDate,
    hoje: LocalDate,
    registros: List<RegistroComPecas>,
    selfies: List<Selfie>,
    pecas: List<Peca>,
    looks: List<LookComPecas>,
    /** registro = qual trocar, ou null para pôr mais um no dia */
    aoEscolherLook: (dia: LocalDate, registro: Long?) -> Unit,
    aoAbrirPeca: (Long) -> Unit,
    aoAbrirLook: (Long) -> Unit,
    aoVoltar: () -> Unit,
) {
    val contexto = LocalContext.current
    var diaTexto by rememberSaveable { mutableStateOf(diaInicial.toString()) }
    val dia = LocalDate.parse(diaTexto)
    fun irPara(d: LocalDate) { diaTexto = d.toString(); vm.ancora = d }
    val doDia = registros.filter { it.registro.dia == diaTexto }
    val selfiesDoDia = selfies.filter { it.dia == diaTexto }
    val soltas = selfiesDoDia.filter { s -> doDia.none { it.registro.id == s.registroId } }

    // Selfie. Tudo "saveable": o Android pode fechar o app enquanto a câmera está aberta, e a foto não pode se perder.
    var arquivoDaCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var donoDaSelfie by rememberSaveable { mutableLongStateOf(0L) }
    var diaDaSelfie by rememberSaveable { mutableStateOf("") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val arq = arquivoDaCamera?.let(::File)
        arquivoDaCamera = null
        if (ok && arq != null) vm.guardarSelfies(listOf(Uri.fromFile(arq)), LocalDate.parse(diaDaSelfie), donoDaSelfie.takeIf { it != 0L }, arq)
        else arq?.delete()
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) vm.guardarSelfies(uris, LocalDate.parse(diaDaSelfie), donoDaSelfie.takeIf { it != 0L })
    }
    fun tirarSelfie(registro: Long?) {
        val arq = File(File(contexto.cacheDir, "fotos").apply { mkdirs() }, "selfie-${System.currentTimeMillis()}.jpg")
        arquivoDaCamera = arq.path; donoDaSelfie = registro ?: 0L; diaDaSelfie = diaTexto
        runCatching { camera.launch(FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arq)) }
            .onFailure { Toast.makeText(contexto, "Não achei um app de câmera", Toast.LENGTH_SHORT).show() }
    }
    fun selfieDaGaleria(registro: Long?) {
        donoDaSelfie = registro ?: 0L; diaDaSelfie = diaTexto
        galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    var mudandoDeDia by remember { mutableStateOf<RegistroComPecas?>(null) }
    var salvandoLook by remember { mutableStateOf<RegistroComPecas?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
            Box(Modifier.weight(1f))
            TextButton({ irPara(dia.minusDays(1)) }, Modifier.semantics { contentDescription = "Dia anterior" }) {
                Text("‹", style = MaterialTheme.typography.headlineSmall)
            }
            TextButton({ irPara(dia.plusDays(1)) }, Modifier.semantics { contentDescription = "Próximo dia" }) {
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(dia.diaDaSemana() + when (dia) { hoje -> ", hoje"; hoje.plusDays(1) -> ", amanhã"; hoje.minusDays(1) -> ", ontem"; else -> "" },
                    style = MaterialTheme.typography.titleLarge)
                Text(dia.comprido(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (doDia.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
                        .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("🪡", style = MaterialTheme.typography.displaySmall)
                    Text(if (dia > hoje) "Nada planejado. Vai deixar pra última hora de novo?" else "Nada registrado. Saiu pelado, foi?",
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
            doDia.forEach { r ->
                key(r.registro.id) {
                    CartaoDoRegistro(
                        r, hoje, pecas, selfiesDoDia.filter { it.registroId == r.registro.id },
                        aoVesti = { vm.mudarSituacao(r.registro, Situacao.USADO) },
                        aoDesfazer = { vm.mudarSituacao(r.registro, Situacao.PLANEJADO) },
                        aoTrocar = { aoEscolherLook(dia, r.registro.id) },
                        aoTirar = { vm.tirar(r.registro) },
                        aoMudarDeDia = { mudandoDeDia = r },
                        aoSalvarLook = { salvandoLook = r },
                        aoAbrirPeca = aoAbrirPeca,
                        aoAbrirLook = aoAbrirLook,
                        aoCamera = { tirarSelfie(r.registro.id) },
                        aoGaleria = { selfieDaGaleria(r.registro.id) },
                        aoApagarSelfie = vm::apagarSelfie,
                    )
                }
            }
            if (soltas.isNotEmpty()) {
                Text("Selfies do dia", style = MaterialTheme.typography.titleMedium)
                FaixaDeSelfies(soltas, vm::apagarSelfie)
            }
            if (vm.guardandoSelfie) Text("Guardando a selfie…", style = MaterialTheme.typography.bodyMedium)
            BotaoRetalho(when { doDia.isNotEmpty() -> "+ Mais um look"; dia > hoje -> "Planejar look"; else -> "Registrar look" },
                Modifier.fillMaxWidth(), cor = if (doDia.isEmpty()) Cores.Coral else Cores.Lilas,
                forma = CutCornerShape(topEnd = 14.dp, bottomStart = 4.dp, topStart = 4.dp, bottomEnd = 4.dp)) { aoEscolherLook(dia, null) }
            // Com look no dia, a selfie é tirada pelo cartão dele.
            if (doDia.isEmpty() && dia <= hoje) BotoesDeSelfie({ tirarSelfie(null) }, { selfieDaGaleria(null) })
        }
    }

    mudandoDeDia?.let { r ->
        DialogoData(dia, { mudandoDeDia = null }) { novo ->
            mudandoDeDia = null
            if (novo != dia) { vm.mover(r.registro, novo, hoje); irPara(novo) }
        }
    }
    salvandoLook?.let { r ->
        DialogoSalvarLook(null, "Look ${(looks.maxOfOrNull { it.look.id } ?: 0) + 1}", looks.firstOrNull { it.pecaIds == r.pecaIds }?.look?.nome,
            aoFechar = { salvandoLook = null }) { nome, _ ->
            salvandoLook = null
            vm.salvarEmMeusLooks(r, nome)
            Toast.makeText(contexto, "\"$nome\" salvo em Meus looks 🧵", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun BotoesDeSelfie(aoCamera: () -> Unit, aoGaleria: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipPicotado("🤳 Tirar selfie", aoCamera)
        ChipPicotado("🖼️ Selfie da galeria", aoGaleria)
    }
}

@Composable
private fun CartaoDoRegistro(
    r: RegistroComPecas,
    hoje: LocalDate,
    pecas: List<Peca>,
    selfies: List<Selfie>,
    aoVesti: () -> Unit,
    aoDesfazer: () -> Unit,
    aoTrocar: () -> Unit,
    aoTirar: () -> Unit,
    aoMudarDeDia: () -> Unit,
    aoSalvarLook: () -> Unit,
    aoAbrirPeca: (Long) -> Unit,
    aoAbrirLook: (Long) -> Unit,
    aoCamera: () -> Unit,
    aoGaleria: () -> Unit,
    aoApagarSelfie: (Selfie) -> Unit,
) {
    val registro = r.registro
    val pendente = registro.pendente(hoje)
    val doLook = r.pecas(pecas)
    var menu by remember { mutableStateOf(false) }
    fun opcao(acao: () -> Unit): () -> Unit = { menu = false; acao() }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(textoDaSituacao(r, hoje), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .background((if (registro.usado) Cores.VerdeAgua else if (pendente) Cores.Coral else Cores.Mostarda).copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 4.dp))
            Text(registro.nome, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Box {
                TextButton({ menu = true }, Modifier.semantics { contentDescription = "Opções do look" }) {
                    Text("⋮", style = MaterialTheme.typography.titleLarge)
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("🔄  Trocar o look") }, opcao(aoTrocar))
                    DropdownMenuItem({ Text("📅  Mudar de dia") }, opcao(aoMudarDeDia))
                    if (registro.usado) DropdownMenuItem({ Text("↩️  Ainda não usei") }, opcao(aoDesfazer))
                    val lookId = registro.lookId
                    if (lookId != null) DropdownMenuItem({ Text("👗  Ver em Meus looks") }, opcao { aoAbrirLook(lookId) })
                    else if (doLook.isNotEmpty()) DropdownMenuItem({ Text("🧵  Salvar em Meus looks") }, opcao(aoSalvarLook))
                    DropdownMenuItem({ Text("🗑️  Tirar do dia") }, opcao(aoTirar))
                }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DesenhoLook(doLook, Modifier.fillMaxWidth(0.72f), ladoMax = 720) { aoAbrirPeca(it.id) }
            if (doLook.isEmpty()) Text("As peças desse look foram apagadas.", style = MaterialTheme.typography.bodyLarge)
        }
        if (pendente) {
            Text("E aí, usou esse look?", style = MaterialTheme.typography.titleMedium)
            BotaoRetalho("Usei!", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua, onClick = aoVesti)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotaoRetalho("Troquei", Modifier.weight(1f), cor = Cores.Lilas, forma = RoundedCornerShape(4.dp), onClick = aoTrocar)
                BotaoRetalho("Não usei", Modifier.weight(1f), cor = Cores.Coral, onClick = aoTirar)
            }
        } else if (!registro.usado && registro.data == hoje) {
            BotaoRetalho("Vesti esse", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua, onClick = aoVesti)
        }
        FaixaDeSelfies(selfies, aoApagarSelfie)
        if (registro.data <= hoje) BotoesDeSelfie(aoCamera, aoGaleria)
    }
}

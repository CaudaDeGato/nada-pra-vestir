package com.caudadegato.nadapravestir.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.LookComPecas
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate

@Composable
fun App(diaPedido: String? = null, aoAtenderPedido: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as NadaPraVestirApp
    val nav = rememberNavController()
    val adicionar: AdicionarViewModel = viewModel()
    val montar: MontarViewModel = viewModel()
    val calendario: CalendarioViewModel = viewModel()
    val hoje = lembrarHoje()
    var aba by rememberSaveable { mutableIntStateOf(1) }
    val pecas by remember { app.banco.pecas().todas() }.collectAsState(initial = emptyList())
    val looks by remember { app.banco.looks().todos() }.collectAsState(initial = emptyList())
    val registros by remember { app.banco.calendario().todos() }.collectAsState(initial = emptyList())
    val selfies by remember { app.banco.calendario().selfies() }.collectAsState(initial = emptyList())

    fun abrirDia(dia: LocalDate) = nav.navigate("dia/$dia")
    /** Põe o look no dia e mostra como ficou. */
    fun vestir(dia: LocalDate, ids: Set<Long>, look: LookComPecas? = null) {
        calendario.porNoDia(dia, hoje, ids, look, looks) {
            nav.popBackStack("inicio", inclusive = false)
            abrirDia(dia)
        }
    }

    // Câmera: a foto vai para um arquivo temporário, que é apagado depois de virar WebP.
    var fotoTemporaria by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val arq = fotoTemporaria
        if (ok && arq != null) {
            adicionar.iniciar(listOf(Uri.fromFile(arq)), arq)
            nav.navigate("adicionar")
        } else {
            arq?.delete()
        }
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) {
            adicionar.iniciar(uris)
            nav.navigate("adicionar")
        }
    }
    fun abrirCamera() {
        val pasta = File(context.cacheDir, "fotos").apply { mkdirs() }
        val arq = File(pasta, "foto-${System.currentTimeMillis()}.jpg")
        fotoTemporaria = arq
        camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.arquivos", arq))
    }

    NavHost(nav, startDestination = "inicio") {
        composable("dia/{dia}") { entrada ->
            TelaDia(
                calendario, LocalDate.parse(entrada.arguments!!.getString("dia")), hoje, registros, selfies, pecas, looks,
                aoEscolherLook = { dia, registro -> nav.navigate("escolher/$dia?registro=${registro ?: 0}") },
                aoAbrirPeca = { nav.navigate("peca/$it") },
                aoAbrirLook = { nav.navigate("look/$it") },
            ) { nav.popBackStack() }
        }
        composable("escolher/{dia}?registro={registro}",
            arguments = listOf(navArgument("registro") { type = NavType.LongType; defaultValue = 0L })) { entrada ->
            val registroId = entrada.arguments!!.getLong("registro")
            // Este "montar" é só desta tela: não mexe no look que está nas fileiras da aba Looks.
            TelaEscolherLook(
                viewModel<MontarViewModel>(), calendario, LocalDate.parse(entrada.arguments!!.getString("dia")), hoje,
                registros.firstOrNull { it.registro.id == registroId }, pecas, looks,
                aoAbrirPeca = { nav.navigate("peca/$it") },
            ) { nav.popBackStack() }
        }
        composable("inicio") {
            Scaffold(bottomBar = { BarraRetalhos(aba) { aba = it } }) { margens ->
                Box(Modifier.fillMaxSize().padding(margens)) {
                    when (aba) {
                        0 -> TelaVazia("☀️", "Hoje", "Aqui vai aparecer o look do dia com o clima. Em breve!")
                        1 -> TelaGuardaRoupa(
                            pecas = pecas,
                            aoAbrirPeca = { nav.navigate("peca/$it") },
                            aoUsarCamera = ::abrirCamera,
                            aoUsarGaleria = {
                                galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                        2 -> TelaLooks(
                            montar, pecas, looks, hoje,
                            aoVestir = { dia, ids -> vestir(dia, ids) },
                            aoTestarSorte = { montar.abrirSorte(pecas); nav.navigate("sorte") },
                            aoAbrirLook = { nav.navigate("look/$it") },
                            aoAbrirPeca = { nav.navigate("peca/$it") },
                        )
                        3 -> TelaCalendario(
                            calendario, hoje, registros, selfies, pecas,
                            aoAbrirDia = ::abrirDia,
                            aoEscolherLook = { nav.navigate("escolher/$it") },
                            aoAbrirConfiguracoes = { nav.navigate("configuracoes") },
                        )
                        else -> TelaMais(aoAbrirConfiguracoes = { nav.navigate("configuracoes") })
                    }
                }
            }
        }
        composable("configuracoes") {
            // Vira true quando a animação de abertura termina, e continua true na de fechar.
            var abriu by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                snapshotFlow { transition.currentState == EnterExitState.Visible }.first { it }
                abriu = true
            }
            TelaConfiguracoes(abriu) { nav.popBackStack() }
        }
        composable("adicionar") {
            TelaAdicionar(adicionar) { nav.popBackStack("inicio", inclusive = false) }
        }
        composable("peca/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entrada ->
            TelaPeca(entrada.arguments!!.getLong("id"), pecas, looks, registros,
                aoAbrirLook = { nav.navigate("look/$it") }, aoAbrirDia = ::abrirDia) { nav.popBackStack() }
        }
        composable("sorte") {
            TelaSorte(montar, pecas, hoje, aoVestir = { dia, ids -> vestir(dia, ids) }) { nav.popBackStack() }
        }
        composable("look/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entrada ->
            val id = entrada.arguments!!.getLong("id")
            TelaLook(
                looks.firstOrNull { it.look.id == id }, pecas, registros, selfies, hoje,
                aoVestir = { dia, look -> vestir(dia, look.pecaIds, look) },
                aoAbrirDia = ::abrirDia,
                aoEditar = { montar.editar(it, pecas); aba = 2; nav.popBackStack("inicio", inclusive = false) },
                aoAbrirPeca = { nav.navigate("peca/$it") },
            ) { nav.popBackStack() }
        }
    }

    // Veio do lembrete: abre o dia que ele perguntou. (Depois do NavHost, que precisa existir primeiro.)
    LaunchedEffect(diaPedido) {
        if (diaPedido != null) {
            aba = 3
            nav.popBackStack("inicio", inclusive = false)
            nav.navigate("dia/$diaPedido")
            aoAtenderPedido()
        }
    }
}

package com.caudadegato.nadapravestir.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import java.io.File

@Composable
fun App() {
    val context = LocalContext.current
    val app = context.applicationContext as NadaPraVestirApp
    val nav = rememberNavController()
    val adicionar: AdicionarViewModel = viewModel()
    val montar: MontarViewModel = viewModel()
    var aba by rememberSaveable { mutableIntStateOf(1) }
    val pecas by remember { app.banco.pecas().todas() }.collectAsState(initial = emptyList())
    val looks by remember { app.banco.looks().todos() }.collectAsState(initial = emptyList())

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
                            montar, pecas, looks,
                            aoTestarSorte = { montar.abrirSorte(pecas); nav.navigate("sorte") },
                            aoAbrirLook = { nav.navigate("look/$it") },
                            aoAbrirPeca = { nav.navigate("peca/$it") },
                        )
                        3 -> TelaVazia("📅", "Calendário", "O que você vestiu e o que vai vestir. Em breve!")
                        else -> TelaMais(aoAbrirConfiguracoes = { nav.navigate("configuracoes") })
                    }
                }
            }
        }
        composable("configuracoes") {
            TelaConfiguracoes { nav.popBackStack() }
        }
        composable("adicionar") {
            TelaAdicionar(adicionar) { nav.popBackStack("inicio", inclusive = false) }
        }
        composable("peca/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entrada ->
            TelaPeca(entrada.arguments!!.getLong("id"), pecas, looks, aoAbrirLook = { nav.navigate("look/$it") }) { nav.popBackStack() }
        }
        composable("sorte") {
            TelaSorte(montar, pecas) { nav.popBackStack() }
        }
        composable("look/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entrada ->
            val id = entrada.arguments!!.getLong("id")
            TelaLook(
                looks.firstOrNull { it.look.id == id }, pecas,
                aoEditar = { montar.editar(it, pecas); aba = 2; nav.popBackStack("inicio", inclusive = false) },
                aoAbrirPeca = { nav.navigate("peca/$it") },
            ) { nav.popBackStack() }
        }
    }
}

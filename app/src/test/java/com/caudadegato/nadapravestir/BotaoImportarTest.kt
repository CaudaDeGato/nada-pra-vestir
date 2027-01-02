package com.caudadegato.nadapravestir

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.exportar.Exportador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O caminho inteiro pelo botão: escolher o arquivo, conferir, confirmar e reabrir o app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class BotaoImportarTest {
    @get:Rule
    val regra = createAndroidComposeRule<MainActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Context>() as NadaPraVestirApp

    private fun esperar(texto: String) = regra.waitUntil(10_000) {
        regra.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    private fun nomes() = runBlocking(Dispatchers.IO) { app.banco.pecas().todasAgora().map { it.nome } }
    private fun criar(nome: String) = runBlocking(Dispatchers.IO) {
        app.banco.pecas().inserir(Peca(nome = nome, categoria = "Blusas", cor = "", corHex = ""))
    }

    private fun escolherArquivo(arquivo: File) {
        regra.onNodeWithText("Importar dados").performScrollTo().performClick()
        val sombra = shadowOf(regra.activity)
        val pedido = sombra.nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, pedido.intent.action)
        regra.runOnUiThread { sombra.receiveResult(pedido.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(arquivo))) }
    }

    @Test
    fun importarPeloBotao() {
        criar("Do arquivo")
        val zip = File(app.cacheDir, "tudo.zip")
        runBlocking(Dispatchers.IO) { Exportador.exportarTudo(app, app.banco, Uri.fromFile(zip)) }
        criar("Só no app")
        regra.onAllNodesWithText("Mais").onFirst().performClick()

        val ruim = File(app.cacheDir, "ruim.zip").apply { writeText("nada") }
        escolherArquivo(ruim)
        esperar("Nada mudou no app.")
        regra.onNodeWithText("Entendi").performClick()

        escolherArquivo(zip)
        esperar("Trocar tudo que está no app?")
        regra.onNodeWithText("Cancelar").performClick()
        assertEquals(2, nomes().size)

        escolherArquivo(zip)
        esperar("Isto será apagado do app:\n• 2 peças")
        regra.onNodeWithText("Apagar e importar").performClick()
        esperar("Pronto, tudo aqui!")
        assertEquals(listOf("Do arquivo"), nomes())
        regra.onNodeWithText("Ver meu guarda-roupa").performClick()
        regra.waitForIdle()
        assertEquals(MainActivity::class.java.name, shadowOf(regra.activity).nextStartedActivity.component?.className)
        assertEquals(true, regra.activity.isFinishing)
    }
}

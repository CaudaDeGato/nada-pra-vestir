package com.caudadegato.nadapravestir

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.Registro
import com.caudadegato.nadapravestir.dados.Situacao
import com.caudadegato.nadapravestir.imagem.ProcessadorImagem
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Roteiro do "celular virtual" (GitHub Actions): abre telas, faz gestos e salva prints.
 * Os prints ficam em files/capturas do app e o workflow "Capturas no emulador" publica tudo
 * na página de Releases (tag "capturas").
 */
@RunWith(AndroidJUnit4::class)
class Capturas {
    @get:Rule
    val regra = createAndroidComposeRule<MainActivity>()

    private fun salvar(nome: String) {
        regra.waitForIdle()
        val pasta = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "capturas").apply { mkdirs() }
        val bmp = regra.onRoot().captureToImage().asAndroidBitmap()
        File(pasta, "$nome.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun abrirConfiguracoes() {
        regra.onAllNodesWithText("Mais").onFirst().performClick()
        regra.onNodeWithText("Configurações", substring = true).performClick()
        regra.waitForIdle()
    }

    /** Coloca umas peças de mentira (desenhos simples) no guarda-roupa, para a tela não ficar vazia. */
    private fun criarPecasDeExemplo() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NadaPraVestirApp
        val exemplos = listOf(
            Triple("Camiseta branca", "Blusas", "#F7F7F5"), Triple("Calça jeans", "Calças", "#4A6A94"),
            Triple("Vestido floral", "Vestidos", "#EE8FB5"), Triple("Jaqueta", "Casacos", "#7A4E2D"),
            Triple("Tênis", "Calçados", "#1E1E1E"), Triple("Saia midi", "Saias", "#D2A32A"),
            Triple("Camisa xadrez", "Camisas", "#C8302B"), Triple("Shorts", "Shorts", "#3E8E4F"),
            Triple("Bolsa", "Bolsas", "#B0743A"), Triple("Blusa de lã com um nome bem comprido", "Blusas", "#7A4FB0"),
        )
        runBlocking {
            val dao = app.banco.pecas()
            if (dao.todasAgora().isNotEmpty()) return@runBlocking
            exemplos.forEach { (nome, cat, hex) ->
                val bmp = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor(hex) }
                c.drawRoundRect(RectF(60f, 40f, 340f, 460f), 60f, 60f, tinta)
                tinta.color = android.graphics.Color.argb(60, 0, 0, 0)
                c.drawRoundRect(RectF(60f, 40f, 340f, 460f), 60f, 60f, tinta.apply { style = Paint.Style.STROKE; strokeWidth = 8f })
                val webp = ProcessadorImagem.paraWebp(bmp)
                dao.salvarNova(Peca(nome = nome, categoria = cat, cor = "Exemplo", corHex = hex), webp, webp)
            }
        }
    }

    @Test
    fun telasPrincipais() {
        criarPecasDeExemplo()
        regra.waitForIdle()
        Thread.sleep(1500) // dá tempo das fotos carregarem
        salvar("01-guarda-roupa")
        regra.onAllNodesWithText("Mais").onFirst().performClick()
        salvar("02-mais")
        regra.onNodeWithText("Configurações", substring = true).performClick()
        salvar("03-configuracoes")
        regra.onNodeWithText("Restaurar cores").performScrollTo()
        salvar("04-configuracoes-cores")
    }

    /** Página da peça com cuidados e detalhes da compra preenchidos. */
    @Test
    fun paginaPecaDetalhes() {
        criarPecasDeExemplo()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NadaPraVestirApp
        runBlocking {
            val dao = app.banco.pecas()
            val p = dao.todasAgora().first { it.nome == "Calça jeans" }
            dao.atualizar(p.copy(marca = "Levi's", tamanho = "38", preco = 89.9, tecido = "98% algodão, 2% elastano",
                dataCompra = 1_700_000_000_000L - 1_700_000_000_000L % 86_400_000L, localCompra = "Brechó da esquina",
                origem = "brecho", lavagem = "lavar-30,alvejar-nao,secadora-nao,varal,sombra,passar-media,seco-nao",
                cuidados = "Lavar do avesso", observacoes = "Barra feita"))
        }
        regra.waitForIdle()
        Thread.sleep(1000)
        regra.onNodeWithText("Calça jeans").performClick()
        regra.waitForIdle()
        Thread.sleep(800)
        regra.onNodeWithText("🧼 Cuidados").performScrollTo()
        salvar("10-peca-cuidados")
        regra.onNodeWithText("Mais detalhes").performScrollTo()
        salvar("14-peca-secoes-fechadas")
        regra.onNodeWithText("Mais detalhes").performClick()
        regra.waitForIdle()
        regra.onNodeWithText("Tecido").performScrollTo()
        salvar("11-peca-mais-detalhes")
        regra.onNodeWithText("Cuidados e lavagem").performScrollTo().performClick()
        regra.waitForIdle()
        regra.onNodeWithText("Secadora").performScrollTo()
        salvar("12-peca-simbolos")
        regra.onNodeWithText("Foto da etiqueta").performScrollTo()
        salvar("13-peca-etiqueta")
    }

    /** Aba Looks: montar, salvar, testar a sorte e abrir um look. */
    @Test
    fun abaLooks() {
        criarPecasDeExemplo()
        regra.onAllNodesWithText("Looks").onFirst().performClick()
        regra.waitForIdle()
        Thread.sleep(1000)
        salvar("20-looks-montar")
        regra.onNodeWithText("Salvar look").performClick()
        regra.onNodeWithText("Salvar").performClick()
        regra.waitUntil(5000) { regra.onAllNodesWithText("Meus looks (1)").fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("🍀 Testar a sorte").performClick()
        regra.waitForIdle()
        Thread.sleep(1000)
        salvar("21-testar-a-sorte")
        regra.onNodeWithText("Vou Assim Mesmo!").performClick()
        regra.onNodeWithText("Só levar às fileiras").performClick()
        regra.onNodeWithText("Meus looks (1)").performClick()
        regra.waitForIdle()
        Thread.sleep(500)
        salvar("22-meus-looks")
        regra.onNodeWithText("Look 1").performClick()
        regra.waitForIdle()
        Thread.sleep(500)
        salvar("23-look")
    }

    /** Aba Calendário: mês, semana, responder "Usou?" e pôr um look montado na hora. */
    @Test
    fun abaCalendario() {
        criarPecasDeExemplo()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NadaPraVestirApp
        val hoje = LocalDate.now()
        runBlocking {
            val dao = app.banco.calendario()
            val p = app.banco.pecas().todasAgora().associate { it.nome to it.id }
            fun ids(vararg nomes: String) = nomes.map { p.getValue(it) }.toSet()
            dao.salvar(Registro(dia = hoje.minusDays(2).toString(), situacao = Situacao.USADO), ids("Vestido floral", "Tênis", "Bolsa"))
            dao.salvar(Registro(dia = hoje.minusDays(1).toString(), situacao = Situacao.PLANEJADO), ids("Camiseta branca", "Calça jeans", "Jaqueta"))
            dao.salvar(Registro(dia = hoje.plusDays(1).toString(), situacao = Situacao.PLANEJADO), ids("Camisa xadrez", "Saia midi"))
        }
        regra.onAllNodesWithText("Calendário").onFirst().performClick()
        regra.waitForIdle()
        Thread.sleep(1000)
        salvar("30-calendario-mes")
        regra.onNodeWithText("Semana").performClick()
        regra.waitForIdle()
        Thread.sleep(500)
        salvar("31-calendario-semana")
        regra.onNodeWithText("Responder").performClick()
        regra.waitForIdle()
        Thread.sleep(500)
        salvar("32-calendario-usou")
        regra.onNodeWithText("Usei!").performClick()
        regra.onNodeWithContentDescription("Próximo dia").performClick()
        regra.waitForIdle()
        salvar("33-calendario-dia-vazio")
        regra.onNodeWithText("Registrar look").performClick()
        regra.onNodeWithText("Montar na hora").performClick()
        regra.waitForIdle()
        Thread.sleep(500)
        salvar("34-calendario-montar-na-hora")
        regra.onNodeWithText("Foi esse!").performClick()
        regra.waitUntil(5000) { regra.onAllNodesWithText("Usado").fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(500)
        salvar("35-calendario-dia-com-look")
    }
}

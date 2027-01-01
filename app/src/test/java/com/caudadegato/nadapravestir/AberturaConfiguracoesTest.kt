package com.caudadegato.nadapravestir

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.caudadegato.nadapravestir.dados.FAMILIAS_COR
import com.caudadegato.nadapravestir.dados.TAGS_PADRAO
import com.caudadegato.nadapravestir.dados.TODAS_CORES_PADRAO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AberturaConfiguracoesTest {
    @get:Rule
    val regra = createAndroidComposeRule<MainActivity>()

    private fun quantos(texto: String) = regra.onAllNodesWithText(texto).fetchSemanticsNodes().size

    /** As tags e cores são muitas: montadas durante a animação, travavam a abertura da tela. */
    @Test
    fun tagsECoresSoEntramDepoisDaAnimacao() {
        regra.onAllNodesWithText("Mais").onFirst().performClick()
        regra.waitForIdle()
        regra.mainClock.autoAdvance = false
        regra.onNodeWithText("Configurações", substring = true).performClick()
        repeat(35) { // a animação dura uns 44 quadros
            Thread.sleep(5) // tempo para o banco responder
            regra.mainClock.advanceTimeByFrame()
            regra.runOnIdle { }
            assertEquals(0, quantos("Casual") + quantos("Preto"))
        }
        assertEquals(1, quantos("🎨 Tema"))

        regra.mainClock.autoAdvance = true
        regra.waitUntil(10_000) { quantos("Bronze") == 1 }
        regra.waitForIdle()
        TAGS_PADRAO.forEach { assertEquals(it, 1, quantos(it)) }
        TODAS_CORES_PADRAO.forEach { assertTrue(it.nome, quantos(it.nome) >= 1) }
        // Um "+" por família com vaga para mais tons.
        assertEquals(FAMILIAS_COR.size, quantos("+"))

        // Ao fechar, as tags continuam lá até a tela sumir.
        regra.mainClock.autoAdvance = false
        regra.onNodeWithText("← Voltar").performClick()
        repeat(10) { regra.mainClock.advanceTimeByFrame() }
        assertEquals(1, quantos("Casual"))
    }
}

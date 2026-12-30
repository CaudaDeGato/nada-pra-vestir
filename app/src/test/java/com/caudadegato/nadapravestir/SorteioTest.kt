package com.caudadegato.nadapravestir

import com.caudadegato.nadapravestir.dados.CATEGORIAS
import com.caudadegato.nadapravestir.dados.Fileira
import com.caudadegato.nadapravestir.dados.Fileira.BAIXO
import com.caudadegato.nadapravestir.dados.Fileira.CALCADOS
import com.caudadegato.nadapravestir.dados.Fileira.CIMA
import com.caudadegato.nadapravestir.dados.Fileira.VESTIDOS
import com.caudadegato.nadapravestir.dados.sortearLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SorteioTest {
    private val pecas = mapOf(CIMA to listOf(1L, 2L), BAIXO to listOf(3L, 4L), VESTIDOS to listOf(5L), CALCADOS to listOf(6L))
    private val todas = listOf(CIMA, VESTIDOS, BAIXO, CALCADOS)

    @Test
    fun todaCategoriaTemExatamenteUmaFileira() {
        CATEGORIAS.forEach { c -> assertEquals(c, 1, Fileira.entries.count { c in it.categorias }) }
    }

    @Test
    fun vestidoNuncaSaiJuntoComCimaOuBaixo() {
        val saiu = HashSet<Boolean>()
        repeat(200) {
            val r = sortearLook(todas, pecas, emptyMap(), sorte = Random(it))
            val vestido = r[VESTIDOS] != null
            saiu += vestido
            assertEquals(!vestido, r[CIMA] != null)
            assertEquals(!vestido, r[BAIXO] != null)
            assertEquals(6L, r[CALCADOS])
        }
        assertEquals(setOf(true, false), saiu)
    }

    @Test
    fun travadaFicaInclusiveVazia() {
        repeat(50) {
            val r = sortearLook(todas, pecas, mapOf(CIMA to 2L, CALCADOS to null), sorte = Random(it))
            assertEquals(2L, r[CIMA])
            assertNull(r[CALCADOS])
            assertNull(r[VESTIDOS])
            assertTrue(r[BAIXO] in listOf(3L, 4L))
        }
    }

    @Test
    fun naoRepeteAPecaQueAcabouDeSair() {
        val so = listOf(CIMA, BAIXO)
        var antes = sortearLook(so, pecas, emptyMap())
        repeat(20) {
            val agora = sortearLook(so, pecas, emptyMap(), antes)
            assertNotEquals(antes[CIMA], agora[CIMA])
            assertNotEquals(antes[BAIXO], agora[BAIXO])
            antes = agora
        }
    }

    @Test
    fun semParteDeBaixoSaiVestidoEFileiraSemOpcaoFicaVazia() {
        assertEquals(5L, sortearLook(todas, pecas - BAIXO, emptyMap())[VESTIDOS])
        assertNull(sortearLook(listOf(CALCADOS), emptyMap(), emptyMap())[CALCADOS])
    }
}

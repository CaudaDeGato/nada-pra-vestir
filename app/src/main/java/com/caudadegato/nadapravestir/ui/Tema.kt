@file:OptIn(ExperimentalTextApi::class)

package com.caudadegato.nadapravestir.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.caudadegato.nadapravestir.R

/** As cores de um tema. Os nomes vêm do tema "Retalhos"; no "Jeans" cada uma vira um tom equivalente. */
class Paleta(
    val nome: String,
    val barra: Color, val mostarda: Color, val coral: Color, val verdeAgua: Color, val lilas: Color, val rosa: Color,
    val creme: Color, val cremeClaro: Color, val tinta: Color,
    /** Cor do pesponto (linha da costura) */
    val costura: Color,
    val abas: List<Color>,
    val fundoVariante: Color, val fundoAlto: Color, val textoSuave: Color, val contorno: Color, val contornoSuave: Color,
    val primariaClara: Color, val secundariaClara: Color,
)

val Retalhos = Paleta(
    nome = "Retalhos",
    barra = Color(0xFF2A2338), mostarda = Color(0xFFF2B33D), coral = Color(0xFFEF6F5E), verdeAgua = Color(0xFF2BB3A3),
    lilas = Color(0xFF9B7BE0), rosa = Color(0xFFF07AB0), creme = Color(0xFFFBF1E1), cremeClaro = Color(0xFFFFF9EF),
    tinta = Color(0xFF2A2338), costura = Color(0xFFFBF1E1),
    abas = listOf(Color(0xFFF2B33D), Color(0xFFEF6F5E), Color(0xFF2BB3A3), Color(0xFF9B7BE0), Color(0xFFF07AB0)),
    fundoVariante = Color(0xFFF3E4CC), fundoAlto = Color(0xFFF7EBD7), textoSuave = Color(0xFF5B5068),
    contorno = Color(0xFF8A7E95), contornoSuave = Color(0xFFD9CBB4),
    primariaClara = Color(0xFFFFD9D2), secundariaClara = Color(0xFFCDEFEA),
)

/** Tema "Jeans": tons de brim e costura laranja, como calça jeans. */
val Jeans = Paleta(
    nome = "Jeans",
    barra = Color(0xFF1B2A44), mostarda = Color(0xFFF2A03D), coral = Color(0xFFC8692B), verdeAgua = Color(0xFF3C5A86),
    lilas = Color(0xFF5B7FB0), rosa = Color(0xFF2C4468), creme = Color(0xFFEDF1F6), cremeClaro = Color(0xFFF8FAFC),
    tinta = Color(0xFF1B2A44), costura = Color(0xFFF2A03D),
    abas = listOf(Color(0xFF7FA0C8), Color(0xFF3C5A86), Color(0xFF5B7FB0), Color(0xFF2C4468), Color(0xFF4A6A94)),
    fundoVariante = Color(0xFFDCE4EE), fundoAlto = Color(0xFFE6ECF3), textoSuave = Color(0xFF4F5D73),
    contorno = Color(0xFF7D8AA0), contornoSuave = Color(0xFFC6D0DD),
    primariaClara = Color(0xFFF6D6BE), secundariaClara = Color(0xFFD3DEEC),
)

val PALETAS = listOf(Retalhos, Jeans)

/** Cores do tema atual. Trocar [paleta] repinta o app inteiro. */
object Cores {
    var paleta by mutableStateOf(Retalhos)

    val Barra get() = paleta.barra
    val Mostarda get() = paleta.mostarda
    val Coral get() = paleta.coral
    val VerdeAgua get() = paleta.verdeAgua
    val Lilas get() = paleta.lilas
    val Rosa get() = paleta.rosa
    val Creme get() = paleta.creme
    val CremeClaro get() = paleta.cremeClaro
    val Tinta get() = paleta.tinta
    val Costura get() = paleta.costura

    /** Cor de cada aba, na ordem da barra */
    val Abas get() = paleta.abas

    private const val PREFS = "config"

    fun carregar(context: Context) {
        val nome = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tema", Retalhos.nome)
        paleta = PALETAS.firstOrNull { it.nome == nome } ?: Retalhos
    }

    fun escolher(context: Context, nova: Paleta) {
        paleta = nova
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("tema", nova.nome).apply()
    }
}

private fun fonte(id: Int, peso: Int) =
    Font(id, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso)))

val Fredoka = FontFamily(fonte(R.font.fredoka, 400), fonte(R.font.fredoka, 500), fonte(R.font.fredoka, 600), fonte(R.font.fredoka, 700))
val Nunito = FontFamily(fonte(R.font.nunito, 400), fonte(R.font.nunito, 600), fonte(R.font.nunito, 700), fonte(R.font.nunito, 800))

private val base = Typography()
private fun TextStyle.titulo() = copy(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold)
private fun TextStyle.corpo() = copy(fontFamily = Nunito)

private val Tipografia = Typography(
    displayLarge = base.displayLarge.titulo(), displayMedium = base.displayMedium.titulo(), displaySmall = base.displaySmall.titulo(),
    headlineLarge = base.headlineLarge.titulo(), headlineMedium = base.headlineMedium.titulo(), headlineSmall = base.headlineSmall.titulo(),
    titleLarge = base.titleLarge.titulo().copy(fontSize = 24.sp), titleMedium = base.titleMedium.titulo(), titleSmall = base.titleSmall.titulo(),
    bodyLarge = base.bodyLarge.corpo(), bodyMedium = base.bodyMedium.corpo(), bodySmall = base.bodySmall.corpo(),
    labelLarge = base.labelLarge.titulo(), labelMedium = base.labelMedium.corpo().copy(fontWeight = FontWeight.Bold), labelSmall = base.labelSmall.corpo(),
)

private fun esquema(c: Paleta) = lightColorScheme(
    primary = c.coral, onPrimary = Color.White,
    secondary = c.verdeAgua, onSecondary = Color.White,
    tertiary = c.lilas, onTertiary = Color.White,
    background = c.creme, onBackground = c.tinta,
    surface = c.cremeClaro, onSurface = c.tinta,
    surfaceVariant = c.fundoVariante, onSurfaceVariant = c.textoSuave,
    surfaceContainer = c.cremeClaro, surfaceContainerHigh = c.fundoAlto,
    surfaceContainerHighest = c.fundoVariante, surfaceContainerLow = c.cremeClaro,
    outline = c.contorno, outlineVariant = c.contornoSuave,
    primaryContainer = c.primariaClara, onPrimaryContainer = c.tinta,
    secondaryContainer = c.secundariaClara, onSecondaryContainer = c.tinta,
)

@Composable
fun TemaNadaPraVestir(conteudo: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquema(Cores.paleta), typography = Tipografia) {
        // Pinta o fundo de todas as telas. Sem isso, as que não têm Scaffold mostram o fundo fixo da janela (creme do Retalhos).
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = conteudo)
    }
}

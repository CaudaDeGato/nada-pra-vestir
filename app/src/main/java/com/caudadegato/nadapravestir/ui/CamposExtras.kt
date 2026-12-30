@file:OptIn(ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.caudadegato.nadapravestir.imagem.ProcessadorImagem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Formata a data da compra (guardada como meia-noite UTC). */
fun formatarDataCompra(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

/** Seção que abre e fecha tocando no título (ex.: "Mais detalhes"). */
@Composable
fun SecaoDobravel(
    titulo: String,
    resumo: String = "",
    abertaInicial: Boolean = false,
    conteudo: @Composable () -> Unit,
) {
    var aberta by rememberSaveable(titulo) { mutableStateOf(abertaInicial) }
    val forma = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(forma).background(Cores.CremeClaro)
            .border(1.dp, Cores.Tinta.copy(alpha = 0.18f), forma),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { aberta = !aberta }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                if (!aberta && resumo.isNotEmpty()) {
                    Text(resumo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }
            Text(if (aberta) "▴" else "▾", style = MaterialTheme.typography.titleLarge)
        }
        AnimatedVisibility(aberta) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                conteudo()
            }
        }
    }
}

/** Campo "Data da compra": toque abre o calendário. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoData(rotulo: String, valor: Long?, aoMudar: (Long?) -> Unit, modifier: Modifier = Modifier) {
    var aberto by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            valor?.let(::formatarDataCompra) ?: "", {}, Modifier.fillMaxWidth(),
            label = { Text(rotulo) }, readOnly = true, singleLine = true,
            placeholder = { Text("Toque para escolher") },
            trailingIcon = if (valor != null) ({ TextButton({ aoMudar(null) }) { Text("✕") } }) else null,
        )
        // Camada por cima do campo (menos o ✕) para abrir o calendário.
        Box(Modifier.matchParentSize().padding(end = if (valor != null) 52.dp else 0.dp).clickable { aberto = true })
    }
    if (aberto) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = valor ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { aberto = false },
            confirmButton = {
                TextButton({ aoMudar(estado.selectedDateMillis); aberto = false }) { Text("OK") }
            },
            dismissButton = { TextButton({ aberto = false }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }
}

/**
 * Foto da etiqueta: tirar foto ou escolher da galeria. Vira WebP (a original não é guardada).
 * [dados] = WebP atual (ou null). [aoMudar] recebe o WebP novo (ou null para tirar).
 */
@Composable
fun CampoEtiqueta(dados: ByteArray?, aoMudar: (ByteArray?) -> Unit) {
    val context = LocalContext.current
    val escopo = rememberCoroutineScope()
    var processando by remember { mutableStateOf(false) }
    var ampliar by remember { mutableStateOf(false) }
    var confirmarTirar by remember { mutableStateOf(false) }
    val imagem = remember(dados) { dados?.let { ProcessadorImagem.decodificar(it, 1600)?.asImageBitmap() } }

    fun usar(uri: Uri, temporario: File?) {
        processando = true
        escopo.launch {
            val webp = try {
                withContext(Dispatchers.Default) { ProcessadorImagem.paraWebp(ProcessadorImagem.carregar(context, uri)) }
            } catch (e: Exception) {
                Toast.makeText(context, "Não consegui abrir essa foto", Toast.LENGTH_SHORT).show(); null
            }
            temporario?.delete()
            processando = false
            if (webp != null) aoMudar(webp)
        }
    }

    var temporario by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val arq = temporario
        if (ok && arq != null) usar(Uri.fromFile(arq), arq) else arq?.delete()
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usar(uri, null)
    }
    fun abrirCamera() {
        val pasta = File(context.cacheDir, "fotos").apply { mkdirs() }
        val arq = File(pasta, "etiqueta-${System.currentTimeMillis()}.jpg")
        temporario = arq
        camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.arquivos", arq))
    }

    Text("Foto da etiqueta", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (imagem != null) {
            Image(imagem, "Foto da etiqueta",
                Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Cores.Tinta.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .clickable { ampliar = true },
                contentScale = ContentScale.Crop)
        }
        if (processando) CircularProgressIndicator(Modifier.size(28.dp), color = Cores.Coral)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipPicotado("📷 Tirar foto") { abrirCamera() }
                ChipPicotado("🖼️ Galeria") {
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            if (imagem != null) ChipPicotado("✕ Tirar foto da etiqueta") { confirmarTirar = true }
        }
    }

    if (ampliar && imagem != null) {
        AlertDialog(
            onDismissRequest = { ampliar = false },
            confirmButton = { TextButton({ ampliar = false }) { Text("Fechar") } },
            text = { Image(imagem, "Foto da etiqueta", Modifier.fillMaxWidth().heightIn(max = 520.dp), contentScale = ContentScale.Fit) },
        )
    }
    if (confirmarTirar) {
        AlertDialog(
            onDismissRequest = { confirmarTirar = false },
            title = { Text("Tirar a foto da etiqueta?") },
            confirmButton = { TextButton({ confirmarTirar = false; aoMudar(null) }) { Text("Tirar") } },
            dismissButton = { TextButton({ confirmarTirar = false }) { Text("Cancelar") } },
        )
    }
}

/** Grade de símbolos de lavagem, por grupo, cada um com a legenda embaixo. */
@Composable
fun SeletorLavagem(marcados: List<String>, aoMudar: (List<String>) -> Unit) {
    GrupoLavagem.entries.forEach { g ->
        Text(g.titulo + if (g.varios) " (pode marcar vários)" else "", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val doGrupo = SIMBOLOS_LAVAGEM.filter { it.grupo == g }
            val forma = RoundedCornerShape(12.dp)
            // "Não definido" = nenhum símbolo do grupo marcado; tocar limpa o grupo.
            val nenhum = doGrupo.none { it.codigo in marcados }
            Column(
                Modifier.width(74.dp).clip(forma)
                    .background(if (nenhum) Cores.Mostarda else Cores.Creme)
                    .border(1.dp, if (nenhum) Cores.Tinta.copy(alpha = 0.6f) else Cores.Tinta.copy(alpha = 0.15f), forma)
                    .clickable { aoMudar(marcados.filter { c -> doGrupo.none { it.codigo == c } }) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Text("?", style = MaterialTheme.typography.headlineSmall, color = Cores.Tinta)
                }
                Text("Não definido", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
            }
            doGrupo.forEach { s ->
                val marcado = s.codigo in marcados
                Column(
                    Modifier.width(74.dp).clip(forma)
                        .background(if (marcado) Cores.Mostarda else Cores.Creme)
                        .border(1.dp, if (marcado) Cores.Tinta.copy(alpha = 0.6f) else Cores.Tinta.copy(alpha = 0.15f), forma)
                        .clickable { aoMudar(alternarSimbolo(marcados, s)) }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DesenhoSimbolo(s, Cores.Tinta)
                    Text(s.curto, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
        }
    }
}

/** Lista dos símbolos marcados, com a legenda completa (página da peça). */
@Composable
fun ListaCuidados(lavagem: String) {
    simbolosDaPeca(lavagem).forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DesenhoSimbolo(s, Cores.Tinta, 34.dp)
            Text(s.legenda, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

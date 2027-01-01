package com.caudadegato.nadapravestir.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.CorNomeada
import com.caudadegato.nadapravestir.dados.TipoOpcao
import com.caudadegato.nadapravestir.dados.coresParaSugerir
import com.caudadegato.nadapravestir.imagem.ProcessadorImagem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface EstadoFoto {
    data object Processando : EstadoFoto
    /** [recorteCheio] tem o tamanho da foto (para o pincel); [recorte] é o mesmo, sem as bordas vazias. */
    data class Pronta(
        val fundo: Bitmap,
        val recorteCheio: Bitmap?,
        val recorte: Bitmap?,
        val avisoRecorte: String?,
    ) : EstadoFoto
    data class Erro(val mensagem: String) : EstadoFoto
}

/** Fila de fotos para virar peças (uma ou várias de uma vez). */
class AdicionarViewModel(app: Application) : AndroidViewModel(app) {
    private val banco = (app as NadaPraVestirApp).banco
    private var fila: List<Uri> = emptyList()
    private val temporarios = mutableListOf<File>()

    var indice by mutableIntStateOf(0); private set
    val total get() = fila.size
    var estado by mutableStateOf<EstadoFoto>(EstadoFoto.Processando); private set
    var form by mutableStateOf(FormPeca())
    /** Foto da etiqueta (WebP) da peça atual, se tiver. */
    var etiqueta by mutableStateOf<ByteArray?>(null)
    var salvando by mutableStateOf(false); private set
    var salvas by mutableIntStateOf(0); private set
    var concluido by mutableStateOf(false); private set

    fun iniciar(uris: List<Uri>, arquivoTemporario: File? = null) {
        fila = uris
        indice = 0
        salvas = 0
        concluido = uris.isEmpty()
        arquivoTemporario?.let { temporarios += it }
        if (uris.isNotEmpty()) processarAtual()
    }

    private fun processarAtual() {
        estado = EstadoFoto.Processando
        form = FormPeca()
        etiqueta = null
        val uri = fila[indice]
        viewModelScope.launch {
            val foto = try {
                ProcessadorImagem.carregar(getApplication(), uri)
            } catch (e: Exception) {
                estado = EstadoFoto.Erro(e.message ?: "Não consegui abrir essa foto"); return@launch
            }
            recortar(foto)
        }
    }

    private suspend fun recortar(foto: Bitmap) {
        estado = EstadoFoto.Processando
        val cheio = try {
            ProcessadorImagem.removerFundo(foto)
        } catch (e: Exception) {
            estado = EstadoFoto.Pronta(foto, null, null,
                "Não deu para tirar o fundo agora. Na primeira vez o celular precisa baixar o recurso de " +
                    "recorte (precisa de internet). Você pode tentar de novo ou salvar com fundo mesmo.")
            return
        }
        val recorte = withContext(Dispatchers.Default) { ProcessadorImagem.cortarBordasVazias(cheio)!! }
        // Só sugere cor que ainda está na lista (uma cor apagada não pode voltar sozinha).
        val naLista = banco.pecas().opcoesAgora(TipoOpcao.COR).map { CorNomeada(it.nome, it.hex) }
        val cor = withContext(Dispatchers.Default) { ProcessadorImagem.sugerirCor(recorte, coresParaSugerir(naLista)) }
        form = form.copy(cores = listOfNotNull(cor))
        estado = EstadoFoto.Pronta(foto, cheio, recorte, null)
    }

    /** Recebe o resultado do pincel de retoque. */
    fun aplicarRetoque(cheio: Bitmap) {
        val e = estado as? EstadoFoto.Pronta ?: return
        viewModelScope.launch {
            val recorte = withContext(Dispatchers.Default) { ProcessadorImagem.cortarBordasVazias(cheio) }
            estado = if (recorte == null) {
                e.copy(avisoRecorte = "Ops, o recorte ficou vazio (a peça toda foi apagada), então não usei esse retoque. " +
                    "Tente de novo usando o modo Restaurar.")
            } else {
                e.copy(recorteCheio = cheio, recorte = recorte, avisoRecorte = null)
            }
        }
    }

    fun tentarDeNovo() {
        val e = estado
        if (e is EstadoFoto.Pronta) viewModelScope.launch { recortar(e.fundo) } else processarAtual()
    }

    fun salvar() {
        val e = estado as? EstadoFoto.Pronta ?: return
        salvando = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val fundo = ProcessadorImagem.paraWebp(e.fundo)
                val recorte = e.recorte?.let { ProcessadorImagem.paraWebp(it) } ?: fundo
                banco.pecas().salvarNova(form.paraPeca(), recorte, fundo, etiqueta)
            }
            salvas++
            salvando = false
            proxima()
        }
    }

    fun proxima() {
        if (indice + 1 < fila.size) {
            indice++
            processarAtual()
        } else {
            terminar()
        }
    }

    fun terminar() {
        concluido = true
        // A foto original não é guardada: só as versões WebP ficam no banco.
        temporarios.forEach { it.delete() }
        temporarios.clear()
    }

    override fun onCleared() = terminar()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelaAdicionar(vm: AdicionarViewModel = viewModel(), aoTerminar: () -> Unit) {
    LaunchedEffect(vm.concluido) { if (vm.concluido) aoTerminar() }
    BackHandler { vm.terminar() }

    var retocando by remember(vm.indice) { mutableStateOf(false) }
    val atual = vm.estado
    if (retocando && atual is EstadoFoto.Pronta) {
        // Sem recorte automático: começa com a foto inteira e você apaga o fundo na mão.
        EditorRecorte(
            fundo = atual.fundo,
            inicial = atual.recorteCheio ?: atual.fundo,
            aoCancelar = { retocando = false },
            aoConcluir = { vm.aplicarRetoque(it); retocando = false },
        )
        return
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (vm.total > 1) "Nova peça ${vm.indice + 1} de ${vm.total}" else "Nova peça",
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton({ vm.terminar() }) { Text("Cancelar") }
        }

        when (val e = vm.estado) {
            EstadoFoto.Processando -> Box(
                Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Cores.Coral)
                    Text("✂️ Recortando a peça…", style = MaterialTheme.typography.titleMedium)
                }
            }

            is EstadoFoto.Erro -> {
                TelaVazia("😵", "Ops!", e.mensagem, Modifier.height(320.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoRetalho("Tentar de novo", cor = Cores.VerdeAgua) { vm.tentarDeNovo() }
                    BotaoRetalho("Pular", cor = Cores.Lilas) { vm.proxima() }
                }
            }

            is EstadoFoto.Pronta -> {
                var verRecorte by rememberSaveable(vm.indice) { mutableStateOf(true) }
                val mostrar = if (verRecorte && e.recorte != null) e.recorte else e.fundo
                Box(
                    Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
                        .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp)
                        .combinedClickable(onClick = {}, onLongClick = { retocando = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(mostrar.asImageBitmap(), null, Modifier.fillMaxSize().padding(14.dp))
                }
                if (e.recorte != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(verRecorte, { verRecorte = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Recorte") }
                        SegmentedButton(!verRecorte, { verRecorte = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Com fundo") }
                    }
                }
                BotaoRetalho(
                    if (e.recorte != null) "🖌️ Retocar recorte" else "🖌️ Recortar na mão",
                    Modifier.fillMaxWidth(), cor = Cores.Lilas,
                ) { retocando = true }
                e.avisoRecorte?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Cores.Mostarda.copy(alpha = 0.35f)).padding(12.dp))
                    BotaoRetalho("✂️ Tentar recortar de novo", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua) { vm.tentarDeNovo() }
                }

                FormularioPeca(vm.form, { vm.form = it }, basicoAberto = true, marcarCorNova = true, etiqueta = { CampoEtiqueta(vm.etiqueta) { vm.etiqueta = it } })

                val ultima = vm.indice + 1 >= vm.total
                BotaoRetalho(
                    if (vm.salvando) "Salvando…" else if (ultima) "Salvar" else "Salvar e ir para a próxima",
                    Modifier.fillMaxWidth(), cor = Cores.Coral, habilitado = !vm.salvando,
                ) { vm.salvar() }
                if (vm.total > 1) {
                    BotaoRetalho("Pular esta foto", Modifier.fillMaxWidth(), cor = Cores.Lilas, forma = RoundedCornerShape(50)) { vm.proxima() }
                }
            }
        }
    }
}

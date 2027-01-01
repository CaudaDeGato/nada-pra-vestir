package com.caudadegato.nadapravestir.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.CircularProgressIndicator
import com.caudadegato.nadapravestir.imagem.ProcessadorImagem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.OrigemPeca
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.StatusPeca
import com.caudadegato.nadapravestir.dados.TipoImagem
import com.caudadegato.nadapravestir.dados.usos
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private class Retoque(val fundo: Bitmap, val cheio: Bitmap)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelaPeca(pecaId: Long, pecas: List<Peca>, looks: List<LookComPecas>, registros: List<RegistroComPecas>,
    aoAbrirLook: (Long) -> Unit, aoAbrirDia: (LocalDate) -> Unit, aoVoltar: () -> Unit) {
    val app = LocalContext.current.applicationContext as NadaPraVestirApp
    val dao = app.banco.pecas()
    val peca by remember(pecaId) { dao.peca(pecaId) }.collectAsState(initial = null)
    val escopo = rememberCoroutineScope()
    val looksDaPeca = looks.filter { pecaId in it.pecaIds }
    val usosDaPeca = registros.usos { pecaId in it.pecaIds }
    val diasDaPeca = registros.filter { pecaId in it.pecaIds }.map { it.registro.dia }.distinct().size

    var form by remember { mutableStateOf<FormPeca?>(null) }
    LaunchedEffect(peca) { if (form == null) peca?.let { form = FormPeca.de(it) } }
    // Foto da etiqueta: salva na hora (não espera o "Salvar alterações").
    var etiqueta by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(pecaId) { etiqueta = dao.dadosImagem(pecaId, TipoImagem.ETIQUETA) }
    fun mudarEtiqueta(nova: ByteArray?) {
        etiqueta = nova
        escopo.launch { dao.definirEtiqueta(pecaId, nova) }
    }
    var verRecorte by rememberSaveable { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var confirmarApagar by remember { mutableStateOf(false) }

    // Pincel de retoque: carrega a foto com fundo e encaixa o recorte guardado na posição certa.
    var carregandoRetoque by remember { mutableStateOf(false) }
    var retoque by remember { mutableStateOf<Retoque?>(null) }
    var salvandoRetoque by remember { mutableStateOf(false) }
    var avisoRetoque by remember { mutableStateOf<String?>(null) }
    fun abrirRetoque() {
        if (carregandoRetoque) return
        carregandoRetoque = true
        avisoRetoque = null
        escopo.launch {
            retoque = withContext(Dispatchers.Default) {
                val f = dao.dadosImagem(pecaId, TipoImagem.FUNDO)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                val r = dao.dadosImagem(pecaId, TipoImagem.RECORTE)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                if (f == null || r == null) null else Retoque(f, ProcessadorImagem.encaixarRecorte(f, r))
            }
            if (retoque == null) avisoRetoque = "Não consegui abrir as fotos dessa peça."
            carregandoRetoque = false
        }
    }

    val emRetoque = retoque
    if (emRetoque != null) {
        EditorRecorte(
            fundo = emRetoque.fundo,
            inicial = emRetoque.cheio,
            aoCancelar = { retoque = null },
            aoConcluir = { cheio ->
                retoque = null
                salvandoRetoque = true
                escopo.launch {
                    val ok = withContext(Dispatchers.Default) {
                        val cortado = ProcessadorImagem.cortarBordasVazias(cheio) ?: return@withContext false
                        dao.trocarImagem(pecaId, TipoImagem.RECORTE, ProcessadorImagem.paraWebp(cortado))
                        true
                    }
                    if (ok) {
                        CacheImagens.esquecerPeca(pecaId)
                        verRecorte = true
                    } else {
                        avisoRetoque = "O recorte ficou vazio (a peça toda foi apagada), então não salvei. Tente de novo."
                    }
                    salvandoRetoque = false
                }
            },
        )
        return
    }

    BackHandler(onBack = aoVoltar)

    val p = peca
    val f = form
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
            Box(Modifier.weight(1f))
            Box {
                TextButton({ menu = true }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
                DropdownMenu(menu, { menu = false }) {
                    val atual = peca
                    if (atual != null) {
                        fun mudar(nova: Peca) { menu = false; escopo.launch { dao.atualizar(nova) } }
                        val noCesto = atual.status == StatusPeca.CESTO
                        val noConserto = atual.status == StatusPeca.CONSERTO
                        DropdownMenuItem({ Text(if (noCesto) "👕  Tirar do cesto (já lavei)" else "🧺  Mandar pro cesto") },
                            { mudar(atual.copy(status = if (noCesto) StatusPeca.NORMAL else StatusPeca.CESTO)) })
                        DropdownMenuItem({ Text(if (noConserto) "👕  Voltou do conserto" else "🪡  Mandar pro conserto") },
                            { mudar(atual.copy(status = if (noConserto) StatusPeca.NORMAL else StatusPeca.CONSERTO)) })
                        DropdownMenuItem({ Text(if (atual.arquivada) "📤  Desarquivar" else "📦  Arquivar (aposentar)") },
                            { mudar(atual.copy(arquivada = !atual.arquivada)) })
                    }
                    DropdownMenuItem({ Text("🗑️  Apagar peça") }, { menu = false; confirmarApagar = true })
                }
            }
        }
        if (p == null || f == null) return@Column

        Box(
            Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(20.dp)).background(Cores.CremeClaro)
                .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 20.dp)
                .combinedClickable(onClick = {}, onLongClick = ::abrirRetoque),
            contentAlignment = Alignment.Center,
        ) {
            FotoPeca(p.id, if (verRecorte) TipoImagem.RECORTE else TipoImagem.FUNDO, 1200, Modifier.fillMaxSize().padding(14.dp))
            if (carregandoRetoque || salvandoRetoque) CircularProgressIndicator(color = Cores.Coral)
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(verRecorte, { verRecorte = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Recorte") }
            SegmentedButton(!verRecorte, { verRecorte = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Com fundo") }
        }

        BotaoRetalho("🖌️ Retocar recorte", Modifier.fillMaxWidth(), cor = Cores.Lilas,
            habilitado = !carregandoRetoque && !salvandoRetoque) { abrirRetoque() }
        avisoRetoque?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Cores.Mostarda.copy(alpha = 0.35f)).padding(12.dp))
        }

        Text(p.nome, style = MaterialTheme.typography.headlineSmall)
        val situacao = listOfNotNull(
            if (p.status == StatusPeca.CESTO) "🧺 No cesto" else null,
            if (p.status == StatusPeca.CONSERTO) "🪡 No conserto" else null,
            if (p.arquivada) "📦 Arquivada" else null,
        )
        if (situacao.isNotEmpty()) {
            Text(situacao.joinToString("  ·  "), style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Cores.VerdeAgua.copy(alpha = 0.25f))
                    .padding(horizontal = 12.dp, vertical = 6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            coresDaPeca(p).forEach { Bolinha(it.hex, 18) }
            Text(p.categoria + (if (p.cor.isNotEmpty()) " · ${p.cor}" else "") + (if (p.marca.isNotEmpty()) " · ${p.marca}" else ""),
                style = MaterialTheme.typography.bodyLarge)
        }
        Text("Adicionada em " + SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(p.criadoEm)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        LinhaDeUsos(usosDaPeca, "Ainda não foi usada", aoAbrirDia, preco = p.preco)

        if (looksDaPeca.isNotEmpty()) {
            CartaoPeca("👗 Aparece em " + if (looksDaPeca.size == 1) "1 look" else "${looksDaPeca.size} looks") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    looksDaPeca.forEach { l -> CartaoLook(l, pecas, Modifier.width(130.dp)) { aoAbrirLook(l.look.id) } }
                }
            }
        }

        CartoesDetalhes(p)

        Text("Editar detalhes", style = MaterialTheme.typography.titleMedium)
        FormularioPeca(f, { form = it }, etiqueta = { CampoEtiqueta(etiqueta, ::mudarEtiqueta) })
        val mudou = f.paraPeca(p) != p
        BotaoRetalho("Salvar alterações", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua, habilitado = mudou) {
            escopo.launch { dao.atualizar(f.paraPeca(p)); aoVoltar() }
        }
    }

    if (confirmarApagar && p != null) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar \"${p.nome}\"?") },
            text = {
                Text("A peça e as fotos dela somem do app" +
                    (when (looksDaPeca.size) { 0 -> ""; 1 -> ", e ela sai de 1 look salvo"; else -> ", e ela sai de ${looksDaPeca.size} looks salvos" }) +
                    (when (diasDaPeca) { 0 -> ""; 1 -> " e de 1 dia do calendário"; else -> " e de $diasDaPeca dias do calendário" }) +
                    ". Não dá para desfazer.")
            },
            confirmButton = {
                TextButton({ confirmarApagar = false; escopo.launch { dao.apagar(p); aoVoltar() } }) { Text("Apagar") }
            },
            dismissButton = { TextButton({ confirmarApagar = false }) { Text("Cancelar") } },
        )
    }
}

/** Resumo de leitura: "Cuidados" e "Compra e origem" (só aparecem se tiver algo preenchido). */
@Composable
private fun CartoesDetalhes(p: Peca) {
    val simbolos = simbolosDaPeca(p.lavagem)
    if (simbolos.isNotEmpty() || p.cuidados.isNotBlank()) {
        CartaoPeca("🧼 Cuidados") {
            ListaCuidados(p.lavagem)
            if (p.cuidados.isNotBlank()) Text(p.cuidados, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val linhas = listOfNotNull(
        p.marca.takeIf { it.isNotBlank() }?.let { "Marca" to it },
        p.tamanho.takeIf { it.isNotBlank() }?.let { "Tamanho" to it },
        p.tecido.takeIf { it.isNotBlank() }?.let { "Tecido" to it },
        p.preco?.let { "Preço" to "R$ " + String.format(Locale("pt", "BR"), "%.2f", it) },
        p.dataCompra?.let { "Comprei em" to formatarDataCompra(it) },
        p.localCompra.takeIf { it.isNotBlank() }?.let { "Onde" to it },
        p.origem.takeIf { it.isNotBlank() }?.let { "Origem" to OrigemPeca.nome(it) },
    )
    if (linhas.isNotEmpty() || p.observacoes.isNotBlank()) {
        CartaoPeca("🛍️ Compra e origem") {
            linhas.forEach { (rotulo, valor) ->
                Row {
                    Text("$rotulo: ", style = MaterialTheme.typography.titleSmall)
                    Text(valor, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (p.observacoes.isNotBlank()) Text(p.observacoes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CartaoPeca(titulo: String, conteudo: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 16.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        conteudo()
    }
}

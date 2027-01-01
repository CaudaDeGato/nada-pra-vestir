package com.caudadegato.nadapravestir.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.DE_TUDO
import com.caudadegato.nadapravestir.dados.Opcao
import com.caudadegato.nadapravestir.dados.TipoOpcao
import com.caudadegato.nadapravestir.dados.agruparFamilias
import kotlinx.coroutines.launch

/** Ação pendente (abre um diálogo). */
private sealed interface Pedido {
    data class EditarTag(val tag: Opcao) : Pedido
    data class ApagarTag(val tag: Opcao, val usos: Int) : Pedido
    data object NovaTag : Pedido
    /** [cor] null = cor que só existe nas peças (já saiu da lista). */
    data class ApagarCor(val cor: Opcao?, val nome: String, val usos: Int) : Pedido
    data class EditarCor(val cor: Opcao) : Pedido
    /** familia = código da família, ou "" para uma família nova */
    data class NovaCor(val familia: String) : Pedido
    data object RestaurarCores : Pedido
}

/**
 * Arrastar para reordenar dentro de um FlowRow.
 * - O dedo é lido pela caixa que envolve a lista (que não se mexe), e não pelo item.
 * - Enquanto arrasta, uma cópia do item (o "fantasma") anda junto com o dedo, por cima de tudo.
 * - O lugar do item na lista fica vazio (invisível) e vai mudando de posição; os outros deslizam com mola.
 */
private class Arraste {
    /** Retângulo de cada item na tela. */
    val limites = mutableStateMapOf<String, Rect>()
    /** Canto da caixa que envolve a lista, na tela. */
    var origem = Offset.Zero
    var arrastando by mutableStateOf<String?>(null)
    var dedo by mutableStateOf(Offset.Zero)
    var pegada = Offset.Zero
    /** Ao soltar: de onde o item deve voltar deslizando (um objeto novo a cada soltura). */
    val retornos = mutableStateMapOf<String, Retorno>()

    class Retorno(val deslocamento: Offset)

    /**
     * Item com quem trocar de lugar agora, ou null.
     * Só troca quando o dedo passa do MEIO do outro item, no sentido em que está indo. Sem isso, uma tag
     * curta arrastada sobre uma comprida ficava trocando de lugar sem parar (a comprida voltava pra
     * debaixo do dedo logo depois da troca) e parecia que nada se mexia.
     */
    fun alvo(): String? {
        val k = arrastando ?: return null
        val vazio = limites[k] ?: return null
        return limites.entries.firstOrNull { (chave, r) ->
            if (chave == k || !r.contains(dedo)) return@firstOrNull false
            val mesmaLinha = kotlin.math.abs(vazio.center.y - r.center.y) < r.height / 2
            if (mesmaLinha) {
                if (vazio.left < r.left) dedo.x >= r.center.x else dedo.x <= r.center.x
            } else {
                if (vazio.top < r.top) dedo.y >= r.center.y else dedo.y <= r.center.y
            }
        }?.key
    }
}

private val molaPosicao = spring<Offset>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)

/** Cada item da lista: guarda onde está, desliza quando muda de lugar e some enquanto o fantasma está no dedo. */
@Composable
private fun Modifier.itemArrastavel(arraste: Arraste, chave: String): Modifier {
    val escopo = rememberCoroutineScope()
    val desloc = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var posAnterior by remember { mutableStateOf<Offset?>(null) }
    DisposableEffect(chave) { onDispose { arraste.limites.remove(chave) } }
    val retorno = arraste.retornos[chave]
    LaunchedEffect(retorno) {
        if (retorno != null) {
            desloc.snapTo(retorno.deslocamento)
            desloc.animateTo(Offset.Zero, molaPosicao)
            if (arraste.retornos[chave] === retorno) arraste.retornos.remove(chave)
        }
    }
    return this
        .onGloballyPositioned { coords ->
            // Retângulo inteiro (sem cortar a parte escondida pela rolagem).
            arraste.limites[chave] = Rect(coords.positionInRoot(), coords.size.toSize())
            // Compara a posição dentro da lista (não na tela), para não animar quando a página rola.
            val agora = coords.positionInParent()
            val antes = posAnterior
            posAnterior = agora
            if (antes != null && antes != agora && arraste.arrastando != chave) {
                escopo.launch {
                    desloc.snapTo(desloc.value + (antes - agora))
                    desloc.animateTo(Offset.Zero, molaPosicao)
                }
            }
        }
        .graphicsLayer {
            translationX = desloc.value.x; translationY = desloc.value.y
            alpha = if (arraste.arrastando == chave) 0f else 1f
        }
}

/** Caixa que envolve a lista: lê o dedo e desenha o fantasma. */
@Composable
private fun ListaArrastavel(
    arraste: Arraste,
    aoMover: (item: String, alvo: String) -> Unit,
    aoSoltar: () -> Unit,
    fantasma: @Composable (chave: String) -> Unit,
    conteudo: @Composable () -> Unit,
) {
    val moverAtual by rememberUpdatedState(aoMover)
    val soltarAtual by rememberUpdatedState(aoSoltar)
    Box(
        Modifier.fillMaxWidth()
            // positionInRoot e não boundsInRoot: este último "corta" a parte que rolou para fora da tela,
            // e aí o canto da lista ficava errado e o toque caía no item errado.
            .onGloballyPositioned { arraste.origem = it.positionInRoot() }
            .pointerInput(arraste) {
                fun soltar() {
                    val k = arraste.arrastando ?: return
                    val r = arraste.limites[k]
                    if (r != null) arraste.retornos[k] = Arraste.Retorno(arraste.dedo - arraste.pegada - r.topLeft)
                    arraste.arrastando = null
                    soltarAtual()
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { p ->
                        val naTela = arraste.origem + p
                        val k = arraste.limites.entries.firstOrNull { it.value.contains(naTela) }?.key
                        if (k != null) {
                            arraste.pegada = naTela - arraste.limites.getValue(k).topLeft
                            arraste.dedo = naTela
                            arraste.arrastando = k
                        }
                    },
                    onDrag = { mudanca, delta ->
                        val k = arraste.arrastando
                        if (k != null) {
                            mudanca.consume()
                            arraste.dedo += delta
                            arraste.alvo()?.let { moverAtual(k, it) }
                        }
                    },
                    onDragEnd = { soltar() },
                    onDragCancel = { soltar() },
                )
            },
    ) {
        conteudo()
        arraste.arrastando?.let { k ->
            Box(
                Modifier
                    .offset { (arraste.dedo - arraste.pegada - arraste.origem).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                    .zIndex(10f)
                    .graphicsLayer {
                        scaleX = 1.1f; scaleY = 1.1f
                        shadowElevation = 12f
                        shape = RoundedCornerShape(10.dp)
                    }
            ) { fantasma(k) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaConfiguracoes(abriu: Boolean, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val dao = (contexto.applicationContext as NadaPraVestirApp).banco.pecas()
    val escopo = rememberCoroutineScope()
    val tagsBanco by remember { dao.opcoes(TipoOpcao.TAG) }.collectAsState(initial = emptyList())
    val coresBanco by remember { dao.opcoes(TipoOpcao.COR) }.collectAsState(initial = emptyList())
    val pecas by remember { dao.todas() }.collectAsState(initial = emptyList())
    var pedido by remember { mutableStateOf<Pedido?>(null) }
    var apagandoTags by remember { mutableStateOf(false) }
    var apagandoCores by remember { mutableStateOf(false) }

    // Cópias locais: enquanto arrasta, a ordem muda aqui; ao soltar, vai pro banco.
    val arrasteCores = remember { Arraste() }
    var tags by remember { mutableStateOf(emptyList<Opcao>()) }
    var cores by remember { mutableStateOf(emptyList<Opcao>()) } // já em ordem, famílias juntas
    LaunchedEffect(tagsBanco) { tags = tagsBanco }
    var tagQueBrilha by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(coresBanco) { if (arrasteCores.arrastando == null) cores = agruparFamilias(coresBanco).flatten() }

    // São dezenas de botõezinhos: montar todos de uma vez travava a animação de abertura. Eles esperam ela
    // terminar e entram aos poucos, alguns por quadro: primeiro as tags, depois as cores.
    val liberados = remember { mutableIntStateOf(0) }
    val carregou = tags.isNotEmpty() || cores.isNotEmpty()
    LaunchedEffect(abriu, carregou) {
        if (!abriu || !carregou) return@LaunchedEffect
        // O limite cobre qualquer lista; no fim libera tudo, para os itens novos aparecerem na hora.
        while (liberados.intValue < tags.size + cores.size * 3) {
            withFrameNanos { }
            liberados.intValue += ITENS_POR_QUADRO
        }
        liberados.intValue = Int.MAX_VALUE
    }

    BackHandler(onBack = aoVoltar)

    fun usosDaCor(nome: String) = pecas.count { p -> coresDaPeca(p).any { it.nome == nome } }

    // Cores que saíram da lista (apagadas antes, ou por "Restaurar cores") mas continuam em alguma peça.
    val coresSoNasPecas = if (coresBanco.isEmpty()) emptyList() else {
        val naLista = coresBanco.map { it.nome }.toSet() + DE_TUDO.nome
        pecas.flatMap { coresDaPeca(it) }.distinctBy { it.nome }.filter { it.nome !in naLista }
    }

    fun salvarOrdemCores() = escopo.launch { dao.atualizarOpcoes(cores.mapIndexed { i, o -> o.copy(ordem = i) }) }


    /** Move uma cor para o lugar de outra (pode mudar de família) ou uma família inteira para o lugar de outra. */
    fun moverCor(id: String, alvo: String) {
        val familias = agruparFamilias(cores.mapIndexed { i, o -> o.copy(ordem = i) }).map { it.toMutableList() }.toMutableList()
        fun familiaDe(chave: String): Int = when {
            chave.startsWith("F") -> familias.indexOfFirst { it.first().familia == chave.drop(1) }
            else -> familias.indexOfFirst { f -> f.any { "c${it.id}" == chave } }
        }
        if (id.startsWith("F")) {
            val de = familiaDe(id); val para = familiaDe(alvo)
            if (de < 0 || para < 0 || de == para) return
            familias.add(para, familias.removeAt(de))
        } else {
            if (alvo.startsWith("F")) return
            val fDe = familiaDe(id); val fPara = familiaDe(alvo)
            if (fDe < 0 || fPara < 0) return
            if (fDe != fPara && familias[fPara].size >= MAX_TONS) return
            val cor = familias[fDe].first { "c${it.id}" == id }
            val posAlvo = familias[fPara].indexOfFirst { "c${it.id}" == alvo }
            familias[fDe].remove(cor)
            familias[fPara].add(posAlvo.coerceIn(0, familias[fPara].size), cor.copy(familia = familias[fPara].first().familia))
            familias.removeAll { it.isEmpty() }
        }
        cores = familias.flatten()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(aoVoltar) { Text("← Voltar") }
            Text("Configurações", style = MaterialTheme.typography.titleLarge)
        }

        Cartao("🎨 Tema") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PALETAS.forEach { p ->
                    val escolhido = Cores.paleta == p
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .border(if (escolhido) 3.dp else 1.dp, if (escolhido) p.costura else Cores.Tinta.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                            .background(p.barra)
                            .clickable { Cores.escolher(contexto, p) }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(8.dp))) {
                            p.abas.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
                        }
                        Text((if (escolhido) "✓ " else "") + p.nome, color = p.costura, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        CartaoCalendario()

        // ---------- TAGS ----------
        Cartao("🏷️ Tags") {
            Text(if (apagandoTags) "Toque no ✕ para apagar. Ela sai também das peças."
                else "Em ordem alfabética. Toque numa tag para renomear.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipPicotado("+ Adicionar tag") { apagandoTags = false; pedido = Pedido.NovaTag }
                BotaoApagar("Apagar tag", apagandoTags) { apagandoTags = !apagandoTags }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.sortedWith(compareBy(ordemAlfabetica) { it.nome }).forEachIndexed { i, t ->
                    key(t.id) {
                        NaVez(i, liberados) {
                        ChipEditavel(
                            texto = t.nome, hex = null, apagando = apagandoTags,
                            modifier = Modifier.brilhar(t.nome == tagQueBrilha),
                            aoTocar = { pedido = Pedido.EditarTag(t) },
                            aoApagar = {
                                val usos = pecas.count { p -> p.tags.split(",").any { it.trim() == t.nome } }
                                if (usos == 0) escopo.launch { dao.apagarTag(t) } else pedido = Pedido.ApagarTag(t, usos)
                            },
                        )
                        }
                    }
                }
            }
        }

        // ---------- CORES ----------
        Cartao("🌈 Cores") {
            Text(if (apagandoCores) "Toque no ✕ para apagar a cor. Ela sai também das peças."
                else "Segure e arraste uma cor para mudar a ordem ou levar para outra família. Segure o nome da família para mudar a família de lugar. Toque numa cor para editar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipPicotado("+ Adicionar cor") { apagandoCores = false; pedido = Pedido.NovaCor(cores.firstOrNull()?.familia ?: "") }
                ChipPicotado("+ Nova família") { apagandoCores = false; pedido = Pedido.NovaCor("") }
                BotaoApagar("Apagar cor", apagandoCores) { apagandoCores = !apagandoCores }
            }
            // Tudo num FlowRow só (o título de cada família ocupa a linha inteira), para poder arrastar entre famílias.
            ListaArrastavel(arrasteCores, ::moverCor, { salvarOrdemCores() },
                fantasma = { k ->
                    if (k.startsWith("F")) {
                        val fam = cores.filter { it.familia == k.drop(1) }
                        if (fam.isNotEmpty()) CabecalhoFamilia(fam.first().nome, fam.size, Modifier.fillMaxWidth())
                    } else {
                        cores.firstOrNull { "c${it.id}" == k }?.let { ChipEditavel(it.nome, it.hex, false, Modifier, {}, {}) }
                    }
                },
            ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Uma lista só, com chave em cada item, para o Compose conseguir mover o item arrastado
                // de uma família para outra sem perder o dedo.
                val itens = agruparFamilias(cores.mapIndexed { i, o -> o.copy(ordem = i) }).flatMap { fam ->
                    listOf<Any>(fam) + fam + (if (fam.size < MAX_TONS && !apagandoCores) listOf<Any>("+" + fam.first().familia) else emptyList())
                }
                itens.forEachIndexed { i, item ->
                    val vez = tags.size + i
                    when (item) {
                        is List<*> -> {
                            @Suppress("UNCHECKED_CAST") val fam = item as List<Opcao>
                            val chave = "F" + fam.first().familia
                            key(chave) {
                                NaVez(vez, liberados) {
                                    CabecalhoFamilia(fam.first().nome, fam.size,
                                        Modifier.fillMaxWidth().padding(top = 6.dp).itemArrastavel(arrasteCores, chave))
                                }
                            }
                        }
                        is Opcao -> {
                            val chave = "c${item.id}"
                            key(chave) {
                                NaVez(vez, liberados) {
                                ChipEditavel(
                                    texto = item.nome, hex = item.hex, apagando = apagandoCores,
                                    modifier = Modifier.itemArrastavel(arrasteCores, chave),
                                    aoTocar = { pedido = Pedido.EditarCor(item) },
                                    aoApagar = {
                                        val usos = usosDaCor(item.nome)
                                        if (usos == 0) escopo.launch { dao.apagarCor(item) }
                                        else pedido = Pedido.ApagarCor(item, item.nome, usos)
                                    },
                                )
                                }
                            }
                        }
                        is String -> key(item) { NaVez(vez, liberados) { ChipPicotado("+") { pedido = Pedido.NovaCor(item.drop(1)) } } }
                    }
                }
            }
            }
            if (coresSoNasPecas.isNotEmpty()) {
                Text("Fora da lista, mas ainda em peças", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                Text("Toque numa delas para tirar das peças.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    coresSoNasPecas.forEach { c ->
                        key(c.nome) {
                            ChipEditavel(c.nome, c.hex, apagando = true, Modifier, aoTocar = {},
                                aoApagar = { pedido = Pedido.ApagarCor(null, c.nome, usosDaCor(c.nome)) })
                        }
                    }
                }
            }
            BotaoRetalho("Restaurar cores", Modifier.fillMaxWidth().padding(top = 8.dp), cor = Cores.Coral) {
                pedido = Pedido.RestaurarCores
            }
        }
    }

    when (val p = pedido) {
        null -> {}
        is Pedido.EditarTag -> DialogoTexto("Renomear tag", p.tag.nome,
            existe = { nome -> nome != p.tag.nome && tags.any { it.nome.equals(nome, ignoreCase = true) } },
            aoFechar = { pedido = null },
        ) { novo -> pedido = null; tagQueBrilha = novo; escopo.launch { dao.renomearTag(p.tag, novo) } }

        is Pedido.NovaTag -> DialogoTexto("Nova tag", "",
            existe = { nome -> tags.any { it.nome.equals(nome, ignoreCase = true) } },
            aoFechar = { pedido = null },
        ) { nome ->
            pedido = null
            tagQueBrilha = nome
            escopo.launch { dao.inserirOpcao(Opcao(tipo = TipoOpcao.TAG, nome = nome, ordem = (tags.maxOfOrNull { it.ordem } ?: 0) + 1)) }
        }

        is Pedido.ApagarTag -> AlertDialog(
            onDismissRequest = { pedido = null },
            title = { Text("Apagar \"${p.tag.nome}\"?") },
            text = { Text("Essa tag está em ${p.usos} peça(s) e sai delas também.") },
            confirmButton = { TextButton({ pedido = null; escopo.launch { dao.apagarTag(p.tag) } }) { Text("Apagar") } },
            dismissButton = { TextButton({ pedido = null }) { Text("Cancelar") } },
        )

        is Pedido.ApagarCor -> AlertDialog(
            onDismissRequest = { pedido = null },
            title = { Text("Apagar \"${p.nome}\"?") },
            text = { Text("Essa cor está em ${p.usos} peça(s) e sai delas também.") },
            confirmButton = {
                TextButton({
                    pedido = null
                    escopo.launch { if (p.cor != null) dao.apagarCor(p.cor) else dao.trocarCorNasPecas(p.nome, null) }
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton({ pedido = null }) { Text("Cancelar") } },
        )

        is Pedido.EditarCor -> DialogoNovaCor(
            aoFechar = { pedido = null }, titulo = "Editar cor", nomeInicial = p.cor.nome, hexInicial = p.cor.hex,
            textoBotao = "Salvar",
            nomeRepetido = { n -> n != p.cor.nome && cores.any { it.nome.equals(n, ignoreCase = true) } },
        ) { nome, hex -> pedido = null; escopo.launch { dao.editarCor(p.cor, nome, hex) } }

        is Pedido.NovaCor -> {
            val familias = agruparFamilias(cores.mapIndexed { i, o -> o.copy(ordem = i) })
            var familia by remember(p) { mutableStateOf(p.familia) }
            var menu by remember { mutableStateOf(false) }
            DialogoNovaCor(
                aoFechar = { pedido = null },
                nomeRepetido = { n -> cores.any { it.nome.equals(n, ignoreCase = true) } },
                extra = {
                    Box {
                        val atual = familias.firstOrNull { it.first().familia == familia }
                        TextButton({ menu = true }) {
                            Text("Família: " + (atual?.first()?.nome ?: "nova (essa cor dá o nome)") + "  ▾")
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("✨ Nova família") }, { familia = ""; menu = false })
                            familias.filter { it.size < MAX_TONS }.forEach { f ->
                                DropdownMenuItem({ Text(f.first().nome) }, { familia = f.first().familia; menu = false },
                                    leadingIcon = { Bolinha(f.first().hex, 18) })
                            }
                        }
                    }
                },
            ) { nome, hex ->
                pedido = null
                val codigo = familia.ifEmpty { novoCodigoFamilia() }
                // Entra no fim da família escolhida (ou no fim de tudo, se for família nova).
                val nova = Opcao(tipo = TipoOpcao.COR, nome = nome, hex = hex, familia = codigo)
                val lista = familias.map { it.toMutableList() }.toMutableList()
                val f = lista.indexOfFirst { it.first().familia == codigo }
                if (f >= 0) lista[f].add(nova) else lista.add(mutableListOf(nova))
                val ordenada = lista.flatten().mapIndexed { i, o -> o.copy(ordem = i) }
                escopo.launch {
                    dao.criarCor(ordenada.first { it.id == 0L }, outras = ordenada.filter { it.id != 0L })
                }
            }
        }

        is Pedido.RestaurarCores -> AlertDialog(
            onDismissRequest = { pedido = null },
            title = { Text("Restaurar cores?") },
            text = { Text("A lista de cores volta a ser a original do app: as cores criadas somem e as apagadas voltam. As peças continuam com as cores que já têm.") },
            confirmButton = { TextButton({ pedido = null; escopo.launch { dao.restaurarCores() } }) { Text("Restaurar") } },
            dismissButton = { TextButton({ pedido = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
internal fun Cartao(titulo: String, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 18.dp).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        conteudo()
    }
}

@Composable
private fun CabecalhoFamilia(nome: String, qtd: Int, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Cores.Creme).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("≡  ", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(nome, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("$qtd/$MAX_TONS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Quantos botõezinhos entram por quadro depois que a tela abre. */
private const val ITENS_POR_QUADRO = 4

/** Mostra o [conteudo] quando chega a vez dele. Só quem muda de estado é remontado, não a lista toda. */
@Composable
private fun NaVez(posicao: Int, liberados: IntState, conteudo: @Composable () -> Unit) {
    val chegou by remember(posicao, liberados) { derivedStateOf { liberados.intValue > posicao } }
    if (chegou) conteudo()
}

/** Botão liga/desliga do modo apagar. */
@Composable
private fun BotaoApagar(texto: String, ligado: Boolean, aoTocar: () -> Unit) {
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (ligado) Cores.Coral else Cores.CremeClaro)
            .border(1.dp, if (ligado) Cores.Tinta.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = aoTocar).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🗑️ " + if (ligado) "Pronto" else texto, style = MaterialTheme.typography.labelMedium,
            color = if (ligado) Color.White else Cores.Tinta)
    }
}

/** Botãozinho de tag/cor: toque edita; no modo apagar mostra um ✕. */
@Composable
private fun ChipEditavel(texto: String, hex: String?, apagando: Boolean, modifier: Modifier, aoTocar: () -> Unit, aoApagar: () -> Unit) {
    val forma = RoundedCornerShape(10.dp)
    Row(
        modifier.height(34.dp).clip(forma).background(Cores.Creme)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma)
            .clickable { if (apagando) aoApagar() else aoTocar() }
            .padding(start = 10.dp, end = if (apagando) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        hex?.let { Bolinha(it, 14) }
        Text(texto, style = MaterialTheme.typography.labelMedium)
        if (apagando) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Cores.Coral), contentAlignment = Alignment.Center) {
                Text("✕", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun DialogoTexto(titulo: String, inicial: String, existe: (String) -> Boolean, aoFechar: () -> Unit, aoSalvar: (String) -> Unit) {
    var nome by remember { mutableStateOf(inicial) }
    val limpo = nome.trim()
    val repetido = limpo.isNotEmpty() && existe(limpo)
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(nome, { nome = it.replace(",", "") }, singleLine = true,
                label = { Text("Nome") }, isError = repetido,
                supportingText = if (repetido) ({ Text("Já existe uma com esse nome") }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        },
        confirmButton = { TextButton({ aoSalvar(limpo) }, enabled = limpo.isNotEmpty() && !repetido && limpo != inicial) { Text("Salvar") } },
        dismissButton = { TextButton(aoFechar) { Text("Cancelar") } },
    )
}

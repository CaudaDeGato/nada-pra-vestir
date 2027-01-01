@file:OptIn(ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.dados.Fileira
import com.caudadegato.nadapravestir.dados.LookComPecas
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.StatusPeca
import com.caudadegato.nadapravestir.dados.TipoImagem
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.absoluteValue

/** Aba Looks: Montar | Meus looks | Colagens. */
@Composable
fun TelaLooks(
    vm: MontarViewModel,
    pecas: List<Peca>,
    looks: List<LookComPecas>,
    hoje: LocalDate,
    aoTestarSorte: () -> Unit,
    aoVestir: (dia: LocalDate, pecas: Set<Long>) -> Unit,
    aoAbrirLook: (Long) -> Unit,
    aoAbrirPeca: (Long) -> Unit,
) {
    var escolherFileiras by remember { mutableStateOf(false) }
    var perguntarDia by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Looks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (vm.subAba == 0 && vm.montadas(pecas).isNotEmpty()) TextButton({ perguntarDia = true }) { Text("📅 Vestir") }
            if (vm.subAba == 0) TextButton({ escolherFileiras = true }) { Text("⚙️ Fileiras") }
        }
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Montar", vm.subAba == 0) { vm.subAba = 0 }
            Chip(if (looks.isEmpty()) "Meus looks" else "Meus looks (${looks.size})", vm.subAba == 1) { vm.subAba = 1 }
            Chip("Colagens", vm.subAba == 2) { vm.subAba = 2 }
        }
        when (vm.subAba) {
            0 -> Montar(vm, pecas, looks, aoTestarSorte, aoAbrirPeca, Modifier.weight(1f))
            1 -> MeusLooks(pecas, looks, aoAbrirLook, Modifier.weight(1f))
            else -> TelaVazia("✂️", "Colagens", "Recortar, colar e fazer bagunça bonita com as peças. Em breve!", Modifier.weight(1f))
        }
    }
    if (escolherFileiras) DialogoFileiras(vm, pecas) { escolherFileiras = false }
    if (perguntarDia) {
        DialogoQuando(hoje, "Vestir esse look", aoFechar = { perguntarDia = false }) {
            perguntarDia = false
            aoVestir(it, vm.idsParaSalvar(pecas))
        }
    }
}

@Composable
private fun Montar(
    vm: MontarViewModel,
    pecas: List<Peca>,
    looks: List<LookComPecas>,
    aoTestarSorte: () -> Unit,
    aoAbrirPeca: (Long) -> Unit,
    modifier: Modifier,
) {
    val contexto = LocalContext.current
    var salvando by remember { mutableStateOf(false) }
    LaunchedEffect(pecas) { vm.comecar(pecas) }

    if (pecas.none { !it.arquivada }) {
        TelaVazia("👗", "Sem peça não tem look", "Adicione umas roupas na aba Guarda-roupa e volte aqui pra combinar.", modifier)
        return
    }
    val montadas = vm.montadas(pecas)

    Column(modifier) {
        vm.editando?.let { look ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(10.dp))
                    .background(Cores.Mostarda.copy(alpha = 0.35f)).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Editando \"${look.nome}\"", style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton({ vm.pararDeEditar() }) { Text("Parar") }
            }
        }
        FileirasParaMontar(vm, pecas, aoAbrirPeca, Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotaoRetalho("🍀 Testar a sorte", Modifier.weight(1.15f), cor = Cores.Lilas, habilitado = vm.visiveis.isNotEmpty(),
                onClick = aoTestarSorte)
            BotaoRetalho("Salvar look", Modifier.weight(1f), cor = Cores.Coral, habilitado = montadas.isNotEmpty(),
                forma = CutCornerShape(topEnd = 14.dp, bottomStart = 4.dp, topStart = 4.dp, bottomEnd = 4.dp)) { salvando = true }
        }
    }

    if (salvando) {
        val ids = vm.idsParaSalvar(pecas)
        val igual = looks.firstOrNull { it.pecaIds == ids && it.look.id != vm.editando?.id }
        DialogoSalvarLook(vm.editando?.nome, "Look ${(looks.maxOfOrNull { it.look.id } ?: 0) + 1}", igual?.look?.nome,
            aoFechar = { salvando = false }) { nome, comoNovo ->
            salvando = false
            vm.salvar(nome, pecas, comoNovo) {
                Toast.makeText(contexto, "\"$nome\" salvo em Meus looks 🧵", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** As fileiras de peças, uma embaixo da outra. */
@Composable
fun FileirasParaMontar(vm: MontarViewModel, pecas: List<Peca>, aoAbrirPeca: (Long) -> Unit, modifier: Modifier = Modifier) {
    if (vm.visiveis.isEmpty()) {
        TelaVazia("⚙️", "Nenhuma fileira ligada", "Toque em \"Fileiras\" ali em cima e escolha o que mostrar.", modifier)
    } else {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            // As fileiras dividem a tela; se forem muitas, ficam num tamanho mínimo e a tela rola.
            val total = vm.visiveis.sumOf { it.altura.toDouble() }.toFloat()
            val espaco = maxHeight - 12.dp - 6.dp * (vm.visiveis.size - 1)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                vm.visiveis.forEach { f ->
                    key(f) {
                        FileiraDePecas(f, vm, vm.daFileira(f, pecas), maxOf(espaco * (f.altura / total), 104.dp), aoAbrirPeca)
                    }
                }
            }
        }
    }
}

/** Uma fileira que desliza para os lados. A primeira página é "nenhuma". */
@Composable
private fun FileiraDePecas(f: Fileira, vm: MontarViewModel, lista: List<Peca>, altura: Dp, aoAbrirPeca: (Long) -> Unit) {
    val travada = f in vm.travadas
    val ids = lista.map { it.id }
    // Página da peça escolhida (0 = nenhuma).
    fun paginaEscolhida() = ids.indexOf(vm.escolhas[f]) + 1
    val estado = remember(ids) { PagerState(currentPage = paginaEscolhida()) { ids.size + 1 } }
    val escopo = rememberCoroutineScope()
    val aoParar by rememberUpdatedState<(Int) -> Unit> { vm.escolher(f, ids.getOrNull(it - 1)) }

    // Só o que o usuário desliza vira escolha; as rolagens automáticas (sorteio, editar) não mexem nela.
    val peloDedo = remember(estado) { booleanArrayOf(false) }
    LaunchedEffect(estado) {
        launch { estado.interactionSource.interactions.collect { if (it is DragInteraction.Start) peloDedo[0] = true } }
        snapshotFlow { estado.isScrollInProgress to estado.currentPage }.collect { (rolando, pagina) ->
            if (!rolando && peloDedo[0]) aoParar(pagina)
        }
    }
    LaunchedEffect(estado, vm.pedido) {
        peloDedo[0] = false
        if (estado.currentPage != paginaEscolhida()) estado.animateScrollToPage(paginaEscolhida())
    }

    val forma = RoundedCornerShape(16.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(altura).clip(forma)
            .background(Cores.CremeClaro)
            .background(if (travada) Cores.VerdeAgua.copy(alpha = 0.22f) else Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 16.dp, recuo = 3.dp, espessura = 1.dp),
    ) {
        val larguraPagina = minOf(altura, maxWidth * 0.5f)
        HorizontalPager(
            estado,
            Modifier.fillMaxSize(),
            pageSize = PageSize.Fixed(larguraPagina),
            contentPadding = PaddingValues(horizontal = (maxWidth - larguraPagina) / 2),
            beyondViewportPageCount = 1,
            userScrollEnabled = !travada,
            key = { if (it == 0) 0L else ids[it - 1] },
        ) { pagina ->
            val peca = lista.getOrNull(pagina - 1)
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val longe = ((estado.currentPage - pagina) + estado.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        val e = 1f - 0.3f * longe
                        scaleX = e; scaleY = e
                        alpha = 1f - (if (travada) 0.85f else 0.55f) * longe
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !travada || pagina == estado.currentPage) {
                        if (pagina != estado.currentPage) {
                            vm.escolher(f, peca?.id)
                            escopo.launch { estado.animateScrollToPage(pagina) }
                        } else if (peca != null) aoAbrirPeca(peca.id)
                    }
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (peca != null) {
                    FotoPeca(peca.id, TipoImagem.RECORTE, 360,
                        Modifier.fillMaxSize().semantics { contentDescription = peca.nome })
                    seloDaPeca(peca)?.let { Text(it, Modifier.align(Alignment.TopEnd)) }
                } else {
                    Text(if (lista.isEmpty()) "Nenhuma peça aqui ainda" else "nenhuma", textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(f.nome, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp))
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape)
                .background(Cores.CremeClaro.copy(alpha = 0.85f))
                .clickable { vm.alternarTrava(f) }
                .semantics { contentDescription = (if (travada) "Destravar " else "Travar ") + f.nome }
                .padding(10.dp),
        ) { Text(if (travada) "🔒" else "🔓", Modifier.graphicsLayer { alpha = if (travada) 1f else 0.55f }) }
    }
}

/** Emoji de situação da peça (cesto, conserto, arquivada), ou null. */
fun seloDaPeca(p: Peca): String? = when {
    p.arquivada -> "📦"
    p.status == StatusPeca.CESTO -> "🧺"
    p.status == StatusPeca.CONSERTO -> "🪡"
    else -> null
}

@Composable
fun DialogoFileiras(vm: MontarViewModel, pecas: List<Peca>, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Quais fileiras mostrar?") },
        text = {
            FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fileira.entries.forEach { f ->
                    Chip("${f.nome} (${vm.daFileira(f, pecas).size})", f in vm.visiveis) { vm.alternarFileira(f) }
                }
            }
        },
        confirmButton = { TextButton(aoFechar) { Text("Pronto") } },
    )
}

/** [nomeAtual] = nome do look em edição, ou null se for novo. Nome vazio vira [sugestao]. */
@Composable
fun DialogoSalvarLook(
    nomeAtual: String?,
    sugestao: String,
    igualA: String?,
    aoFechar: () -> Unit,
    aoSalvar: (nome: String, comoNovo: Boolean) -> Unit,
) {
    var nome by remember { mutableStateOf(nomeAtual ?: "") }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(if (nomeAtual == null) "Salvar look" else "Salvar alterações") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(nome, { nome = it }, singleLine = true, label = { Text("Nome (opcional)") },
                    placeholder = { Text(sugestao) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                if (igualA != null) {
                    Text("Psiu: \"$igualA\" já tem exatamente essas peças.", style = MaterialTheme.typography.bodyMedium)
                }
                if (nomeAtual != null) {
                    TextButton({ aoSalvar(nome.trim().takeIf { it.isNotEmpty() && it != nomeAtual } ?: sugestao, true) }) {
                        Text("Salvar como look novo")
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ aoSalvar(nome.trim().ifEmpty { nomeAtual ?: sugestao }, false) }) { Text("Salvar") }
        },
        dismissButton = { TextButton(aoFechar) { Text("Cancelar") } },
    )
}

@Composable
fun MeusLooks(pecas: List<Peca>, looks: List<LookComPecas>, aoAbrirLook: (Long) -> Unit, modifier: Modifier) {
    if (looks.isEmpty()) {
        TelaVazia("🧥", "Nenhum look salvo", "Monte um na aba Montar ou deixe a sorte decidir por você.", modifier)
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(2), modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(looks, key = { it.look.id }) { l -> CartaoLook(l, pecas) { aoAbrirLook(l.look.id) } }
    }
}

@Composable
fun CartaoLook(l: LookComPecas, pecas: List<Peca>, modifier: Modifier = Modifier, aoClicar: () -> Unit) {
    val doLook = l.pecas(pecas)
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 16.dp, recuo = 3.dp, espessura = 1.dp)
            .clickable(onClick = aoClicar).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DesenhoLook(doLook, Modifier.fillMaxWidth())
        Text((doLook.mapNotNull(::seloDaPeca).distinct() + l.look.nome).joinToString(" "), maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

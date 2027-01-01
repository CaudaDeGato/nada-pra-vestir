@file:OptIn(ExperimentalLayoutApi::class)

package com.caudadegato.nadapravestir.ui

import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.dados.CATEGORIAS
import com.caudadegato.nadapravestir.dados.CorNomeada
import com.caudadegato.nadapravestir.dados.DE_TUDO
import com.caudadegato.nadapravestir.dados.agruparFamilias
import com.caudadegato.nadapravestir.dados.listaDeCores
import com.caudadegato.nadapravestir.dados.FamiliaCor
import com.caudadegato.nadapravestir.dados.Opcao
import com.caudadegato.nadapravestir.dados.OrigemPeca
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.TipoOpcao
import kotlinx.coroutines.launch

data class FormPeca(
    val nome: String = "",
    val categoria: String = CATEGORIAS.first(),
    val cores: List<CorNomeada> = emptyList(),
    val marca: String = "",
    val tamanho: String = "",
    val tags: List<String> = emptyList(),
    val preco: String = "",
    val observacoes: String = "",
    val tecido: String = "",
    val dataCompra: Long? = null,
    val localCompra: String = "",
    val origem: String = "",
    val lavagem: List<String> = emptyList(),
    val cuidados: String = "",
) {
    fun paraPeca(base: Peca? = null): Peca {
        val p = base ?: Peca(nome = "", categoria = "", cor = "", corHex = "")
        return p.copy(
            nome = nome.trim().ifEmpty { "$categoria ${cores.firstOrNull()?.nome?.lowercase() ?: ""}".trim() },
            categoria = categoria,
            cor = cores.joinToString(", ") { it.nome },
            corHex = cores.joinToString(",") { it.hex },
            marca = marca.trim(), tamanho = tamanho.trim(),
            tags = tags.joinToString(", "),
            preco = preco.replace(",", ".").trim().toDoubleOrNull(),
            observacoes = observacoes.trim(),
            tecido = tecido.trim(), dataCompra = dataCompra, localCompra = localCompra.trim(),
            origem = origem, lavagem = simbolosDaPeca(lavagem.joinToString(",")).joinToString(",") { it.codigo }, cuidados = cuidados.trim(),
        )
    }

    companion object {
        fun de(p: Peca) = FormPeca(
            nome = p.nome, categoria = p.categoria, cores = coresDaPeca(p),
            marca = p.marca, tamanho = p.tamanho,
            tags = p.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            preco = p.preco?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString().replace(".", ",") } ?: "",
            observacoes = p.observacoes,
            tecido = p.tecido, dataCompra = p.dataCompra, localCompra = p.localCompra, origem = p.origem,
            lavagem = simbolosDaPeca(p.lavagem).map { it.codigo }, cuidados = p.cuidados,
        )
    }
}

fun coresDaPeca(p: Peca): List<CorNomeada> = p.listaDeCores()

fun corDeHex(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

private const val MAX_CORES = 5

/** Máximo de tons dentro de uma família de cor. */
const val MAX_TONS = 10

/** Código novo e único para uma família de cor criada agora. */
fun novoCodigoFamilia() = "f" + System.currentTimeMillis()

private val maiuscula = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

@Composable
fun FormularioPeca(
    form: FormPeca,
    aoMudar: (FormPeca) -> Unit,
    modifier: Modifier = Modifier,
    /** Categoria, cores e tags começam abertas (peça nova) ou fechadas (edição). */
    basicoAberto: Boolean = false,
    /** Cor criada aqui já entra na peça? Numa peça salva não: ela só vai para a lista, e quem escolhe é o toque. */
    marcarCorNova: Boolean = false,
    /** Campo da foto da etiqueta (fica dentro de "Cuidados"). */
    etiqueta: (@Composable () -> Unit)? = null,
) {
    val dao = (LocalContext.current.applicationContext as NadaPraVestirApp).banco.pecas()
    val escopo = rememberCoroutineScope()
    val coresProprias by remember { dao.opcoes("cor") }.collectAsState(initial = emptyList())
    val tagsProprias by remember { dao.opcoes("tag") }.collectAsState(initial = emptyList())
    // null = fechado; "" = família nova; outro texto = código da família onde entra o tom novo
    var novaCor by remember { mutableStateOf<String?>(null) }
    var novaTag by remember { mutableStateOf(false) }
    var tagQueBrilha by remember { mutableStateOf<String?>(null) }
    var corQueBrilha by remember { mutableStateOf<String?>(null) }

    // O menu de tons fica aberto numa janelinha separada; ler sempre o formulário mais recente
    // evita que uma cor marcada "suma" ao marcar outra em seguida.
    val formAtual by rememberUpdatedState(form)
    val contexto = LocalContext.current
    fun alternarCor(c: CorNomeada) {
        val f = formAtual
        val tem = f.cores.any { it.nome == c.nome }
        if (!tem && f.cores.size >= MAX_CORES) {
            Toast.makeText(contexto, "Máximo de $MAX_CORES cores por peça", Toast.LENGTH_SHORT).show()
            return
        }
        aoMudar(f.copy(cores = if (tem) f.cores.filter { it.nome != c.nome } else f.cores + c))
    }
    fun alternarTag(t: String) {
        val f = formAtual
        aoMudar(f.copy(tags = if (t in f.tags) f.tags - t else f.tags + t))
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(form.nome, { aoMudar(form.copy(nome = it)) }, Modifier.fillMaxWidth(),
            label = { Text("Nome (opcional)") }, singleLine = true, keyboardOptions = maiuscula)

        SecaoDobravel("Categoria", form.categoria, abertaInicial = basicoAberto) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CATEGORIAS.forEach { c -> Chip(c, form.categoria == c) { aoMudar(form.copy(categoria = c)) } }
            }
        }

        SecaoDobravel("Cores (até $MAX_CORES)", form.cores.joinToString(" · ") { it.nome }.ifEmpty { "Nenhuma cor escolhida" }, abertaInicial = basicoAberto) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                agruparFamilias(coresProprias).forEach { linhas ->
                    val fam = FamiliaCor(linhas.first().nome, linhas.map { CorNomeada(it.nome, it.hex) })
                    val codigo = linhas.first().familia
                    key(codigo) {
                        ChipFamilia(fam, form.cores, ::alternarCor,
                            modifier = Modifier.brilhar(fam.tons.any { it.nome == corQueBrilha }),
                            aoAdicionarTom = if (fam.tons.size < MAX_TONS) ({ novaCor = codigo }) else null)
                    }
                }
                Chip(DE_TUDO.nome, form.cores.any { it.nome == DE_TUDO.nome }, { Bolinha(DE_TUDO.hex) }) { alternarCor(DE_TUDO) }
                // Cores que a peça já tem mas não estão em nenhuma lista (ex.: cor apagada)
                val conhecidas = coresProprias.map { it.nome } + DE_TUDO.nome
                form.cores.filter { it.nome !in conhecidas }.forEach { c ->
                    Chip(c.nome, true, { Bolinha(c.hex) }) { alternarCor(c) }
                }
                ChipPicotado("+ adicionar cor") { novaCor = "" }
            }
        }

        SecaoDobravel("Tags", form.tags.sortedWith(ordemAlfabetica).joinToString(" · ").ifEmpty { "Nenhuma tag escolhida" }, abertaInicial = basicoAberto) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val todas = (tagsProprias.map { it.nome } + form.tags).distinct().sortedWith(ordemAlfabetica)
                todas.forEach { t ->
                    key(t) { Chip(t, t in form.tags, modifier = Modifier.brilhar(t == tagQueBrilha)) { alternarTag(t) } }
                }
                ChipPicotado("+ adicionar tag") { novaTag = true }
            }
        }

        val resumoDetalhes = listOf(form.marca, form.tamanho, form.tecido,
            form.preco.takeIf { it.isNotBlank() }?.let { "R$ $it" } ?: "",
            form.origem.takeIf { it.isNotEmpty() }?.let { OrigemPeca.nome(it) } ?: "",
        ).filter { it.isNotBlank() }.joinToString(" · ")
        SecaoDobravel("Mais detalhes", resumoDetalhes.ifEmpty { "Marca, tamanho, preço, tecido, compra…" }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(form.marca, { aoMudar(form.copy(marca = it)) }, Modifier.weight(1f),
                    label = { Text("Marca") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(form.tamanho, { aoMudar(form.copy(tamanho = it)) }, Modifier.weight(0.6f),
                    label = { Text("Tamanho") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            }
            OutlinedTextField(form.preco, { aoMudar(form.copy(preco = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Preço (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

            OutlinedTextField(form.tecido, { aoMudar(form.copy(tecido = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Tecido") }, placeholder = { Text("Ex.: 100% algodão") }, singleLine = true, keyboardOptions = maiuscula)
            CampoData("Data da compra", form.dataCompra, { aoMudar(formAtual.copy(dataCompra = it)) }, Modifier.fillMaxWidth())
            OutlinedTextField(form.localCompra, { aoMudar(form.copy(localCompra = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Onde comprei") }, placeholder = { Text("Loja, site, brechó…") }, singleLine = true, keyboardOptions = maiuscula)
            Text("Origem", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Não definido", form.origem.isEmpty()) { aoMudar(form.copy(origem = "")) }
                OrigemPeca.OPCOES.forEach { (codigo, nome) ->
                    Chip(nome, form.origem == codigo) { aoMudar(form.copy(origem = if (form.origem == codigo) "" else codigo)) }
                }
            }
            OutlinedTextField(form.observacoes, { aoMudar(form.copy(observacoes = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Observações") }, minLines = 2, keyboardOptions = maiuscula)
        }

        val resumoCuidados = (simbolosDaPeca(form.lavagem.joinToString(",")).map { it.legenda } +
            listOf(form.cuidados).filter { it.isNotBlank() }).joinToString(" · ")
        SecaoDobravel("Cuidados e lavagem", resumoCuidados.ifEmpty { "Símbolos da etiqueta, foto e dicas" }) {
            Text("Toque nos símbolos que aparecem na etiqueta:", style = MaterialTheme.typography.bodyMedium)
            SeletorLavagem(form.lavagem) { aoMudar(formAtual.copy(lavagem = it)) }
            etiqueta?.invoke()
            OutlinedTextField(form.cuidados, { aoMudar(form.copy(cuidados = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Observações de cuidado") }, placeholder = { Text("Ex.: lavar do avesso, separar das brancas") },
                minLines = 2, keyboardOptions = maiuscula)
        }
    }

    novaCor?.let { familia ->
        DialogoNovaCor(aoFechar = { novaCor = null },
            nomeRepetido = { n -> coresProprias.any { it.nome.equals(n, ignoreCase = true) } }) { nome, hex ->
            novaCor = null
            val ordem = (coresProprias.maxOfOrNull { it.ordem } ?: 0) + 1
            val codigo = familia.ifEmpty { novoCodigoFamilia() }
            escopo.launch { dao.criarCor(Opcao(tipo = TipoOpcao.COR, nome = nome, hex = hex, familia = codigo, ordem = ordem)) }
            // Se a peça tinha uma cor apagada com esse mesmo nome, a antiga sai.
            val semAntiga = formAtual.cores.filterNot { it.nome.equals(nome, ignoreCase = true) }
            val marcar = marcarCorNova && semAntiga.size < MAX_CORES
            if (marcar) aoMudar(formAtual.copy(cores = semAntiga + CorNomeada(nome, hex)))
            else {
                if (semAntiga.size != formAtual.cores.size) aoMudar(formAtual.copy(cores = semAntiga))
                Toast.makeText(contexto, "Cor criada! Toque nela se quiser usar nesta peça", Toast.LENGTH_SHORT).show()
            }
            corQueBrilha = nome
        }
    }
    if (novaTag) {
        DialogoNovaTag(aoFechar = { novaTag = false }) { nome ->
            novaTag = false
            val existe = tagsProprias.any { it.nome == nome }
            val ordem = (tagsProprias.maxOfOrNull { it.ordem } ?: 0) + 1
            if (!existe) escopo.launch { dao.inserirOpcao(Opcao(tipo = "tag", nome = nome, ordem = ordem)) }
            if (nome !in form.tags) aoMudar(form.copy(tags = form.tags + nome))
            tagQueBrilha = nome
        }
    }
}

private val formaChip = RoundedCornerShape(10.dp)

/** Botãozinho de opção no estilo do app (marcado = mostarda). */
@Composable
fun Chip(texto: String, marcado: Boolean, icone: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    Row(
        modifier
            .height(34.dp)
            .clip(formaChip)
            .background(if (marcado) Cores.Mostarda else Cores.CremeClaro)
            .border(1.dp, if (marcado) Cores.Tinta.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant, formaChip)
            .clickable(onClick = aoTocar)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icone?.invoke()
        Text(texto, style = MaterialTheme.typography.labelMedium)
    }
}

/** Chip com borda picotada, para criar uma opção nova. */
@Composable
fun ChipPicotado(texto: String, aoTocar: () -> Unit) {
    val corBorda = Cores.Tinta.copy(alpha = 0.55f)
    Box(
        Modifier
            .height(34.dp)
            .clip(formaChip)
            .drawBehind {
                val r = 10.dp.toPx()
                drawRoundRect(corBorda, cornerRadius = CornerRadius(r),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
            }
            .clickable(onClick = aoTocar)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = MaterialTheme.typography.labelMedium) }
}

/** Família de cor: tocar no nome marca o tom principal; a setinha abre os outros tons. */
@Composable
private fun ChipFamilia(
    fam: FamiliaCor,
    selecionadas: List<CorNomeada>,
    alternar: (CorNomeada) -> Unit,
    modifier: Modifier = Modifier,
    aoAdicionarTom: (() -> Unit)? = null,
) {
    val marcadasAqui = fam.tons.filter { t -> selecionadas.any { it.nome == t.nome } }
    val marcado = marcadasAqui.isNotEmpty()
    var menu by remember { mutableStateOf(false) }
    val temMenu = fam.tons.size > 1 || aoAdicionarTom != null
    Box(modifier) {
        Row(
            Modifier
                .height(34.dp)
                .clip(formaChip)
                .background(if (marcado) Cores.Mostarda else Cores.CremeClaro)
                .border(1.dp, if (marcado) Cores.Tinta.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant, formaChip),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                // Sem tom marcado: marca o principal. Com algum tom já marcado: abre o menu.
                Modifier.clickable { if (marcado && temMenu) menu = true else alternar(fam.tons.first()) }.padding(start = 10.dp, end = 6.dp).height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                marcadasAqui.ifEmpty { listOf(fam.tons.first()) }.forEach { Bolinha(it.hex) }
                Text(
                    if (marcado) marcadasAqui.joinToString(", ") { it.nome } else fam.nome,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (temMenu) {
                Box(Modifier.width(1.dp).height(20.dp).background(Cores.Tinta.copy(alpha = 0.25f)))
                Box(Modifier.clickable { menu = true }.padding(horizontal = 8.dp).height(34.dp), contentAlignment = Alignment.Center) {
                    Text("▾", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        DropdownMenu(menu, { menu = false }) {
            fam.tons.forEach { t ->
                val sel = selecionadas.any { it.nome == t.nome }
                DropdownMenuItem(
                    text = { Text(t.nome) },
                    leadingIcon = { Bolinha(t.hex, tamanho = 20) },
                    onClick = { alternar(t) },
                    modifier = if (sel) Modifier.background(Cores.Mostarda) else Modifier,
                )
            }
            if (aoAdicionarTom != null) {
                DropdownMenuItem(
                    text = { Text("+ adicionar cor") },
                    onClick = { menu = false; aoAdicionarTom() },
                )
            }
        }
    }
}

@Composable
private fun DialogoNovaTag(aoFechar: () -> Unit, aoSalvar: (String) -> Unit) {
    var nome by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Nova tag") },
        text = {
            OutlinedTextField(nome, { nome = it.replace(",", "") }, singleLine = true,
                label = { Text("Nome da tag") }, keyboardOptions = maiuscula)
        },
        confirmButton = { TextButton({ aoSalvar(nome.trim()) }, enabled = nome.isNotBlank()) { Text("Adicionar") } },
        dismissButton = { TextButton(aoFechar) { Text("Cancelar") } },
    )
}

/** Bolinha de cor. hex "*" = De tudo um pouco (arco-íris). */
@Composable
fun Bolinha(hex: String, tamanho: Int = 16) {
    val m = Modifier.size(tamanho.dp)
    Box(
        (if (hex == "*") m.background(Brush.sweepGradient(Cores.Abas + Cores.Abas.first()), CircleShape)
        else m.background(corDeHex(hex), CircleShape))
            .border(1.dp, Cores.Tinta.copy(alpha = 0.35f), CircleShape)
    )
}

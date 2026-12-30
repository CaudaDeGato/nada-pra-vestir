package com.caudadegato.nadapravestir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.dados.CATEGORIAS
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.dados.StatusPeca
import com.caudadegato.nadapravestir.dados.TipoImagem
import java.text.Normalizer

private fun semAcento(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

@Composable
fun TelaGuardaRoupa(
    pecas: List<Peca>,
    aoAbrirPeca: (Long) -> Unit,
    aoUsarCamera: () -> Unit,
    aoUsarGaleria: () -> Unit,
) {
    var busca by rememberSaveable { mutableStateOf("") }
    var categoria by rememberSaveable { mutableStateOf<String?>(null) }
    // null = no guarda-roupa (sem arquivadas); "cesto", "conserto" ou "arquivadas"
    var situacao by rememberSaveable { mutableStateOf<String?>(null) }
    var menuAberto by remember { mutableStateOf(false) }

    val termo = semAcento(busca.trim())
    val ativas = pecas.filter { !it.arquivada }
    val daSituacao = when (situacao) {
        null -> ativas
        "arquivadas" -> pecas.filter { it.arquivada }
        else -> ativas.filter { it.status == situacao }
    }
    val filtradas = daSituacao.filter { p ->
        (categoria == null || p.categoria == categoria) &&
            (termo.isEmpty() || semAcento("${p.nome} ${p.marca} ${p.cor} ${p.tags} ${p.categoria} ${p.observacoes}").contains(termo))
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text("Guarda-roupa", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
            Text(
                when (ativas.size) { 0 -> "nenhuma peça ainda"; 1 -> "1 peça"; else -> "${ativas.size} peças" } +
                    (pecas.count { it.arquivada }.let { if (it > 0) " · $it arquivada(s)" else "" }),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            OutlinedTextField(
                busca, { busca = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("🔍  Buscar por nome, marca, cor, tag…") }, singleLine = true,
                shape = RoundedCornerShape(20.dp),
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(categoria == null, { categoria = null }, { Text("Todas") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Cores.Mostarda))
                }
                items(CATEGORIAS) { c ->
                    val qtd = daSituacao.count { it.categoria == c }
                    FilterChip(categoria == c, { categoria = if (categoria == c) null else c },
                        { Text(if (qtd > 0) "$c ($qtd)" else c) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Cores.Mostarda))
                }
            }

            val situacoes = listOf(
                StatusPeca.CESTO to "🧺 No cesto", StatusPeca.CONSERTO to "🪡 No conserto", "arquivadas" to "📦 Arquivadas",
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(situacoes) { (chave, rotulo) ->
                    val qtd = if (chave == "arquivadas") pecas.count { it.arquivada } else ativas.count { it.status == chave }
                    FilterChip(situacao == chave, { situacao = if (situacao == chave) null else chave },
                        { Text("$rotulo ($qtd)") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Cores.VerdeAgua.copy(alpha = 0.5f)))
                }
            }

            if (pecas.isEmpty()) {
                TelaVazia("🪑", "Literalmente nada pra vestir!",
                    "Seu guarda-roupa ainda está vazio. Toque no + para adicionar a primeira peça.",
                    Modifier.weight(1f))
            } else if (filtradas.isEmpty()) {
                TelaVazia("🧐", "Nada por aqui", "Nenhuma peça combina com essa busca.", Modifier.weight(1f))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtradas, key = { it.id }) { p -> CartaoPeca(p) { aoAbrirPeca(p.id) } }
                }
            }
        }

        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            BotaoRetalho("+  Peça", cor = Cores.Coral, forma = CutCornerShape(topEnd = 14.dp, bottomStart = 4.dp, topStart = 4.dp, bottomEnd = 4.dp)) {
                menuAberto = true
            }
            DropdownMenu(menuAberto, { menuAberto = false }) {
                DropdownMenuItem({ Text("📷  Tirar foto") }, { menuAberto = false; aoUsarCamera() })
                DropdownMenuItem({ Text("🖼️  Escolher da galeria (várias)") }, { menuAberto = false; aoUsarGaleria() })
            }
        }
    }
}

@Composable
private fun CartaoPeca(p: Peca, aoClicar: () -> Unit) {
    val forma = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .clip(forma)
            .background(Cores.CremeClaro)
            .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 14.dp, recuo = 3.dp, espessura = 1.dp)
            .clickable(onClick = aoClicar)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            FotoPeca(p.id, TipoImagem.RECORTE, 360, Modifier.fillMaxWidth().aspectRatio(1f))
            seloDaPeca(p)?.let { Text(it, Modifier.align(Alignment.TopEnd)) }
        }
        Text(p.nome, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp))
    }
}

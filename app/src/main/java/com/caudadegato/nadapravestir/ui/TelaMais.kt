package com.caudadegato.nadapravestir.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.exportar.Exportador
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelaMais(aoAbrirConfiguracoes: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as NadaPraVestirApp
    val escopo = rememberCoroutineScope()
    var exportando by remember { mutableStateOf(false) }

    val escolherDestino = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exportando = true
        escopo.launch {
            val msg = try {
                val n = Exportador.exportarTudo(context, app.banco, uri)
                "Pronto! $n peça(s) exportada(s) 🎉"
            } catch (e: Exception) {
                "Deu ruim na exportação: ${e.message}"
            }
            exportando = false
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Mais", style = MaterialTheme.typography.titleLarge)

        BotaoRetalho("⚙️  Configurações (tema, tags e cores)", Modifier.fillMaxWidth(), cor = Cores.Lilas,
            onClick = aoAbrirConfiguracoes)

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cores.CremeClaro)
                .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 18.dp).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("📦 Backup e exportar", style = MaterialTheme.typography.titleMedium)
            Text(
                "\"Exportar tudo\" cria um arquivo ZIP com todas as fotos (WebP), os dados em JSON e em planilha (CSV) " +
                    "e uma cópia do banco. Dá pra guardar no Google Drive, no computador ou onde quiser.",
                style = MaterialTheme.typography.bodyMedium,
            )
            BotaoRetalho(if (exportando) "Exportando…" else "Exportar tudo", Modifier.fillMaxWidth(),
                cor = Cores.Rosa, habilitado = !exportando) {
                val data = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                escolherDestino.launch("nada-pra-vestir-$data.zip")
            }
            Text("\"Importar dados\" lê esse ZIP e põe tudo de volta: peças, fotos, looks, calendário, selfies e configurações.",
                style = MaterialTheme.typography.bodyMedium)
            BotaoImportar(habilitado = !exportando)
            Text("Backup automático no Google Drive: chega numa próxima versão.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cores.CremeClaro)
                .pesponto(Cores.Tinta.copy(alpha = 0.25f), raio = 18.dp).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("🧵 Em breve por aqui", style = MaterialTheme.typography.titleMedium)
            listOf("Estatísticas", "Lista de desejos", "Minhas medidas", "Coleções").forEach {
                Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

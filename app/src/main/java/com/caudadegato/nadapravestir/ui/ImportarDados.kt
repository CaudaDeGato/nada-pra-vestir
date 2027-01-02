package com.caudadegato.nadapravestir.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.caudadegato.nadapravestir.MainActivity
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.exportar.ErroDeImportacao
import com.caudadegato.nadapravestir.exportar.Importador
import com.caudadegato.nadapravestir.exportar.Preparado
import com.caudadegato.nadapravestir.lembrete.Lembrete
import kotlinx.coroutines.launch

private sealed interface Passo {
    data class Ocupado(val texto: String) : Passo
    data class Confirmar(val p: Preparado) : Passo
    data class Pronto(val p: Preparado) : Passo
    data class Erro(val texto: String) : Passo
}

/** Abre o app de novo do começo: as telas abertas ainda apontam para as peças de antes. */
private fun recomecar(c: Context) {
    c.startActivity(Intent.makeRestartActivityTask(Intent(c, MainActivity::class.java).component))
    (c as? Activity)?.finish()
}

@Composable
fun BotaoImportar(habilitado: Boolean) {
    val contexto = LocalContext.current
    val banco = (contexto.applicationContext as NadaPraVestirApp).banco
    val escopo = rememberCoroutineScope()
    var passo by remember { mutableStateOf<Passo?>(null) }

    fun tentar(espera: String, bloco: suspend () -> Passo) {
        passo = Passo.Ocupado(espera)
        escopo.launch {
            passo = try { bloco() } catch (e: Exception) {
                Passo.Erro(if (e is ErroDeImportacao) e.message!! else "Erro inesperado: ${e.message}")
            }
        }
    }

    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) tentar("Conferindo o arquivo…") { Passo.Confirmar(Importador.preparar(contexto, banco, uri)) }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recomecar(contexto) }

    BotaoRetalho("Importar dados", Modifier.fillMaxWidth(), cor = Cores.VerdeAgua, habilitado = habilitado && passo == null) {
        escolher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
    }

    when (val atual = passo) {
        null -> {}
        is Passo.Ocupado -> AlertDialog(onDismissRequest = {}, confirmButton = {},
            title = { Text(atual.texto) }, text = { Text("Não feche o app. Com muitas fotos, pode demorar um pouco.") })
        is Passo.Confirmar -> {
            fun cancelar() { passo = null; Importador.descartar(contexto) }
            AlertDialog(onDismissRequest = ::cancelar,
                title = { Text(if (atual.p.noApp.vazio) "Importar estes dados?" else "Trocar tudo que está no app?") },
                text = {
                    Text(buildString {
                        append("No arquivo:\n${atual.p.noZip}")
                        if (atual.p.selfiesFaltando > 0) append("\n\n⚠️ Não vieram no arquivo as fotos de ${atual.p.selfiesFaltando} selfie(s).")
                        if (!atual.p.noApp.vazio) append("\n\nIsto será apagado do app:\n${atual.p.noApp}")
                    })
                },
                confirmButton = {
                    TextButton({ tentar("Importando…") { Importador.aplicar(contexto, banco); Passo.Pronto(atual.p) } }) {
                        Text(if (atual.p.noApp.vazio) "Importar" else "Apagar e importar")
                    }
                },
                dismissButton = { TextButton(::cancelar) { Text("Cancelar") } })
        }
        is Passo.Pronto -> AlertDialog(onDismissRequest = {},
            title = { Text("Pronto, tudo aqui! 🎉") }, text = { Text(atual.p.noZip.toString()) },
            confirmButton = {
                TextButton({
                    // O lembrete veio ligado, mas a permissão de notificar é de cada instalação.
                    if (Build.VERSION.SDK_INT >= 33 && Lembrete.ligado(contexto) && !Lembrete.temPermissao(contexto))
                        pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else recomecar(contexto)
                }) { Text("Ver meu guarda-roupa") }
            })
        is Passo.Erro -> AlertDialog(onDismissRequest = { passo = null },
            title = { Text("Não deu para importar") }, text = { Text("${atual.texto}\n\nNada mudou no app.") },
            confirmButton = { TextButton({ passo = null }) { Text("Entendi") } })
    }
}

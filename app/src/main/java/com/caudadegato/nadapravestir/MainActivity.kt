package com.caudadegato.nadapravestir

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.caudadegato.nadapravestir.lembrete.Lembrete
import com.caudadegato.nadapravestir.ui.App
import com.caudadegato.nadapravestir.ui.Cores
import com.caudadegato.nadapravestir.ui.TemaNadaPraVestir

class MainActivity : ComponentActivity() {
    /** Dia que o lembrete pediu para abrir ("2027-01-31"), ou null. */
    private var diaPedido by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(0x00000000, 0x00000000),
            navigationBarStyle = SystemBarStyle.dark(0xFF2A2338.toInt()),
        )
        super.onCreate(savedInstanceState)
        Cores.carregar(this)
        // Ao recriar a tela (ex.: girar o celular) ou reabrir pelos recentes, o pedido antigo não vale mais.
        val antigo = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!antigo) diaPedido = intent.getStringExtra(Lembrete.EXTRA_DIA)
        setContent { TemaNadaPraVestir { App(diaPedido) { diaPedido = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Lembrete.EXTRA_DIA)?.let { diaPedido = it }
    }
}

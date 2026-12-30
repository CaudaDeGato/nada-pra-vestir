package com.caudadegato.nadapravestir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.caudadegato.nadapravestir.ui.App
import com.caudadegato.nadapravestir.ui.TemaNadaPraVestir

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(0x00000000, 0x00000000),
            navigationBarStyle = SystemBarStyle.dark(0xFF2A2338.toInt()),
        )
        super.onCreate(savedInstanceState)
        com.caudadegato.nadapravestir.ui.Cores.carregar(this)
        setContent { TemaNadaPraVestir { App() } }
    }
}

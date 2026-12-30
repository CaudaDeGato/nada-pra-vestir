package com.caudadegato.nadapravestir

import android.app.Application
import com.caudadegato.nadapravestir.dados.BancoDeDados

class NadaPraVestirApp : Application() {
    val banco: BancoDeDados by lazy { BancoDeDados.abrir(this) }
}

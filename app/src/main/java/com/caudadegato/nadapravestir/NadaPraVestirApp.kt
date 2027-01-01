package com.caudadegato.nadapravestir

import android.app.Application
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.lembrete.Lembrete

class NadaPraVestirApp : Application() {
    val banco: BancoDeDados by lazy { BancoDeDados.abrir(this) }

    override fun onCreate() {
        super.onCreate()
        Lembrete.agendar(this)
    }
}

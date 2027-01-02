package com.caudadegato.nadapravestir.exportar

import android.content.Context
import org.json.JSONObject

/** As escolhas de Configurações (tema, lembrete, visão do calendário, fileiras), que ficam fora do banco. */
object Configuracoes {
    private fun prefs(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun paraJson(c: Context): String = JSONObject().apply {
        prefs(c).all.toSortedMap().forEach { (chave, valor) -> put(chave, valor) }
    }.toString(2)

    fun trocarPor(c: Context, json: JSONObject) {
        prefs(c).edit().clear().apply {
            for (chave in json.keys()) when (val valor = json.get(chave)) {
                is Boolean -> putBoolean(chave, valor)
                is Int -> putInt(chave, valor)
                is String -> putString(chave, valor)
            }
        }.apply()
    }
}

package com.caudadegato.nadapravestir.lembrete

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.caudadegato.nadapravestir.MainActivity
import com.caudadegato.nadapravestir.NadaPraVestirApp
import com.caudadegato.nadapravestir.R
import com.caudadegato.nadapravestir.dados.RegistroComPecas
import com.caudadegato.nadapravestir.dados.Situacao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** O que o lembrete vai dizer. [confirmar] = look planejado que o botão "Vesti esse" confirma. */
data class Aviso(val titulo: String, val texto: String, val confirmar: Long?, val pendentes: Int)

/** Monta o aviso do dia, ou null se não há nada para perguntar. [pendentes] = planejados de dias passados sem resposta. */
fun avisoDoDia(doDia: List<RegistroComPecas>, pendentes: Int): Aviso? {
    val planejados = doDia.filter { !it.registro.usado }
    val atrasados = when (pendentes) {
        0 -> ""
        1 -> "Tem também 1 look de outro dia esperando resposta."
        else -> "Tem também $pendentes looks de outros dias esperando resposta."
    }
    fun texto(s: String) = listOf(s, atrasados).filter { it.isNotEmpty() }.joinToString(" ")
    return when {
        planejados.size == 1 -> {
            val r = planejados.single().registro
            Aviso(if (r.nome.isEmpty()) "Foi com o look planejado mesmo?" else "Foi de \"${r.nome}\" mesmo?",
                texto("Confirme pra contar nos usos."), r.id, pendentes)
        }
        planejados.size > 1 -> Aviso("Vestiu os looks planejados?", texto("Confirme quais você usou hoje."), null, pendentes)
        doDia.isEmpty() -> Aviso("O que você vestiu hoje?", texto("Registre o look do dia antes que você esqueça."), null, pendentes)
        pendentes > 0 -> Aviso("Usou ou não usou?", if (pendentes == 1) "1 look planejado está esperando resposta."
            else "$pendentes looks planejados estão esperando resposta.", null, pendentes)
        else -> null
    }
}

/** Lembrete diário para registrar o look. Ligado e com horário escolhido em Configurações. */
object Lembrete {
    const val EXTRA_DIA = "abrirDia"
    const val EXTRA_REGISTRO = "registro"
    const val ACAO_TOCAR = "com.caudadegato.nadapravestir.LEMBRETE"
    const val ACAO_VESTI = "com.caudadegato.nadapravestir.VESTI_ESSE"
    private const val CANAL = "lembrete-diario"
    private const val NOTIFICACAO = 1
    private const val PADRAO = 21 * 60

    private fun prefs(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)
    fun ligado(c: Context) = prefs(c).getBoolean("lembrete_ligado", false)
    /** Horário em minutos desde a meia-noite. */
    fun minutos(c: Context) = prefs(c).getInt("lembrete_minutos", PADRAO)

    fun configurar(c: Context, ligado: Boolean, minutos: Int) {
        prefs(c).edit().putBoolean("lembrete_ligado", ligado).putInt("lembrete_minutos", minutos).apply()
        agendar(c)
    }

    fun temPermissao(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** A próxima vez que o relógio marca [minutos], sempre depois de [agora]. */
    fun proximo(agora: LocalDateTime, minutos: Int): LocalDateTime {
        val deHoje = agora.toLocalDate().atTime(minutos / 60, minutos % 60)
        return if (deHoje > agora) deHoje else deHoje.plusDays(1)
    }

    /** Marca (ou desmarca) o próximo lembrete. Pode ser chamado quantas vezes for: só existe um. */
    fun agendar(c: Context) {
        val alarmes = c.getSystemService(AlarmManager::class.java)
        val quando = proximo(LocalDateTime.now(), minutos(c))
        val intencao = PendingIntent.getBroadcast(c, 0,
            // O dia vai junto: se o aviso atrasar para depois da meia-noite, ainda pergunta do dia certo.
            Intent(c, ReceptorLembrete::class.java).setAction(ACAO_TOCAR).putExtra(EXTRA_DIA, quando.toLocalDate().toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (ligado(c)) {
            alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intencao)
        } else {
            alarmes.cancel(intencao)
        }
    }

    suspend fun mostrar(c: Context, dia: String) {
        if (!ligado(c) || !temPermissao(c)) return
        val dao = (c.applicationContext as NadaPraVestirApp).banco.calendario()
        val aviso = avisoDoDia(dao.doDia(dia), dao.contarPendentes(dia)) ?: return
        val central = c.getSystemService(NotificationManager::class.java)
        central.createNotificationChannel(NotificationChannel(CANAL, "Lembrete diário", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Pergunta o que você vestiu no dia" })
        val abrir = PendingIntent.getActivity(c, 1,
            Intent(c, MainActivity::class.java).putExtra(EXTRA_DIA, dia)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notificacao = Notification.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_lembrete)
            .setColor(c.getColor(R.color.coral))
            .setContentTitle(aviso.titulo)
            .setContentText(aviso.texto)
            .setStyle(Notification.BigTextStyle().bigText(aviso.texto))
            .setContentIntent(abrir)
            .setAutoCancel(true)
        if (aviso.confirmar != null) {
            val vesti = PendingIntent.getBroadcast(c, 2,
                Intent(c, ReceptorLembrete::class.java).setAction(ACAO_VESTI).putExtra(EXTRA_REGISTRO, aviso.confirmar),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            notificacao.addAction(Notification.Action.Builder(null, "Vesti esse", vesti).build())
            notificacao.addAction(Notification.Action.Builder(null, "Mudei de ideia", abrir).build())
        }
        central.notify(NOTIFICACAO, notificacao.build())
    }

    suspend fun confirmar(c: Context, registroId: Long) {
        (c.applicationContext as NadaPraVestirApp).banco.calendario().mudarSituacao(registroId, Situacao.USADO)
        apagarAviso(c)
    }

    fun apagarAviso(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(NOTIFICACAO)
}

/** Recebe o horário do lembrete, o botão "Vesti esse" e os avisos do sistema (celular ligou, app atualizou, hora mudou). */
class ReceptorLembrete : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val fim = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Lembrete.ACAO_TOCAR -> {
                        Lembrete.agendar(c) // o de amanhã
                        Lembrete.mostrar(c, intent.getStringExtra(Lembrete.EXTRA_DIA) ?: LocalDate.now().toString())
                    }
                    Lembrete.ACAO_VESTI -> Lembrete.confirmar(c, intent.getLongExtra(Lembrete.EXTRA_REGISTRO, 0))
                    else -> Lembrete.agendar(c)
                }
            } finally {
                fim.finish()
            }
        }
    }
}

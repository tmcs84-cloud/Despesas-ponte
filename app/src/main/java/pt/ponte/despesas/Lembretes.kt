package pt.ponte.despesas

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Lembretes das leituras:
 *  - luz: até dia 1 → avisa no dia 1 e nos dois dias antes (ex.: 30, 31 e 1);
 *  - água: até dia 24 → avisa nos dias 22, 23 e 24.
 * Internet não tem lembrete.
 * A notificação só sai quando carregas em "Já enviei" (ou quando acaba o prazo).
 */
object Lembretes {
    const val CANAL = "lembretes_leituras"
    private const val HORA = 10 // hora a que aparece a notificação
    const val ACAO_ALARME = "pt.ponte.despesas.LEMBRETE"
    const val ACAO_JA_ENVIEI = "pt.ponte.despesas.JA_ENVIEI"

    data class Lembrete(val tipo: String, val titulo: String, val texto: String, val ciclo: String)

    /** Lembretes que se aplicam a este dia. */
    fun doDia(d: LocalDate): List<Lembrete> {
        val r = mutableListOf<Lembrete>()
        val ultimo = d.lengthOfMonth()
        // Luz: dia 1, ou os dois últimos dias do mês (que antecedem o dia 1).
        val prazoLuz: LocalDate? = when {
            d.dayOfMonth == 1 -> d
            d.dayOfMonth >= ultimo - 1 -> d.plusMonths(1).withDayOfMonth(1)
            else -> null
        }
        if (prazoLuz != null) {
            val falta = java.time.temporal.ChronoUnit.DAYS.between(d, prazoLuz)
            val quando = when (falta) { 0L -> "hoje"; 1L -> "amanhã"; else -> "até dia 1 (faltam $falta dias)" }
            r += Lembrete("luz", "💡 Enviar a leitura da luz",
                "Tens de enviar a leitura da luz $quando.", "luz-$prazoLuz")
        }
        // Água: dias 22, 23 e 24.
        if (d.dayOfMonth in 22..24) {
            val falta = 24 - d.dayOfMonth
            val quando = when (falta) { 0 -> "hoje"; 1 -> "amanhã"; else -> "até dia 24 (faltam $falta dias)" }
            r += Lembrete("agua", "💧 Enviar a leitura da água",
                "Tens de enviar a leitura da água $quando.", "agua-${d.year}-${d.monthValue}")
        }
        return r
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lembretes", Context.MODE_PRIVATE)

    fun jaEnviado(ctx: Context, l: Lembrete) = prefs(ctx).getBoolean(l.ciclo, false)

    /** Lembretes de hoje que ainda não marcaste como enviados. */
    fun pendentesHoje(ctx: Context) = doDia(LocalDate.now()).filterNot { jaEnviado(ctx, it) }

    fun marcarEnviado(ctx: Context, tipo: String) {
        doDia(LocalDate.now()).filter { it.tipo == tipo }.forEach { prefs(ctx).edit().putBoolean(it.ciclo, true).apply() }
        NotificationManagerCompat.from(ctx).cancel(idNotif(tipo))
    }

    private fun idNotif(tipo: String) = if (tipo == "luz") 1001 else 1002

    private fun criarCanal(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val c = NotificationChannel(CANAL, "Leituras dos contadores", NotificationManager.IMPORTANCE_HIGH)
            c.description = "Lembretes para enviar a leitura da luz e da água"
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(c)
        }
    }

    /** Mostra as notificações de hoje (e tira as que já não se aplicam). */
    fun mostrar(ctx: Context) {
        criarCanal(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val pend = pendentesHoje(ctx)
        listOf("luz", "agua").forEach { t -> if (pend.none { it.tipo == t }) nm.cancel(idNotif(t)) }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        pend.forEach { l ->
            val jaEnviei = PendingIntent.getBroadcast(
                ctx, idNotif(l.tipo),
                Intent(ctx, LembreteReceiver::class.java).setAction(ACAO_JA_ENVIEI).putExtra("tipo", l.tipo),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(if (l.tipo == "luz") R.drawable.ic_notif_luz else R.drawable.ic_notif_agua)
                .setColor(if (l.tipo == "luz") 0xFFD08A00.toInt() else 0xFF1C6FB5.toInt())
                .setContentTitle(l.titulo)
                .setContentText(l.texto)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(abrir)
                .setAutoCancel(false)
                .setOngoing(true)
                .addAction(0, "Já enviei", jaEnviei)
                .build()
            try { nm.notify(idNotif(l.tipo), n) } catch (_: SecurityException) {}
        }
    }

    /** Marca o próximo alarme (todos os dias às 10h). */
    fun agendar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val agora = LocalDateTime.now()
        var proximo = agora.toLocalDate().atTime(HORA, 0)
        if (!proximo.isAfter(agora)) proximo = proximo.plusDays(1)
        val ms = proximo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, LembreteReceiver::class.java).setAction(ACAO_ALARME),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    /** Ao abrir a aplicação: agenda o alarme e, se já passou das 10h, mostra logo o de hoje. */
    fun iniciar(ctx: Context) {
        agendar(ctx)
        if (LocalDateTime.now().hour >= HORA) mostrar(ctx)
    }
}

class LembreteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Lembretes.ACAO_JA_ENVIEI -> Lembretes.marcarEnviado(ctx, intent.getStringExtra("tipo") ?: return)
            else -> { // alarme diário, telemóvel ligado, ou aplicação atualizada
                Lembretes.mostrar(ctx)
                Lembretes.agendar(ctx)
            }
        }
    }
}

/** Muda quando é preciso redesenhar o aviso dos lembretes no ecrã. */
var lembretesVersao by androidx.compose.runtime.mutableIntStateOf(0)

package pt.onossobairro.al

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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Alertas das reservas: no dia da entrada e nos 4 dias antes.
 *  - Na aplicação: sininho com o número de alertas e um sininho em cada reserva.
 *  - No telemóvel: uma notificação por reserva, todos os dias às 10h (uma vez por dia).
 * As reservas ficam guardadas no telemóvel sempre que a aplicação carrega a folha,
 * para o alerta das 10h funcionar mesmo que não haja internet nesse momento.
 */
object Alertas {
    const val DIAS_ANTES = 4
    private const val HORA = 10
    private const val CANAL = "alertas_reservas"
    private const val ACAO_ALARME = "pt.onossobairro.al.ALERTA"

    /** Dias que faltam para a entrada, se estiver dentro do alerta (0 = hoje … 4); senão null. */
    fun diasParaEntrada(r: Reserva, hoje: LocalDate = LocalDate.now()): Long? {
        if (r.cancelada) return null
        val d = r.dEntrada ?: return null
        val n = ChronoUnit.DAYS.between(hoje, d)
        return if (n in 0..DIAS_ANTES.toLong()) n else null
    }

    fun comAlerta(reservas: List<Reserva>, hoje: LocalDate = LocalDate.now()) =
        reservas.filter { diasParaEntrada(it, hoje) != null }.sortedBy { it.dEntrada }

    fun titulo(r: Reserva, hoje: LocalDate = LocalDate.now()): String {
        val nome = r.titular.ifBlank { "reserva ${r.numero}" }
        return when (diasParaEntrada(r, hoje)) {
            0L -> "Entrada hoje: $nome"
            1L -> "Entrada amanhã: $nome"
            else -> "Entrada daqui a ${diasParaEntrada(r, hoje)} dias: $nome"
        }
    }

    fun texto(r: Reserva): String = buildList {
        add(dataLonga(r.dEntrada).replaceFirstChar { it.uppercase() })
        r.numHospedes?.let { add(if (it == 1.0) "1 hóspede" else "${it.toInt()} hóspedes") }
        r.nNoites?.let { add(if (it == 1L) "1 noite" else "$it noites") }
        if (r.plataforma.isNotBlank()) add(r.plataforma)
    }.joinToString(" · ")

    /* ---------- reservas guardadas no telemóvel ---------- */

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alertas", Context.MODE_PRIVATE)

    /** Guarda as reservas das próximas semanas (chamado sempre que a folha é carregada). */
    fun guardar(ctx: Context, reservas: List<Reserva>) {
        val hoje = LocalDate.now()
        val arr = JSONArray()
        reservas.filter { val d = it.dEntrada; !it.cancelada && d != null && !d.isBefore(hoje) && d.isBefore(hoje.plusDays(60)) }
            .forEach { r ->
                arr.put(JSONObject().put("row", r.row).put("numero", r.numero).put("entrada", r.entrada)
                    .put("saida", r.saida).put("titular", r.titular).put("plataforma", r.plataforma)
                    .put("numHospedes", r.numHospedes ?: JSONObject.NULL).put("noites", r.noites ?: JSONObject.NULL)
                    .put("pagamento", r.pagamento))
            }
        prefs(ctx).edit().putString("reservas", arr.toString()).apply()
    }

    private fun guardadas(ctx: Context): List<Reserva> = try {
        val a = JSONArray(prefs(ctx).getString("reservas", "[]"))
        (0 until a.length()).map { Reserva.from(a.getJSONObject(it)) }
    } catch (e: Exception) { emptyList() }

    /** Tenta ir buscar as reservas à folha (no máximo 20 s); se falhar, usa as guardadas. */
    private fun atualizarDaFolha(ctx: Context) {
        val cfg = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)
        val url = cfg.getString("url", "").orEmpty()
        val key = cfg.getString("key", "").orEmpty()
        if (url.isBlank() || key.isBlank()) return
        try {
            runBlocking {
                withTimeoutOrNull(20_000) {
                    val r = Api(url, key).call("tudo")
                    val rs = r.optJSONArray("reservas") ?: JSONArray()
                    guardar(ctx, (0 until rs.length()).map { Reserva.from(rs.getJSONObject(it)) })
                }
            }
        } catch (_: Exception) {}
    }

    /* ---------- notificações ---------- */

    private fun criarCanal(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val c = NotificationChannel(CANAL, "Próximas reservas", NotificationManager.IMPORTANCE_HIGH)
            c.description = "Alerta no dia da entrada e nos 4 dias antes"
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(c)
        }
    }

    private fun idNotif(r: Reserva) = 2000 + (r.numero.ifBlank { r.row.toString() }.hashCode() and 0xFFFF)

    /** Mostra as notificações de hoje (cada reserva só uma vez por dia). */
    fun mostrar(ctx: Context, forcar: Boolean = false) {
        criarCanal(ctx)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val hoje = LocalDate.now()
        val p = prefs(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        comAlerta(guardadas(ctx), hoje).forEach { r ->
            val marca = "avisado-$hoje-${r.numero}-${r.entrada}"
            if (!forcar && p.getBoolean(marca, false)) return@forEach
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_notif_reserva)
                .setColor(0xFF7A2430.toInt())
                .setContentTitle(titulo(r, hoje))
                .setContentText(texto(r))
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto(r)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
            try {
                nm.notify(idNotif(r), n)
                p.edit().putBoolean(marca, true).apply()
            } catch (_: SecurityException) {}
        }
        // Limpa marcas antigas.
        p.all.keys.filter { it.startsWith("avisado-") && !it.startsWith("avisado-$hoje") }
            .forEach { p.edit().remove(it).apply() }
    }

    /** Marca o próximo alarme (todos os dias às 10h). */
    fun agendar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val agora = LocalDateTime.now()
        var proximo = agora.toLocalDate().atTime(HORA, 0)
        if (!proximo.isAfter(agora)) proximo = proximo.plusDays(1)
        val ms = proximo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, AlertaReceiver::class.java).setAction(ACAO_ALARME),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    /** Ao abrir a aplicação: agenda o alarme. */
    fun iniciar(ctx: Context) = agendar(ctx)

    /** Depois de carregar a folha: guarda as reservas e, se já passou das 10h, avisa das de hoje. */
    fun depoisDeCarregar(ctx: Context, reservas: List<Reserva>) {
        guardar(ctx, reservas)
        if (LocalDateTime.now().hour >= HORA) mostrar(ctx)
    }

    /** Chamado pelo alarme (com o telemóvel em segundo plano). */
    fun doAlarme(ctx: Context) {
        atualizarDaFolha(ctx)
        mostrar(ctx)
        agendar(ctx)
    }
}

class AlertaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        // alarme diário, telemóvel ligado, ou aplicação atualizada
        val pend = goAsync()
        Thread {
            try { Alertas.doAlarme(ctx.applicationContext) } finally { pend.finish() }
        }.start()
    }
}

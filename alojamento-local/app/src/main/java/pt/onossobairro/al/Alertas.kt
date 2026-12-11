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
 * Alertas das reservas:
 *  - entrada e saída: no próprio dia e nos 4 dias antes;
 *  - SIBA: hóspedes estrangeiros por comunicar, a partir do dia da entrada até marcares "Já comuniquei".
 *  - Na aplicação: sininho com o número de alertas e um sininho em cada reserva.
 *  - No telemóvel: notificação com som e vibração, todos os dias às 10h (uma vez por dia cada).
 * As reservas ficam guardadas no telemóvel sempre que a aplicação carrega a folha,
 * para o alerta das 10h funcionar mesmo que não haja internet nesse momento.
 */
object Alertas {
    const val DIAS_ANTES = 4
    private const val HORA = 10
    private const val CANAL = "alertas_reservas_som"
    private const val CANAL_ANTIGO = "alertas_reservas"
    private const val ACAO_ALARME = "pt.onossobairro.al.ALERTA"

    enum class Tipo { ENTRADA, SAIDA, SIBA }

    /** Um alerta: entrada ou saída (no dia e nos 4 dias antes), ou SIBA por comunicar (depois de entrar). */
    data class Alerta(val tipo: Tipo, val r: Reserva, val dias: Long) {
        val urgente get() = dias == 0L || tipo == Tipo.SIBA
        val chave get() = "${tipo.name}-${r.numero}-${r.entrada}"
        val titulo: String get() {
            val nome = r.titular.ifBlank { "reserva ${r.numero}" }
            val quando = when (dias) { 0L -> "hoje"; 1L -> "amanhã"; else -> "daqui a $dias dias" }
            return when (tipo) {
                Tipo.ENTRADA -> "Entrada $quando: $nome"
                Tipo.SAIDA -> "Saída $quando: $nome"
                Tipo.SIBA -> "Comunicar ao SIBA: $nome"
            }
        }
        val texto: String get() = when (tipo) {
            Tipo.ENTRADA -> buildList {
                add(dataLonga(r.dEntrada).replaceFirstChar { it.uppercase() })
                r.numHospedes?.let { add(if (it == 1.0) "1 hóspede" else "${it.toInt()} hóspedes") }
                r.nNoites?.let { add(if (it == 1L) "1 noite" else "$it noites") }
                if (r.plataforma.isNotBlank()) add(r.plataforma)
            }.joinToString(" · ")
            Tipo.SAIDA -> dataLonga(r.dSaida).replaceFirstChar { it.uppercase() } +
                (r.plataforma.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
            Tipo.SIBA -> "Hóspedes estrangeiros por comunicar. Entrada a ${dataCurta(r.dEntrada)}; " +
                "o prazo é de 3 dias úteis."
        }
    }

    private fun dentro(hoje: LocalDate, d: LocalDate?): Long? {
        d ?: return null
        val n = ChronoUnit.DAYS.between(hoje, d)
        return if (n in 0..DIAS_ANTES.toLong()) n else null
    }

    /** Todos os alertas de hoje, os mais urgentes primeiro. */
    fun lista(reservas: List<Reserva>, hoje: LocalDate = LocalDate.now()): List<Alerta> {
        val out = mutableListOf<Alerta>()
        reservas.filter { !it.cancelada }.forEach { r ->
            dentro(hoje, r.dEntrada)?.let { out += Alerta(Tipo.ENTRADA, r, it) }
            dentro(hoje, r.dSaida)?.let { out += Alerta(Tipo.SAIDA, r, it) }
            val e = r.dEntrada
            if (r.faltaSiba && e != null && !e.isAfter(hoje) && e.isAfter(hoje.minusDays(30)))
                out += Alerta(Tipo.SIBA, r, ChronoUnit.DAYS.between(e, hoje))
        }
        return out.sortedWith(compareBy({ if (it.tipo == Tipo.SIBA) -1L else it.dias }, { it.tipo.ordinal }))
    }

    fun daReserva(r: Reserva, hoje: LocalDate = LocalDate.now()) = lista(listOf(r), hoje)

    /* ---------- reservas guardadas no telemóvel ---------- */

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alertas", Context.MODE_PRIVATE)

    /** Guarda as reservas das próximas semanas (chamado sempre que a folha é carregada). */
    fun guardar(ctx: Context, reservas: List<Reserva>) {
        val hoje = LocalDate.now()
        val arr = JSONArray()
        reservas.filter {
            val e = it.dEntrada; val sa = it.dSaida
            !it.cancelada && e != null && e.isBefore(hoje.plusDays(60)) &&
                ((sa != null && !sa.isBefore(hoje)) || it.faltaSiba)
        }.forEach { r ->
                arr.put(JSONObject().put("row", r.row).put("numero", r.numero).put("entrada", r.entrada)
                    .put("saida", r.saida).put("titular", r.titular).put("plataforma", r.plataforma)
                    .put("numHospedes", r.numHospedes ?: JSONObject.NULL).put("noites", r.noites ?: JSONObject.NULL)
                    .put("pagamento", r.pagamento).put("faltaSiba", r.faltaSiba))
            }
        prefs(ctx).edit().putString("reservas", arr.toString()).apply()
    }

    private fun guardadas(ctx: Context): List<Reserva> = try {
        val a = JSONArray(prefs(ctx).getString("reservas", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val r = Reserva.from(o)
            // Só interessa saber se falta o SIBA: marca um hóspede estrangeiro por comunicar.
            if (o.optBoolean("faltaSiba")) r.copy(hospedes = listOf(Hospede(nome = "?", comunicar = "Sim")) +
                List(MAX_HOSPEDES - 1) { Hospede() }) else r
        }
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
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel(CANAL_ANTIGO)
            val c = NotificationChannel(CANAL, "Alertas das reservas", NotificationManager.IMPORTANCE_HIGH)
            c.description = "Entradas e saídas (no dia e nos 4 dias antes) e SIBA por comunicar — com som"
            c.setSound(
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            c.enableVibration(true)
            c.vibrationPattern = longArrayOf(0, 400, 200, 400)
            c.enableLights(true)
            c.lightColor = 0xFF7A2430.toInt()
            nm.createNotificationChannel(c)
        }
    }

    private fun idNotif(a: Alerta) = 2000 + (a.chave.hashCode() and 0xFFFFF)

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
        lista(guardadas(ctx), hoje).forEach { a ->
            val marca = "avisado-$hoje-${a.chave}"
            if (!forcar && p.getBoolean(marca, false)) return@forEach
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_notif_reserva)
                .setColor(0xFF7A2430.toInt())
                .setContentTitle(a.titulo)
                .setContentText(a.texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(a.texto))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
            try {
                nm.notify(idNotif(a), n)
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

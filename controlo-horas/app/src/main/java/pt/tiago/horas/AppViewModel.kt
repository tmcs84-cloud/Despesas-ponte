package pt.tiago.horas

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("config", Context.MODE_PRIVATE)

    var url by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    var key by mutableStateOf(prefs.getString("key", "") ?: "")
        private set
    val configurado get() = url.isNotBlank() && key.isNotBlank()

    var dias by mutableStateOf<List<Dia>>(emptyList())
        private set
    var valorHora by mutableStateOf(prefs.getFloat("valorHora", 10f).toDouble())
        private set
    var urlFolha by mutableStateOf(prefs.getString("folha", "") ?: "")
        private set

    var aCarregar by mutableStateOf(false)
        private set
    var ocupado by mutableStateOf<String?>(null)
        private set
    var erro by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)

    /** Mês que aparece no calendário. */
    var mes by mutableStateOf(YearMonth.now())

    /** Dia aberto no editor (null = nenhum). */
    var emEdicao by mutableStateOf<Dia?>(null)

    private val porData get() = dias.associateBy { it.data }

    fun dia(d: LocalDate): Dia? = porData[d.toString()]

    fun diasDoMes(m: YearMonth) = dias.filter { it.dData?.let { d -> YearMonth.from(d) == m } == true }

    fun diasEntre(a: LocalDate, b: LocalDate) =
        dias.filter { it.dData?.let { d -> !d.isBefore(a) && !d.isAfter(b) } == true }

    private fun api() = Api(url.trim(), key.trim())

    init {
        if (configurado) carregar()
    }

    fun guardarConfig(novoUrl: String, novaChave: String, ok: () -> Unit) {
        val u = novoUrl.trim()
        val k = novaChave.trim()
        viewModelScope.launch {
            ocupado = "A testar a ligação…"
            try {
                Api(u, k).call("ping")
                prefs.edit().putString("url", u).putString("key", k).apply()
                url = u; key = k
                carregar()
                ok()
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    private fun aplicar(r: JSONObject) {
        val a = r.optJSONArray("dias") ?: JSONArray()
        dias = (0 until a.length()).map { Dia.from(a.getJSONObject(it)) }
        valorHora = r.optDouble("valorHora", valorHora)
        urlFolha = r.optString("folha", urlFolha)
        prefs.edit().putFloat("valorHora", valorHora.toFloat()).putString("folha", urlFolha).apply()
    }

    fun carregar() {
        if (!configurado) return
        viewModelScope.launch {
            aCarregar = true
            try {
                aplicar(api().call("tudo"))
            } catch (e: Exception) {
                erro = e.message
            } finally {
                aCarregar = false
            }
        }
    }

    /** Abre o dia no editor: o que já existe ou um dia novo. */
    fun abrir(d: LocalDate) {
        emEdicao = dia(d) ?: Dia(data = d.toString(), valorHora = valorHora)
    }

    private fun executar(msg: String, acao: String, params: JSONObject, depois: String, fechar: Boolean = true) {
        viewModelScope.launch {
            ocupado = msg
            try {
                aplicar(api().call(acao, params))
                if (fechar) emEdicao = null
                aviso = depois
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    fun guardar(d: Dia) {
        val p = JSONObject()
            .put("row", d.row).put("data", d.data)
            .put("me", d.me).put("ms", d.ms).put("te", d.te).put("ts", d.ts)
            .put("horas", if (d.usaRelogios) 0.0 else d.minutosDiretos / 60.0)
            .put("valorHora", d.valorHora).put("recebido", d.recebido).put("notas", d.notas)
        executar("A guardar…", "guardarDia", p, "Dia guardado: ${horasTxt(d.minutos)} · ${euros(d.valor)}")
    }

    fun apagar(d: Dia) {
        executar("A apagar…", "apagarDia", JSONObject().put("data", d.data), "Dia apagado.")
    }

    fun mudarValorHora(v: Double) {
        executar("A guardar…", "valorHora", JSONObject().put("valor", v),
            "Valor por hora: ${euros(v)}. Vale para os dias novos.", fechar = false)
    }

    fun pagarMes(m: YearMonth) {
        executar("A marcar como pago…", "pagarMes", JSONObject().put("mes", m.toString()),
            "${mesTxt(m.atDay(1))} marcado como pago.", fechar = false)
    }
}

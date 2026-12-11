package pt.onossobairro.al

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

private const val MSG_GUARDAR = "A guardar a reserva…"

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("config", Context.MODE_PRIVATE)

    var url by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    var key by mutableStateOf(prefs.getString("key", "") ?: "")
        private set
    val configurado get() = url.isNotBlank() && key.isNotBlank()

    var reservas by mutableStateOf<List<Reserva>>(emptyList())
        private set
    var despesas by mutableStateOf<List<Despesa>>(emptyList())
        private set
    var carregado by mutableStateOf(false)
        private set

    var aCarregar by mutableStateOf(false)
        private set
    var ocupado by mutableStateOf<String?>(null)
        private set
    var erro by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)

    /** Mostra o alerta da próxima reserva uma vez sempre que a aplicação abre. */
    var mostrarAlerta by mutableStateOf(true)

    /** Reserva aberta no editor (null = nenhuma). Uma reserva com row = 0 é nova. */
    var emEdicao by mutableStateOf<Reserva?>(null)

    val hoje: LocalDate get() = LocalDate.now()

    /** Reservas ativas (não canceladas), por data de entrada. */
    val ativas get() = reservas.filter { !it.cancelada && it.dEntrada != null }.sortedBy { it.dEntrada }

    /** Hóspedes que estão em casa hoje. */
    val emCasa get() = ativas.filter { it.emCasa(hoje) }

    /** A próxima reserva que ainda vai entrar (entrada hoje ou depois). */
    val proxima get() = ativas.firstOrNull { !it.dEntrada!!.isBefore(hoje) }

    val futuras get() = ativas.filter { !it.dEntrada!!.isBefore(hoje) }

    /** Alertas de hoje: entradas e saídas (no dia e 4 dias antes) e SIBA por comunicar. */
    val alertas get() = Alertas.lista(reservas, hoje)

    /** Mostra a lista dos alertas. */
    var mostrarAlertas by mutableStateOf(false)

    val porComunicar get() = reservas.filter { it.faltaSiba }.sortedBy { it.dEntrada }

    private fun api() = Api(url.trim(), key.trim())

    init {
        if (configurado) carregar()
    }

    fun guardarConfig(novoUrl: String, novaChave: String, ok: () -> Unit) {
        val u = limparUrl(novoUrl)
        val k = novaChave.trim()
        viewModelScope.launch {
            ocupado = "A testar a ligação…"
            try {
                Api(u, k).call("ping")
                prefs.edit().putString("url", u).putString("key", k).apply()
                url = u; key = k
                mostrarAlerta = true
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
        val rs = r.optJSONArray("reservas") ?: JSONArray()
        reservas = (0 until rs.length()).map { Reserva.from(rs.getJSONObject(it)) }
        val ds = r.optJSONArray("despesas") ?: JSONArray()
        despesas = (0 until ds.length()).map { Despesa.from(ds.getJSONObject(it)) }
        carregado = true
        Alertas.depoisDeCarregar(getApplication(), reservas)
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

    fun novaReserva() {
        emEdicao = Reserva(plataforma = "Booking", pagamento = "Pendente")
    }

    fun guardarReserva(r: Reserva, fechar: Boolean = true, depois: (Reserva) -> Unit = {}) {
        viewModelScope.launch {
            ocupado = MSG_GUARDAR
            try {
                val p = JSONObject()
                    .put("row", r.row).put("numero", r.numero)
                    .put("reserva", r.json())
                    .put("hospedes", JSONArray(r.hospedes.map { it.json() }))
                val res = api().call("guardarReserva", p)
                aplicar(res)
                val row = res.optInt("row")
                val gravada = reservas.firstOrNull { it.row == row } ?: r
                if (fechar) emEdicao = null else emEdicao = gravada
                aviso = "Reserva ${gravada.numero} guardada."
                ocupado = null
                depois(gravada)
            } catch (e: Exception) {
                erro = e.message
            } finally {
                if (ocupado == MSG_GUARDAR) ocupado = null
            }
        }
    }

    fun apagarReserva(r: Reserva) {
        viewModelScope.launch {
            ocupado = "A apagar a reserva…"
            try {
                aplicar(api().call("apagarReserva", JSONObject().put("row", r.row).put("numero", r.numero)))
                emEdicao = null
                aviso = "Reserva apagada."
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /** Envia a foto do documento de um hóspede para a pasta da reserva no Drive. */
    fun enviarFotoDocumento(r: Reserva, hospede: Int, uri: Uri, depois: (Reserva) -> Unit) {
        viewModelScope.launch {
            ocupado = "A enviar a foto do documento…"
            try {
                val b64 = withContext(Dispatchers.IO) { fotoBase64(getApplication(), uri, 2000) }
                val p = JSONObject().put("row", r.row).put("numero", r.numero).put("hospede", hospede)
                    .put("data", b64).put("mime", "image/jpeg")
                aplicar(api().call("fotoDocumento", p))
                val nova = reservas.firstOrNull { it.row == r.row } ?: r
                aviso = "Foto guardada na pasta da reserva."
                ocupado = null
                depois(nova)
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    fun guardarDespesa(d: Despesa, ok: () -> Unit) {
        viewModelScope.launch {
            ocupado = "A guardar a despesa…"
            try {
                aplicar(api().call("guardarDespesa", JSONObject().put("row", d.row).put("despesa", d.json())))
                aviso = "Despesa guardada."
                ok()
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    fun apagarDespesa(d: Despesa) {
        viewModelScope.launch {
            ocupado = "A apagar a despesa…"
            try {
                aplicar(api().call("apagarDespesa", JSONObject().put("row", d.row)))
                aviso = "Despesa apagada."
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }
}


/**
 * Limpa o URL colado: tira o "google.com/url?q=...&sa=E" que o Gmail acrescenta
 * aos links e tudo o que vier depois de "/exec".
 */
fun limparUrl(texto: String): String {
    var u = texto.trim().replace(Regex("\\s+"), "")
    if (u.contains("google.com/url") && u.contains("q=")) {
        u = u.substringAfter("q=").substringBefore("&")
        u = try { java.net.URLDecoder.decode(u, "UTF-8") } catch (e: Exception) { u }
    }
    if (u.contains("/exec")) u = u.substringBefore("/exec") + "/exec"
    return u
}

package pt.ponte.despesas

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Fatura escolhida no telemóvel, à espera de ser guardada e anexada. */
data class FaturaPendente(val tipo: String, val data: String, val mime: String, val leitura: LeituraFatura?)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("config", Context.MODE_PRIVATE)

    var url by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    var key by mutableStateOf(prefs.getString("key", "") ?: "")
        private set
    val configurado get() = url.isNotBlank() && key.isNotBlank()

    private val hoje = Calendar.getInstance()
    var ano by mutableStateOf(prefs.getInt("ano", maxOf(2027, hoje.get(Calendar.YEAR))))
        private set
    var mes by mutableStateOf(prefs.getInt("mes", if (hoje.get(Calendar.YEAR) < 2027) 1 else hoje.get(Calendar.MONTH) + 1))
        private set
    var anos by mutableStateOf(listOf(ano))
        private set

    var dados by mutableStateOf<Mes?>(null)
        private set
    var resumo by mutableStateOf<List<LinhaResumo>>(emptyList())
        private set
    var contactos by mutableStateOf<List<Contacto>>(emptyList())
        private set

    var aCarregar by mutableStateOf(false)
        private set
    var ocupado by mutableStateOf<String?>(null)
        private set
    var erro by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)

    /** Alterações por gravar: célula (ex. "C22") → texto escrito. */
    val edits = mutableStateMapOf<String, String>()

    /** Faturas lidas e por anexar, por tipo ("luz", "agua", "internet"). */
    val pendentes = mutableStateMapOf<String, FaturaPendente>()

    /** Fatura que chegou por "Partilhar" / "Abrir com", à espera de saber se é luz, água ou internet. */
    var faturaPartilhada by mutableStateOf<Uri?>(null)

    /** Células automáticas que desbloqueaste com o lápis para alterar à mão. */
    val desbloqueadas = mutableStateMapOf<String, Boolean>()

    fun desbloqueada(cell: String) = desbloqueadas[cell] == true
    fun desbloquear(cell: String) { desbloqueadas[cell] = true }
    fun bloquear(cell: String) { desbloqueadas.remove(cell); edits.remove(cell) }

    private fun api() = Api(url.trim(), key.trim())

    fun guardarConfig(novoUrl: String, novaChave: String, ok: () -> Unit) {
        val u = limparUrl(novoUrl)
        val k = novaChave.trim()
        viewModelScope.launch {
            ocupado = "A testar a ligação…"
            try {
                val r = Api(u, k).call("ping")
                prefs.edit().putString("url", u).putString("key", k).apply()
                url = u; key = k
                val lista = r.optJSONArray("anos") ?: JSONArray()
                anos = (0 until lista.length()).map { lista.getInt(it) }.ifEmpty { listOf(ano) }
                if (ano !in anos) escolherAno(anos.last()) else carregar()
                ok()
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    fun escolherAno(a: Int) {
        ano = a
        prefs.edit().putInt("ano", a).apply()
        carregar()
    }

    fun mudarMes(delta: Int) {
        if (edits.isNotEmpty() || pendentes.isNotEmpty()) {
            erro = "Tens alterações por guardar neste mês. Guarda ou descarta antes de mudar."
            return
        }
        var m = mes + delta
        var a = ano
        if (m < 1) { m = 12; a -= 1 }
        if (m > 12) { m = 1; a += 1 }
        if (a != ano && a !in anos) {
            erro = "Não há folha para $a no Drive."
            return
        }
        mes = m
        prefs.edit().putInt("mes", m).apply()
        if (a != ano) escolherAno(a) else carregar()
    }

    fun descartar() {
        edits.clear()
        pendentes.clear()
        desbloqueadas.clear()
    }

    fun carregar() {
        if (!configurado) return
        viewModelScope.launch {
            aCarregar = true
            try {
                val p = JSONObject().put("year", ano).put("month", mes)
                dados = Mes.from(api().call("getMonth", p))
                edits.clear()
                pendentes.clear()
                desbloqueadas.clear()
                launch { carregarAno() }
                if (anos.size <= 1) launch {
                    try {
                        val l = api().call("ping").optJSONArray("anos") ?: JSONArray()
                        anos = (0 until l.length()).map { l.getInt(it) }.ifEmpty { listOf(ano) }
                    } catch (_: Exception) { }
                }
            } catch (e: Exception) {
                erro = e.message
            } finally {
                aCarregar = false
            }
        }
    }

    private suspend fun carregarAno() {
        try {
            val p = JSONObject().put("year", ano)
            resumo = resumoFrom(api().call("summary", p))
            contactos = contactosFrom(api().call("contacts", p))
        } catch (_: Exception) { }
    }

    fun editar(cell: String, valor: String) {
        val original = dados?.valorCelula(cell) ?: ""
        if (valor == original) edits.remove(cell) else edits[cell] = valor
    }

    fun valor(cell: String): String = edits[cell] ?: dados?.valorCelula(cell) ?: ""

    /** Converte o texto escrito no valor certo para a folha. */
    private fun valorParaFolha(cell: String, texto: String): Any? {
        val col = cell.first()
        val row = cell.drop(1).toInt()
        if (texto.isBlank()) return null
        if (col == 'A' || col == 'E') return texto.trim()
        val n = parseNum(texto) ?: throw IllegalArgumentException("\"$texto\" não é um número válido (${cell}).")
        if (col == 'C' && row in 30..46) return n / 100.0 // IVA em %
        return n
    }

    fun guardar() {
        val d = dados ?: return
        viewModelScope.launch {
            ocupado = "A guardar na folha…"
            try {
                if (edits.isNotEmpty()) {
                    val values = JSONObject()
                    for ((cell, txt) in edits) values.put(cell, valorParaFolha(cell, txt) ?: JSONObject.NULL)
                    val forcar = JSONArray()
                    edits.keys.filter { desbloqueada(it) }.forEach { forcar.put(it) }
                    val p = JSONObject().put("year", d.year).put("month", d.month).put("values", values).put("forcar", forcar)
                    dados = Mes.from(api().call("save", p))
                    edits.clear()
                    desbloqueadas.clear()
                }
                for ((tipo, f) in pendentes.toMap()) {
                    ocupado = "A anexar a fatura (${nomeTipo(tipo)}) no Drive…"
                    val p = JSONObject().put("year", d.year).put("month", d.month)
                        .put("tipo", tipo).put("data", f.data).put("mime", f.mime)
                    val r = api().call("uploadInvoice", p)
                    dados = Mes.from(r.getJSONObject("mes"))
                    pendentes.remove(tipo)
                }
                aviso = "Guardado na folha ✅"
                carregarAno()
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    fun enviarFoto(ctx: Context, row: Int, uri: Uri) {
        val d = dados ?: return
        viewModelScope.launch {
            ocupado = "A enviar a foto do contador…"
            try {
                val b64 = withContext(Dispatchers.Default) { fotoBase64(ctx, uri) }
                // Se a leitura atual foi escrita mas ainda não guardada, guarda primeiro (o nome da foto leva a leitura).
                if (edits.containsKey("C$row")) {
                    val v = JSONObject().put("C$row", valorParaFolha("C$row", edits["C$row"]!!) ?: JSONObject.NULL)
                    api().call("save", JSONObject().put("year", d.year).put("month", d.month).put("values", v))
                    edits.remove("C$row")
                }
                val p = JSONObject().put("year", d.year).put("month", d.month).put("row", row)
                    .put("data", b64).put("mime", "image/jpeg")
                val r = api().call("uploadPhoto", p)
                dados = Mes.from(r.getJSONObject("mes"))
                aviso = "Foto guardada no Drive ✅"
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /**
     * Fatura lida cujo mês/ano não bate com a folha aberta. Fica à espera que escolhas
     * para onde vai — nada é posto na folha antes disso.
     */
    data class ConflitoFatura(
        val pendente: FaturaPendente,
        /** Frase a explicar porque é desse mês (data de pagamento ou período faturado). */
        val motivo: String,
        val mesCerto: Int, val anoCerto: Int,
        val mesAtual: Int, val anoAtual: Int
    ) {
        val anoDiferente get() = anoCerto != anoAtual
    }

    var conflitoFatura by mutableStateOf<ConflitoFatura?>(null)
        private set

    /** Fatura que parece ser de outro tipo (ex.: internet posta na luz). Nada é posto na folha antes de escolheres. */
    data class ConflitoTipo(val pendente: FaturaPendente, val tipoDetetado: String)

    var conflitoTipo by mutableStateOf<ConflitoTipo?>(null)
        private set

    private suspend fun lerComTipo(tipo: String, b64: String, mime: String): FaturaPendente {
        var leitura: LeituraFatura? = null
        try {
            val r = api().call("readInvoice", JSONObject().put("tipo", tipo).put("data", b64).put("mime", mime))
            leitura = LeituraFatura.from(r)
        } catch (e: Exception) {
            aviso = "Não consegui ler a fatura automaticamente (${e.message}). Escreve os valores à mão; a fatura é anexada na mesma."
        }
        return FaturaPendente(tipo, b64, mime, leitura)
    }

    /** Lê a fatura e preenche os campos. Só grava quando carregares em Guardar. */
    fun lerFatura(ctx: Context, tipo: String, uri: Uri) {
        viewModelScope.launch {
            ocupado = "A ler a fatura…"
            try {
                val (b64, mime) = withContext(Dispatchers.IO) { ficheiroBase64(ctx, uri) }
                val f = lerComTipo(tipo, b64, mime)
                val det = f.leitura?.tipoDetetado
                if (det != null && det != tipo) {
                    // Parece ser de outro tipo: pergunta primeiro.
                    conflitoTipo = ConflitoTipo(f, det)
                    return@launch
                }
                verificarMes(f)
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /** A fatura afinal é do tipo que o texto indica: lê-a outra vez com esse tipo. */
    fun tipoMudar() {
        val c = conflitoTipo ?: return
        conflitoTipo = null
        viewModelScope.launch {
            ocupado = "A ler a fatura como ${nomeTipo(c.tipoDetetado)}…"
            try {
                verificarMes(lerComTipo(c.tipoDetetado, c.pendente.data, c.pendente.mime))
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /** Deixa a fatura no tipo que escolheste, mesmo parecendo de outro. */
    fun tipoDeixar() {
        val c = conflitoTipo ?: return
        conflitoTipo = null
        verificarMes(c.pendente)
    }

    fun tipoCancelar() {
        conflitoTipo = null
        aviso = "A fatura não foi anexada."
    }

    /** A fatura vai para a folha do mês em que é para pagar (ex.: pagar até 12 de julho de 2026 → julho 2026). */
    private fun verificarMes(f: FaturaPendente) {
        val d = dados
        val l = f.leitura
        val alvo = l?.mesDaFolha()
        if (d != null && l != null && alvo != null) {
            val (mEsp, aEsp) = alvo
            if (mEsp != d.month || aEsp != d.year) {
                conflitoFatura = ConflitoFatura(f, motivoMes(l), mEsp, aEsp, d.month, d.year)
                return
            }
        }
        aplicarFatura(f)
    }

    private fun motivoMes(l: LeituraFatura): String {
        val p = l.pagamento
        return if (p != null) "é para pagar até ${p.dia} de ${MESES[p.mes - 1].lowercase()} de ${p.ano}"
        else "é de ${MESES[(l.periodoMes ?: 1) - 1].lowercase()} de ${l.periodoAno} (não encontrei a data de pagamento)"
    }

    /** Põe a fatura na folha do mês certo (muda de mês/ano se for preciso). */
    fun conflitoIrParaCerto() {
        val c = conflitoFatura ?: return
        if (c.anoCerto !in anos) {
            erro = "Não há folha de ${c.anoCerto} no Drive. A fatura não foi posta em lado nenhum."
            conflitoFatura = null
            return
        }
        if (edits.isNotEmpty() || pendentes.isNotEmpty()) {
            erro = "Tens alterações por guardar em ${MESES[mes - 1]} $ano. Guarda ou descarta primeiro e depois volta a anexar a fatura."
            conflitoFatura = null
            return
        }
        conflitoFatura = null
        viewModelScope.launch {
            ocupado = "A abrir ${MESES[c.mesCerto - 1]} ${c.anoCerto}…"
            try {
                ano = c.anoCerto; mes = c.mesCerto
                prefs.edit().putInt("ano", ano).putInt("mes", mes).apply()
                dados = Mes.from(api().call("getMonth", JSONObject().put("year", ano).put("month", mes)))
                edits.clear(); pendentes.clear(); desbloqueadas.clear()
                launch { carregarAno() }
                aplicarFatura(c.pendente)
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /** Deixa a fatura na folha que está aberta, mesmo não sendo a do mês certo. */
    fun conflitoDeixarAqui() {
        val c = conflitoFatura ?: return
        conflitoFatura = null
        aplicarFatura(c.pendente)
    }

    fun conflitoCancelar() {
        conflitoFatura = null
        aviso = "A fatura não foi anexada."
    }

    private fun aplicarFatura(f: FaturaPendente) {
        val tipo = f.tipo
        pendentes[tipo] = f
        f.leitura?.let { l ->
                    val celTotal = when (tipo) { "luz" -> "B51"; "agua" -> "B16"; else -> "B7" }
                    l.total?.let { editar(celTotal, fmtNum(it)) }
                    if (tipo == "luz") for ((row, v) in l.linhas) editar("B$row", fmtNum(v))
                    val extra = mutableListOf<String>()
                    var leituraPreenchida = false
                    val d = dados
                    val alvo = l.mesDaFolha()
                    if (d != null && alvo != null && (alvo.first != d.month || alvo.second != d.year)) {
                        extra += "Esta fatura ${motivoMes(l)} e ficou em ${MESES[d.month - 1]} ${d.year} (escolheste deixá-la aqui)."
                    }
                    // Água: a fatura traz as leituras do contador geral.
                    if (tipo == "agua" && d != null && l.contadorAtual != null) {
                        val geral = d.leituras.firstOrNull { it.row == 13 }
                        if (geral != null) {
                            if (geral.atual == null) {
                                editar("C13", fmtNum(l.contadorAtual)); leituraPreenchida = true
                            } else if (geral.atual != l.contadorAtual) {
                                extra += "Na folha, a leitura atual da água geral é ${fmtNum(geral.atual)} m³, mas a fatura diz ${fmtNum(l.contadorAtual)} m³."
                            }
                            val ant = if (geral.anteriorEditavel) parseNum(valor("B13")) else geral.anterior
                            if (ant == null && geral.anteriorEditavel && l.contadorAnterior != null) {
                                editar("B13", fmtNum(l.contadorAnterior)); leituraPreenchida = true
                            } else if (ant != null && l.contadorAnterior != null && ant != l.contadorAnterior) {
                                extra += "Na folha, a leitura anterior da água geral é ${fmtNum(ant)} m³, mas a fatura diz ${fmtNum(l.contadorAnterior)} m³."
                            }
                        }
                    }
                    aviso = buildString {
                        append("Fatura lida")
                        if (l.total != null) append(": ${euro(l.total)}")
                        if (l.linhas.isNotEmpty()) append(" e ${l.linhas.size} linhas preenchidas")
                        if (leituraPreenchida) append(", com a leitura do contador geral (${fmtNum(l.contadorAtual)} m³)")
                        append(". Confirma e carrega em Guardar.")
                        (l.avisos + extra).forEach { append("\n⚠ ").append(it) }
                    }
        }
    }

    fun guardarContactos(lista: List<Contacto>) {
        viewModelScope.launch {
            ocupado = "A guardar os contactos…"
            try {
                val arr = JSONArray()
                lista.forEach {
                    arr.put(JSONObject().put("casa", it.casa).put("pessoa", it.pessoa).put("nome", it.nome).put("telemovel", it.telemovel).put("email", it.email))
                }
                contactos = contactosFrom(api().call("saveContacts", JSONObject().put("year", ano).put("contacts", arr)))
                aviso = "Contactos guardados ✅"
                carregar()
            } catch (e: Exception) {
                erro = e.message
            } finally {
                ocupado = null
            }
        }
    }

    /* ---------------- Arquivo: consultar os anos passados (só leitura) ---------------- */

    /** Anos anteriores ao ano mais recente que há no Drive, do mais novo para o mais antigo. */
    val anosArquivo: List<Int> get() = anos.maxOrNull()?.let { ult -> anos.filter { it < ult }.sortedDescending() } ?: emptyList()

    var arquivoAno by mutableStateOf<Int?>(null)
        private set
    var arquivoMes by mutableStateOf(12)
        private set
    var arquivoDados by mutableStateOf<Mes?>(null)
        private set
    var arquivoResumo by mutableStateOf<List<LinhaResumo>>(emptyList())
        private set
    var arquivoACarregar by mutableStateOf(false)
        private set

    /** Garante que a lista de anos está atualizada antes de mostrar o arquivo. */
    fun prepararArquivo() {
        if (!configurado || arquivoAno != null) return
        viewModelScope.launch {
            try {
                val l = api().call("ping").optJSONArray("anos") ?: JSONArray()
                anos = (0 until l.length()).map { l.getInt(it) }.ifEmpty { anos }
            } catch (_: Exception) { }
            anosArquivo.firstOrNull()?.let { abrirArquivo(it) }
        }
    }

    fun abrirArquivo(a: Int) {
        arquivoAno = a
        arquivoResumo = emptyList()
        carregarArquivo(resumoTambem = true)
    }

    fun arquivoMudarMes(delta: Int) {
        val m = arquivoMes + delta
        if (m < 1 || m > 12) return
        arquivoMes = m
        carregarArquivo(resumoTambem = false)
    }

    fun arquivoEscolherMes(m: Int) {
        arquivoMes = m
        carregarArquivo(resumoTambem = false)
    }

    private fun carregarArquivo(resumoTambem: Boolean) {
        val a = arquivoAno ?: return
        val m = arquivoMes
        viewModelScope.launch {
            arquivoACarregar = true
            try {
                if (resumoTambem) {
                    arquivoResumo = resumoFrom(api().call("summary", JSONObject().put("year", a)))
                }
                val r = Mes.from(api().call("getMonth", JSONObject().put("year", a).put("month", m)))
                if (arquivoAno == a && arquivoMes == m) arquivoDados = r
            } catch (e: Exception) {
                erro = e.message
            } finally {
                arquivoACarregar = false
            }
        }
    }

    init {
        if (configurado) carregar()
    }
}

fun nomeTipo(tipo: String) = when (tipo) { "luz" -> "luz"; "agua" -> "água"; else -> "internet" }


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

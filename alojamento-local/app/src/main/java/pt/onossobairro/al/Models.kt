package pt.onossobairro.al

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

val PT: Locale = Locale.forLanguageTag("pt-PT")

val PLATAFORMAS = listOf("Booking", "Airbnb", "Reserva pessoal")
val PAGAMENTOS = listOf("Pendente", "Pago", "Cancelado")
val MODOS_PAGAMENTO = listOf(
    "Pago pela plataforma", "Transferência bancária", "MB Way", "Multibanco", "Cartão", "Numerário", "Outro"
)
val TIPOS_DOC = listOf("Cartão de Cidadão", "Passaporte", "Bilhete de identidade (UE)", "Título de residência", "Outro")
val CATEGORIAS = listOf(
    "Limpeza", "Lavandaria", "Água", "Luz", "Gás", "Internet/TV", "Manutenção", "Consumíveis",
    "Seguro", "Contabilidade", "Impostos/Taxas", "Outros"
)
const val MAX_HOSPEDES = 6
const val SIBA_URL = "https://siba.ssi.gov.pt/"

private fun JSONObject.s(k: String): String = if (isNull(k)) "" else optString(k, "")
private fun JSONObject.d(k: String): Double? = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }

fun dataOuNull(s: String): LocalDate? = try {
    if (s.isBlank()) null else LocalDate.parse(s.trim())
} catch (e: Exception) { null }

/** "sáb., 6 dez. 2026" → escrito por extenso: "sábado, 6 de dezembro de 2026". */
fun dataLonga(d: LocalDate?): String {
    if (d == null) return "—"
    val dia = d.dayOfWeek.getDisplayName(TextStyle.FULL, PT)
    val mes = d.month.getDisplayName(TextStyle.FULL, PT)
    return "$dia, ${d.dayOfMonth} de $mes de ${d.year}"
}

fun dataCurta(d: LocalDate?): String =
    d?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "—"

fun dataCurtaTxt(s: String): String = dataOuNull(s)?.let { dataCurta(it) } ?: ""

/** "hoje", "amanhã", "daqui a 3 dias", "há 2 dias". */
fun quandoFalta(d: LocalDate, hoje: LocalDate = LocalDate.now()): String {
    val n = ChronoUnit.DAYS.between(hoje, d)
    return when {
        n == 0L -> "hoje"
        n == 1L -> "amanhã"
        n > 1 -> "daqui a $n dias"
        n == -1L -> "ontem"
        else -> "há ${-n} dias"
    }
}

data class Hospede(
    val nome: String = "",
    val nacionalidade: String = "",
    val comunicar: String = "",     // calculado pela folha: "Sim" / "Não" / ""
    val comunicado: String = "",
    val dataComunicacao: String = "",
    val tipoDoc: String = "",
    val numDoc: String = "",
    val paisEmissor: String = "",
    val dataNascimento: String = "",
    val localNascimento: String = "",
    val paisResidencia: String = "",
    val foto: String = ""
) {
    val vazio get() = nome.isBlank() && nacionalidade.isBlank() && numDoc.isBlank()
    val foiComunicado get() = comunicado.isNotBlank() && !comunicado.equals("Não", true)

    /** Estrangeiro: a folha diz "Sim", ou ainda não gravado e nacionalidade não é portuguesa. */
    val estrangeiro: Boolean
        get() = if (comunicar.isNotBlank()) comunicar.equals("Sim", true)
        else nacionalidade.isNotBlank() &&
            !Regex("^(portugal|portuguesa|portugu[eê]s|pt)$").matches(nacionalidade.trim().lowercase())

    val faltaSiba get() = !vazio && estrangeiro && !foiComunicado

    fun json(): JSONObject = JSONObject()
        .put("nome", nome).put("nacionalidade", nacionalidade).put("comunicado", comunicado)
        .put("dataComunicacao", dataComunicacao).put("tipoDoc", tipoDoc).put("numDoc", numDoc)
        .put("paisEmissor", paisEmissor).put("dataNascimento", dataNascimento)
        .put("localNascimento", localNascimento).put("paisResidencia", paisResidencia)

    /** Texto com os dados para copiar e colar no SIBA. */
    fun textoSiba(r: Reserva): String = buildString {
        appendLine("Nome: $nome")
        appendLine("Nacionalidade: $nacionalidade")
        appendLine("Data de nascimento: ${dataCurtaTxt(dataNascimento)}")
        appendLine("Local de nascimento: $localNascimento")
        appendLine("Documento: $tipoDoc nº $numDoc")
        appendLine("País emissor: $paisEmissor")
        appendLine("País de residência: $paisResidencia")
        appendLine("Data de entrada: ${dataCurtaTxt(r.entrada)}")
        append("Data de saída: ${dataCurtaTxt(r.saida)}")
    }

    companion object {
        fun from(o: JSONObject) = Hospede(
            o.s("nome"), o.s("nacionalidade"), o.s("comunicar"), o.s("comunicado"), o.s("dataComunicacao"),
            o.s("tipoDoc"), o.s("numDoc"), o.s("paisEmissor"), o.s("dataNascimento"), o.s("localNascimento"),
            o.s("paisResidencia"), o.s("foto")
        )
    }
}

data class Reserva(
    val row: Int = 0,
    val numero: String = "",
    val entrada: String = "",
    val saida: String = "",
    val noites: Double? = null,
    val titular: String = "",
    val plataforma: String = "",
    val numHospedes: Double? = null,
    val valor: Double? = null,
    val comissao: Double? = null,
    val ivaComissao: Double? = null,
    val ivaAlojamento: Double? = null,
    val taxaTuristica: Double? = null,
    val liquido: Double? = null,
    val pagamento: String = "",
    val modoPagamento: String = "",
    val notas: String = "",
    val pastaFotos: String = "",
    val hospedes: List<Hospede> = List(MAX_HOSPEDES) { Hospede() }
) {
    val dEntrada get() = dataOuNull(entrada)
    val dSaida get() = dataOuNull(saida)
    val cancelada get() = pagamento.equals("Cancelado", true)
    val nNoites: Long?
        get() = noites?.toLong() ?: run {
            val a = dEntrada; val b = dSaida
            if (a != null && b != null) ChronoUnit.DAYS.between(a, b) else null
        }
    val hospedesPreenchidos get() = hospedes.filter { !it.vazio }
    val faltaSiba get() = !cancelada && hospedes.any { it.faltaSiba }

    fun emCasa(hoje: LocalDate): Boolean {
        val a = dEntrada ?: return false
        val b = dSaida ?: return false
        return !cancelada && !hoje.isBefore(a) && hoje.isBefore(b)
    }

    fun json(): JSONObject = JSONObject()
        .put("entrada", entrada).put("saida", saida).put("titular", titular).put("plataforma", plataforma)
        .put("numHospedes", numHospedes ?: JSONObject.NULL).put("valor", valor ?: JSONObject.NULL)
        .put("pagamento", pagamento).put("modoPagamento", modoPagamento).put("notas", notas)

    companion object {
        fun from(o: JSONObject): Reserva {
            val hs = o.optJSONArray("hospedes") ?: JSONArray()
            val lista = (0 until MAX_HOSPEDES).map { i ->
                if (i < hs.length()) Hospede.from(hs.getJSONObject(i)) else Hospede()
            }
            return Reserva(
                o.optInt("row"), o.s("numero"), o.s("entrada"), o.s("saida"), o.d("noites"), o.s("titular"),
                o.s("plataforma"), o.d("numHospedes"), o.d("valor"), o.d("comissao"), o.d("ivaComissao"),
                o.d("ivaAlojamento"), o.d("taxaTuristica"), o.d("liquido"), o.s("pagamento"), o.s("modoPagamento"),
                o.s("notas"), o.s("pastaFotos"), lista
            )
        }
    }
}

data class Despesa(
    val row: Int = 0,
    val data: String = "",
    val categoria: String = "",
    val descricao: String = "",
    val fornecedor: String = "",
    val valor: Double? = null,
    val temFatura: String = ""
) {
    fun json(): JSONObject = JSONObject()
        .put("data", data).put("categoria", categoria).put("descricao", descricao)
        .put("fornecedor", fornecedor).put("valor", valor ?: JSONObject.NULL).put("temFatura", temFatura)

    companion object {
        fun from(o: JSONObject) = Despesa(
            o.optInt("row"), o.s("data"), o.s("categoria"), o.s("descricao"), o.s("fornecedor"),
            o.d("valor"), o.s("temFatura")
        )
    }
}

/** Resumo de um mês, calculado na aplicação a partir das reservas e despesas. */
data class LinhaResumo(
    val mes: Int, val reservas: Int, val noites: Long, val bruto: Double, val comissoes: Double,
    val ivaAlojamento: Double, val liquido: Double, val despesas: Double
) {
    val resultado get() = liquido - despesas
}

val MESES = listOf(
    "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
    "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
)

fun resumoDoAno(ano: Int, reservas: List<Reserva>, despesas: List<Despesa>): List<LinhaResumo> =
    (1..12).map { m ->
        val rs = reservas.filter { val d = it.dEntrada; d != null && d.year == ano && d.monthValue == m && !it.cancelada }
        val ds = despesas.filter { val d = dataOuNull(it.data); d != null && d.year == ano && d.monthValue == m }
        LinhaResumo(
            m, rs.size, rs.sumOf { it.nNoites ?: 0L },
            rs.sumOf { it.valor ?: 0.0 }, rs.sumOf { it.comissao ?: 0.0 },
            rs.sumOf { it.ivaAlojamento ?: 0.0 }, rs.sumOf { it.liquido ?: 0.0 },
            ds.sumOf { it.valor ?: 0.0 }
        )
    }

package pt.ponte.despesas

import org.json.JSONObject

val MESES = listOf(
    "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
    "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
)

fun JSONObject.dbl(name: String): Double? =
    if (!has(name) || isNull(name)) null else optDouble(name).takeIf { !it.isNaN() }

data class Leitura(
    val row: Int, val label: String, val unit: String, val tipo: String,
    val temFoto: Boolean, val calculado: Boolean,
    val anterior: Double?, val anteriorEditavel: Boolean,
    val atual: Double?, val atualEditavel: Boolean,
    val consumo: Double?, val foto: String
)

data class LinhaLuz(
    val row: Int, val nome: String, val semIva: Double?, val iva: Double?,
    val comIva: Double?, val tipo: String, val outra: Boolean
)

data class Casa(
    val luz: Double?, val agua: Double?, val internet: Double?,
    val renda: Double?, val acerto: Double?, val total: Double?
)

data class Whats(val numero: String, val nome: String, val texto: String)

data class Fatura(val url: String, val valor: Double?)

data class Mes(
    val year: Int, val month: Int, val mes: String,
    val pastaFotos: String, val pastaFaturas: String,
    val leituras: List<Leitura>,
    val alertaLuzLeituras: String,
    val internet: Double?, val agua: Double?,
    val linhasLuz: List<LinhaLuz>,
    val acertoCentimos: Double?, val totalFixas: Double?, val totalConsumo: Double?,
    val totalLuzCalculado: Double?, val faturaLuz: Double?,
    val rendaT1: Double?, val rendaT2: Double?,
    val acertoT1: Double?, val acertoT2: Double?,
    val t1: Casa, val t2: Casa, val total: Casa,
    val alertas: List<String>,
    val confirmacaoLuz: Double?,
    val faturas: Map<String, Fatura>,
    val whatsT1: List<Whats>, val whatsT2: List<Whats>
) {
    /** Valor atual de uma célula editável, como texto para o campo. */
    fun valorCelula(cell: String): String {
        val col = cell.first()
        val row = cell.drop(1).toInt()
        leituras.firstOrNull { it.row == row }?.let {
            if (col == 'B') return fmtNum(it.anterior)
            if (col == 'C') return fmtNum(it.atual)
            if (col == 'D') return fmtNum(it.consumo)
        }
        linhasLuz.firstOrNull { it.row == row }?.let {
            return when (col) {
                'A' -> if (it.nome == "Outra linha") "" else it.nome
                'B' -> fmtNum(it.semIva)
                'C' -> it.iva?.let { v -> fmtNum(v * 100) } ?: ""
                'D' -> fmtNum(it.comIva)
                'E' -> it.tipo
                else -> ""
            }
        }
        return when (cell) {
            "B7" -> fmtNum(internet)
            "B16" -> fmtNum(agua)
            "B51" -> fmtNum(faturaLuz)
            "B47" -> fmtNum(acertoCentimos)
            "D48" -> fmtNum(totalFixas)
            "D49" -> fmtNum(totalConsumo)
            "D50" -> fmtNum(totalLuzCalculado)
            "B70" -> fmtNum(confirmacaoLuz)
            "B56" -> fmtNum(rendaT1)
            "B57" -> fmtNum(rendaT2)
            "B67" -> fmtNum(acertoT1)
            "C67" -> fmtNum(acertoT2)
            else -> ""
        }
    }

    companion object {
        fun from(j: JSONObject): Mes {
            val ls = j.getJSONArray("leituras")
            val leituras = (0 until ls.length()).map {
                val o = ls.getJSONObject(it)
                Leitura(
                    o.getInt("row"), o.getString("label"), o.getString("unit"), o.getString("tipo"),
                    o.optBoolean("temFoto"), o.optBoolean("calculado"),
                    o.dbl("anterior"), o.optBoolean("anteriorEditavel"),
                    o.dbl("atual"), o.optBoolean("atualEditavel"),
                    o.dbl("consumo"), o.optString("foto")
                )
            }
            val la = j.getJSONArray("linhasLuz")
            val linhas = (0 until la.length()).map {
                val o = la.getJSONObject(it)
                LinhaLuz(
                    o.getInt("row"), o.optString("nome"), o.dbl("semIva"), o.dbl("iva"),
                    o.dbl("comIva"), o.optString("tipo"), o.optBoolean("outra")
                )
            }
            fun casa(o: JSONObject) = Casa(
                o.dbl("luz"), o.dbl("agua"), o.dbl("internet"), o.dbl("renda"), o.dbl("acerto"), o.dbl("total")
            )
            val fs = j.getJSONObject("faturas")
            val faturas = listOf("luz", "agua", "internet").associateWith {
                val o = fs.getJSONObject(it)
                Fatura(o.optString("url"), o.dbl("valor"))
            }
            val al = j.getJSONArray("alertas")
            val w = j.getJSONObject("whatsapp")
            fun whats(o: JSONObject) = Whats(o.optString("numero"), o.optString("nome"), o.optString("texto"))
            // Uma mensagem por pessoa da casa (o script antigo só manda a 1.ª pessoa).
            fun todos(w: JSONObject, casa: String): List<Whats> {
                val arr = w.optJSONArray(casa + "Todos")
                return if (arr != null && arr.length() > 0) (0 until arr.length()).map { whats(arr.getJSONObject(it)) }
                else listOf(whats(w.getJSONObject(casa)))
            }
            val pastas = j.optJSONObject("pastas") ?: JSONObject()
            return Mes(
                j.getInt("year"), j.getInt("month"), j.getString("mes"),
                pastas.optString("fotos"), pastas.optString("faturas"),
                leituras, j.optString("alertaLuzLeituras"),
                j.dbl("internet"), j.dbl("agua"), linhas,
                j.dbl("acertoCentimos"), j.dbl("totalFixas"), j.dbl("totalConsumo"),
                j.dbl("totalLuzCalculado"), j.dbl("faturaLuz"),
                j.dbl("rendaT1"), j.dbl("rendaT2"), j.dbl("acertoT1"), j.dbl("acertoT2"),
                casa(j.getJSONObject("t1")), casa(j.getJSONObject("t2")), casa(j.getJSONObject("total")),
                (0 until al.length()).map { al.getString(it) },
                j.dbl("confirmacaoLuz"), faturas,
                todos(w, "t1"), todos(w, "t2")
            )
        }
    }
}

data class LinhaResumo(val mes: String, val t1: Casa, val t2: Casa)

fun resumoFrom(j: JSONObject): List<LinhaResumo> {
    val a = j.getJSONArray("linhas")
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        fun c(x: JSONObject) = Casa(x.dbl("luz"), x.dbl("agua"), x.dbl("internet"), x.dbl("renda"), null, x.dbl("total"))
        LinhaResumo(o.getString("mes"), c(o.getJSONObject("t1")), c(o.getJSONObject("t2")))
    }
}

/** Contacto de um inquilino. Cada casa pode ter duas pessoas (pessoa 1 e 2). */
data class Contacto(val casa: String, val nome: String, val telemovel: String, val email: String, val pessoa: Int = 1)

/** Devolve sempre 4 contactos, por esta ordem: T1 (1.ª), T2 (1.ª), T1 (2.ª), T2 (2.ª). */
fun contactosFrom(j: JSONObject): List<Contacto> {
    val a = j.getJSONArray("contacts")
    val lidos = (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Contacto(o.optString("casa").take(2).ifBlank { if (it % 2 == 0) "T1" else "T2" },
            o.optString("nome"), o.optString("telemovel"), o.optString("email"),
            o.optInt("pessoa", if (it < 2) 1 else 2))
    }
    return listOf("T1" to 1, "T2" to 1, "T1" to 2, "T2" to 2).map { (casa, p) ->
        lidos.firstOrNull { it.casa == casa && it.pessoa == p } ?: Contacto(casa, "", "", "", p)
    }
}

/** Resultado da leitura automática de uma fatura. */
data class LeituraFatura(
    val tipo: String, val total: Double?, val linhas: Map<Int, Double>, val avisos: List<String>,
    /** Mês e ano faturados (ex. 11 e 2026), se a fatura os indicar. */
    val periodoMes: Int? = null, val periodoAno: Int? = null,
    /** Leituras do contador geral que vêm na fatura da água. */
    val contadorAnterior: Double? = null, val contadorAtual: Double? = null, val contadorConsumo: Double? = null,
    /** Texto da fatura (inteiro com o script novo; só o início com o antigo). */
    val texto: String? = null
) {
    /** Tipo que o texto da fatura indica (luz, agua, internet), ou null se não der para saber. */
    val tipoDetetado: String? get() = DetetorFatura.tipo(texto)
    /** Data em que a fatura é para pagar (decide o mês da folha). */
    val pagamento: DetetorFatura.DataPagamento? get() = DetetorFatura.dataPagamento(texto)

    /** Mês e ano da folha onde a fatura deve ir: o mês em que é para pagar; se não houver data, o mês a seguir ao faturado. */
    fun mesDaFolha(): Pair<Int, Int>? {
        pagamento?.let { return it.mes to it.ano }
        val pm = periodoMes ?: return null
        val pa = periodoAno ?: return null
        return if (pm == 12) 1 to pa + 1 else pm + 1 to pa
    }

    companion object {
        fun from(j: JSONObject): LeituraFatura {
            val l = j.optJSONObject("linhas") ?: JSONObject()
            val linhas = l.keys().asSequence().associate { it.toInt() to l.getDouble(it) }
            val av = j.optJSONArray("avisos")
            val avisos = if (av == null) emptyList() else (0 until av.length()).map { av.getString(it) }
            val p = j.optJSONObject("periodo")
            val c = j.optJSONObject("leitura")
            return LeituraFatura(
                j.optString("tipo"), j.dbl("total"), linhas, avisos,
                p?.optInt("mes")?.takeIf { it in 1..12 }, p?.optInt("ano")?.takeIf { it > 2000 },
                c?.dbl("anterior"), c?.dbl("atual"), c?.dbl("consumo"),
                j.optString("texto").ifBlank { j.optString("amostra") }.ifBlank { null }
            )
        }
    }
}

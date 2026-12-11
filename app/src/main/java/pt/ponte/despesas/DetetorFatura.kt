package pt.ponte.despesas

/**
 * Lê o texto de uma fatura e descobre:
 *  - de que tipo é (luz, água ou internet), para avisar se foi posta no sítio errado;
 *  - a data em que é para pagar (data limite / vencimento / débito), que decide o mês da folha.
 * Funções puras, sem Android, para se poderem testar.
 */
object DetetorFatura {

    data class DataPagamento(val dia: Int, val mes: Int, val ano: Int)

    private val PALAVRAS: Map<String, List<Pair<Regex, Int>>> = mapOf(
        "internet" to listOf(
            Regex("""\bNOS\b""") to 3, Regex("""nos\.pt""", RegexOption.IGNORE_CASE) to 3,
            Regex("""\bMEO\b""") to 3, Regex("""vodafone""", RegexOption.IGNORE_CASE) to 3,
            Regex("""\bNOWO\b""", RegexOption.IGNORE_CASE) to 3, Regex("""\bDIGI\b""") to 2,
            Regex("""\binternet\b""", RegexOption.IGNORE_CASE) to 1, Regex("""\bMbps\b""", RegexOption.IGNORE_CASE) to 2,
            Regex("""\bcanais\b""", RegexOption.IGNORE_CASE) to 1, Regex("""\bfibra\b""", RegexOption.IGNORE_CASE) to 1,
            Regex("""telecomunica""", RegexOption.IGNORE_CASE) to 2
        ),
        "luz" to listOf(
            Regex("""goldenergy""", RegexOption.IGNORE_CASE) to 3, Regex("""\bEDP\b""") to 2,
            Regex("""endesa|iberdrola|galp|repsol|plenitude""", RegexOption.IGNORE_CASE) to 2,
            Regex("""eletricidade|electricidade""", RegexOption.IGNORE_CASE) to 2, Regex("""\bkWh\b""", RegexOption.IGNORE_CASE) to 2,
            Regex("""pot[êe]ncia contratada""", RegexOption.IGNORE_CASE) to 2, Regex("""\bkVA\b""") to 1,
            Regex("""contribui[çc][ãa]o audiovisual""", RegexOption.IGNORE_CASE) to 2, Regex("""\bCPE\b""") to 1
        ),
        "agua" to listOf(
            Regex("""munic[íi]pio de lamego|c[âa]mara municipal""", RegexOption.IGNORE_CASE) to 3,
            Regex("""[áa]guas?\b""", RegexOption.IGNORE_CASE) to 1, Regex("""saneamento""", RegexOption.IGNORE_CASE) to 2,
            Regex("""res[íi]duos""", RegexOption.IGNORE_CASE) to 1, Regex("""\bm(?:³|3)\b""") to 1,
            Regex("""abastecimento""", RegexOption.IGNORE_CASE) to 1
        )
    )

    /** Tipo mais provável, ou null se o texto não chega para ter a certeza. */
    fun tipo(texto: String?): String? {
        if (texto.isNullOrBlank()) return null
        val pontos = PALAVRAS.mapValues { (_, lista) ->
            lista.sumOf { (re, peso) -> minOf(re.findAll(texto).count(), 3) * peso }
        }
        val ordenado = pontos.entries.sortedByDescending { it.value }
        val (melhor, p1) = ordenado[0].key to ordenado[0].value
        val p2 = ordenado[1].value
        // Só decide com uma vantagem clara, para não dar alarmes falsos.
        return if (p1 >= 3 && p1 >= p2 * 2) melhor else null
    }

    private val MESES_CURTOS = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")

    private fun mesDeNome(s: String): Int? {
        val n = s.lowercase().replace("ç", "c")
        val i = MESES_CURTOS.indexOfFirst { n.startsWith(it) }
        return if (i >= 0) i + 1 else null
    }

    private val DATA = """(\d{4})[/.-](\d{1,2})[/.-](\d{1,2})|(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})|(\d{1,2})\s+(?:de\s+)?([A-Za-zçÇ]{3,9})\.?\s+(?:de\s+)?(\d{4})"""

    private val ETIQUETAS = listOf(
        "data\\s+limite\\s+(?:de\\s+)?pagamento",
        "data\\s+limite",
        "pag[áa]vel\\s+at[ée]",
        "pagar\\s+at[ée]",
        "data\\s+(?:de\\s+)?vencimento",
        "vencimento",
        "d[ée]bito\\s+a\\s+partir\\s+de",
        "data\\s+(?:do\\s+|de\\s+)?d[ée]bito"
    )

    private fun lerData(m: MatchResult): DataPagamento? {
        val g = m.groupValues
        val (d, mes, a) = when {
            g[1].isNotEmpty() -> Triple(g[3].toInt(), g[2].toInt(), g[1].toInt())
            g[4].isNotEmpty() -> Triple(g[4].toInt(), g[5].toInt(), g[6].toInt())
            else -> Triple(g[7].toInt(), mesDeNome(g[8]) ?: return null, g[9].toInt())
        }
        if (d !in 1..31 || mes !in 1..12 || a !in 2000..2100) return null
        return DataPagamento(d, mes, a)
    }

    /** Data em que a fatura é para pagar, ou null se não aparecer. */
    fun dataPagamento(texto: String?): DataPagamento? {
        if (texto.isNullOrBlank()) return null
        val t = texto.replace(Regex("""[*\\|]"""), " ").replace(Regex("""\s+"""), " ")
        for (et in ETIQUETAS) {
            // A data vem logo a seguir à etiqueta (até 60 letras de distância, sem passar por outra data).
            val re = Regex("(?i)$et\\s*:?[^0-9]{0,60}?(?:$DATA)")
            for (m in re.findAll(t)) {
                val sub = Regex(DATA).find(m.value) ?: continue
                lerData(sub)?.let { return it }
            }
        }
        return null
    }
}

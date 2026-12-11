package pt.onossobairro.al.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.onossobairro.al.*
import java.time.LocalDate
import java.time.YearMonth

/* Cores do calendário */
val VerdeEntrada = Color(0xFF2E7D32)
val VerdeOcupado = Color(0xFFB9DFBB)
val AmareloSaida = Color(0xFFF4C430)
private val TextoEscuro = Color(0xFF1B1B1B)

/** O que acontece num dia: entradas, saídas e se há hóspedes a dormir lá. */
private data class Dia(
    val entradas: List<Reserva> = emptyList(),
    val saidas: List<Reserva> = emptyList(),
    val ocupados: List<Reserva> = emptyList()   // noites a meio da estadia
) {
    val vazio get() = entradas.isEmpty() && saidas.isEmpty() && ocupados.isEmpty()
    val todas get() = (saidas + ocupados + entradas).distinct()
}

/** Mapa dia → movimento, para todas as reservas não canceladas. */
private fun mapaDoAno(ano: Int, reservas: List<Reserva>): Map<LocalDate, Dia> {
    val m = HashMap<LocalDate, Dia>()
    fun mexe(d: LocalDate, f: (Dia) -> Dia) { if (d.year == ano) m[d] = f(m[d] ?: Dia()) }
    reservas.filter { !it.cancelada }.forEach { r ->
        val a = r.dEntrada ?: return@forEach
        val b = r.dSaida
        mexe(a) { it.copy(entradas = it.entradas + r) }
        if (b != null && b.isAfter(a)) {
            var d = a.plusDays(1)
            while (d.isBefore(b)) {
                val x = d
                mexe(x) { it.copy(ocupados = it.ocupados + r) }
                d = d.plusDays(1)
            }
            mexe(b) { it.copy(saidas = it.saidas + r) }
        }
    }
    return m
}

@Composable
fun Calendario(vm: AppViewModel) {
    val hoje = vm.hoje
    var ano by rememberSaveable { mutableIntStateOf(hoje.year) }
    var escolhido by remember { mutableStateOf<LocalDate?>(null) }
    val mapa = remember(ano, vm.reservas) { mapaDoAno(ano, vm.reservas) }

    // Noites ocupadas no ano = dias em que alguém dorme lá (entrada ou a meio da estadia)
    val noites = mapa.values.count { it.entradas.isNotEmpty() || it.ocupados.isNotEmpty() }
    val diasAno = java.time.Year.of(ano).length()
    val nReservas = vm.reservas.count { !it.cancelada && it.dEntrada?.year == ano }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { ano--; escolhido = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Ano anterior") }
            Text("$ano", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton(onClick = { ano++; escolhido = null }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Ano seguinte") }
        }
        Text(
            "$nReservas ${if (nReservas == 1) "reserva" else "reservas"} · $noites ${if (noites == 1) "noite ocupada" else "noites ocupadas"} · " +
                "${"%.0f".format(noites * 100.0 / diasAno)}% de ocupação",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        Legenda()

        escolhido?.let { d -> PainelDia(vm, d, mapa[d] ?: Dia(), hoje) { escolhido = null } }

        // 12 meses, dois por linha
        (1..12).chunked(2).forEach { par ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                par.forEach { mes ->
                    Mes(YearMonth.of(ano, mes), mapa, hoje, escolhido, Modifier.weight(1f)) { escolhido = it }
                }
            }
        }
        Text("Toca num dia para ver as reservas desse dia.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun Legenda() {
    @Composable
    fun Item(texto: String, conteudo: @Composable () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp))) { conteudo() }
            Spacer(Modifier.width(5.dp))
            Text(texto, style = MaterialTheme.typography.labelMedium)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Item("Entrada") { Box(Modifier.fillMaxSize().background(VerdeEntrada)) }
            Item("Ocupado") { Box(Modifier.fillMaxSize().background(VerdeOcupado)) }
            Item("Saída") { Box(Modifier.fillMaxSize().background(AmareloSaida)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Item("Sai um e entra outro") {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(AmareloSaida))
                    Box(Modifier.weight(1f).fillMaxHeight().background(VerdeEntrada))
                }
            }
            Item("Hoje") { Box(Modifier.fillMaxSize().border(2.dp, Vinho, RoundedCornerShape(4.dp))) }
        }
    }
}

private val INICIAIS = listOf("S", "T", "Q", "Q", "S", "S", "D")

@Composable
private fun Mes(
    ym: YearMonth, mapa: Map<LocalDate, Dia>, hoje: LocalDate, escolhido: LocalDate?,
    modifier: Modifier, tocar: (LocalDate) -> Unit
) {
    Card(modifier) {
        Column(Modifier.padding(6.dp)) {
            Text(MESES[ym.monthValue - 1], fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
            Row {
                INICIAIS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val vazios = ym.atDay(1).dayOfWeek.value - 1   // segunda = 0
            val total = vazios + ym.lengthOfMonth()
            val linhas = (total + 6) / 7
            for (l in 0 until linhas) {
                Row {
                    for (c in 0 until 7) {
                        val n = l * 7 + c - vazios + 1
                        if (n < 1 || n > ym.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val d = ym.atDay(n)
                            CelulaDia(d, mapa[d], d == hoje, d == escolhido, Modifier.weight(1f)) { tocar(d) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CelulaDia(d: LocalDate, dia: Dia?, eHoje: Boolean, eEscolhido: Boolean, modifier: Modifier, tocar: () -> Unit) {
    val entra = dia?.entradas?.isNotEmpty() == true
    val sai = dia?.saidas?.isNotEmpty() == true
    val ocupado = dia?.ocupados?.isNotEmpty() == true
    val forma = RoundedCornerShape(5.dp)
    val corTexto = when {
        entra && !sai -> Color.White
        entra || sai || ocupado -> TextoEscuro
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier.aspectRatio(1f).padding(1.dp).clip(forma)
            .then(
                when {
                    eEscolhido -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, forma)
                    eHoje -> Modifier.border(2.dp, Vinho, forma)
                    else -> Modifier
                }
            )
            .clickable(onClick = tocar),
        contentAlignment = Alignment.Center
    ) {
        when {
            sai && entra -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().background(AmareloSaida))
                Box(Modifier.weight(1f).fillMaxHeight().background(VerdeEntrada))
            }
            entra -> Box(Modifier.fillMaxSize().background(VerdeEntrada))
            sai -> Box(Modifier.fillMaxSize().background(AmareloSaida))
            ocupado -> Box(Modifier.fillMaxSize().background(VerdeOcupado))
        }
        Text("${d.dayOfMonth}", fontSize = 11.sp, color = corTexto,
            fontWeight = if (eHoje || entra || sai) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun PainelDia(vm: AppViewModel, d: LocalDate, dia: Dia, hoje: LocalDate, fechar: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dataLonga(d).replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = fechar) { Text("Fechar") }
            }
            if (dia.vazio) {
                Text("Dia livre, sem reservas.")
                TextButton(onClick = {
                    vm.emEdicao = Reserva(plataforma = "Booking", pagamento = "Pendente",
                        entrada = d.toString(), saida = d.plusDays(1).toString())
                }) { Text("Nova reserva com entrada neste dia") }
            } else {
                dia.saidas.forEach { r ->
                    Text("Sai: ${r.titular.ifBlank { "reserva ${r.numero}" }}", color = TextoEscuro,
                        modifier = Modifier.background(AmareloSaida, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelLarge)
                }
                dia.entradas.forEach { r ->
                    Text("Entra: ${r.titular.ifBlank { "reserva ${r.numero}" }}", color = Color.White,
                        modifier = Modifier.background(VerdeEntrada, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelLarge)
                }
                dia.todas.forEach { r -> CartaoReserva(r, hoje) { vm.emEdicao = r } }
            }
        }
    }
}

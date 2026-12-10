package pt.tiago.horas.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import pt.tiago.horas.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

fun abrirLink(ctx: Context, url: String) {
    if (url.isBlank()) return
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Não há nenhuma aplicação para abrir o link.", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun barra() = TopAppBarDefaults.topAppBarColors(
    containerColor = Petroleo, titleContentColor = Color.White,
    navigationIconContentColor = Color.White, actionIconContentColor = Color.White
)

@Composable
fun App(vm: AppViewModel) {
    var config by remember { mutableStateOf(!vm.configurado) }
    when {
        config -> Configuracao(vm, podeVoltar = vm.configurado) { config = false }
        vm.emEdicao != null -> {
            BackHandler { vm.emEdicao = null }
            EditorDia(vm, vm.emEdicao!!)
        }
        else -> Principal(vm) { config = true }
    }
    vm.ocupado?.let { msg ->
        Dialog(onDismissRequest = {}) {
            Card {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(msg)
                }
            }
        }
    }
    vm.erro?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.erro = null },
            confirmButton = { TextButton(onClick = { vm.erro = null }) { Text("OK") } },
            title = { Text("Atenção") },
            text = { Text(msg) }
        )
    }
}

/* ---------------- configuração ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Configuracao(vm: AppViewModel, podeVoltar: Boolean, voltar: () -> Unit) {
    var url by remember { mutableStateOf(vm.url) }
    var chave by remember { mutableStateOf(vm.key) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Ligação à folha") },
            navigationIcon = {
                if (podeVoltar) IconButton(onClick = voltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
            },
            colors = barra()
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Cola aqui o URL da aplicação Web do script (acaba em /exec) e a chave secreta que apareceu ao executar \"configurar\".",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(url, { url = it }, label = { Text("URL do script") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(chave, { chave = it }, label = { Text("Chave secreta") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(
                onClick = { vm.guardarConfig(url, chave) { voltar() } },
                enabled = url.startsWith("https://") && chave.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Testar e guardar") }
        }
    }
}

/* ---------------- ecrã principal: o calendário ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Principal(vm: AppViewModel, abrirConfig: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var mudarValor by remember { mutableStateOf(false) }
    var confirmarPago by remember { mutableStateOf(false) }
    var receber by remember { mutableStateOf(false) }
    var anular by remember { mutableStateOf<Pagamento?>(null) }
    // 0 = mês, 1 = ano, 2 = contas
    var vista by remember { mutableStateOf(0) }
    BackHandler(enabled = vista != 0) { vista = 0 }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.aviso) {
        vm.aviso?.let {
            snack.showSnackbar(it, withDismissAction = true)
            vm.aviso = null
        }
    }
    val mes = vm.mes
    val doMes = vm.diasDoMes(mes)
    val t = totais(doMes)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Controlo de Horas") },
                actions = {
                    TextButton(onClick = { vm.abrir(LocalDate.now()) }) {
                        Icon(Icons.Filled.Add, null, tint = Color.White)
                        Text("Hoje", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { vm.carregar() }) { Icon(Icons.Filled.Refresh, "Atualizar") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Valor por hora (${euros(vm.valorHora)})") },
                            leadingIcon = { Icon(Icons.Filled.Euro, null) },
                            onClick = { menu = false; mudarValor = true })
                        if (vm.urlFolha.isNotBlank()) DropdownMenuItem(text = { Text("Abrir a folha") },
                            leadingIcon = { Icon(Icons.Filled.TableChart, null) },
                            onClick = { menu = false; abrirLink(ctx, vm.urlFolha) })
                        DropdownMenuItem(text = { Text("Ligação à folha") },
                            leadingIcon = { Icon(Icons.Filled.Settings, null) },
                            onClick = { menu = false; abrirConfig() })
                    }
                },
                colors = barra()
            )
        },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (vm.aCarregar) LinearProgressIndicator(Modifier.fillMaxWidth())
            TabRow(selectedTabIndex = vista) {
                listOf("Mês", "Ano", "Contas").forEachIndexed { i, nome ->
                    Tab(selected = vista == i, onClick = { vista = i }, text = { Text(nome) })
                }
            }
            if (vista == 1) {
                VistaAno(vm) { m -> vm.mes = m; vista = 0 }
                return@Column
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (vista == 0) 8.dp else 12.dp)
            ) {
                // mês
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.mes = mes.minusMonths(1) }) { Icon(Icons.Filled.ChevronLeft, "Mês anterior") }
                    Text(
                        mesTxt(mes.atDay(1)), Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { vm.mes = mes.plusMonths(1) }) { Icon(Icons.Filled.ChevronRight, "Mês seguinte") }
                }
                val emAtraso = arred(vm.dias.filter { it.dData?.isBefore(mes.atDay(1)) == true }.sumOf { it.falta })
                val aReceber = arred(t.falta + emAtraso)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Total a receber", style = MaterialTheme.typography.labelLarge)
                            if (emAtraso > 0.0) Text("Inclui ${euros(emAtraso)} de meses anteriores",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text(euros(aReceber), fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            color = if (aReceber > 0) CorPorPagar else CorPago)
                    }
                }
                if (vista == 0) {
                Calendario(vm, mes)
                Legenda()
                val nPrev = vm.previstosDoMes(mes).size
                if (nPrev > 0) Text(
                    if (nPrev == 1) "1 dia previsto para trabalhar" else "$nPrev dias previstos para trabalhar",
                    color = CorPrevisto, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { receber = true },
                        modifier = Modifier.weight(1f).height(52.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CorPago)) {
                        Icon(Icons.Filled.Payments, null); Spacer(Modifier.width(6.dp))
                        Text("Recebi um pagamento", textAlign = TextAlign.Center, lineHeight = 16.sp)
                    }
                    OutlinedButton(onClick = { vista = 2 }, modifier = Modifier.weight(1f).height(52.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Filled.Euro, null); Spacer(Modifier.width(6.dp))
                        Text("Contas do mês", textAlign = TextAlign.Center, lineHeight = 16.sp)
                    }
                }
                } else {
                CartaoTotais("Total do mês", t, emAtraso = emAtraso)
                val bonusMes = vm.bonusDoMes(mes)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinhaValor("Bónus recebidos neste mês", euros(bonusMes), forte = true, cor = CorPago)
                        LinhaValor("Bónus recebidos em ${mes.year}", euros(vm.bonusDoAno(mes.year)), cor = CorPago)
                    }
                }
                if (vm.adiantado > 0.0) Text(
                    "Tens ${euros(vm.adiantado)} adiantados: pagam sozinhos os próximos dias que meteres.",
                    color = CorPago, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                Button(onClick = { receber = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CorPago)) {
                    Icon(Icons.Filled.Payments, null); Spacer(Modifier.width(8.dp)); Text("Recebi um pagamento")
                }
                Semanas(vm, mes)
                ListaPagamentos(vm, mes) { anular = it }
                if (t.falta > 0.0) {
                    OutlinedButton(onClick = { confirmarPago = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.DoneAll, null); Spacer(Modifier.width(8.dp)); Text("Marcar o mês todo como pago")
                    }
                }
                MesesDoAno(vm, mes.year) { m -> vm.mes = m }
                }
                Spacer(Modifier.height(if (vista == 0) 8.dp else 24.dp))
            }
        }
    }
    if (receber) DialogoPagamento(vm, fechar = { receber = false })
    anular?.let { p ->
        AlertDialog(
            onDismissRequest = { anular = null },
            title = { Text("Anular este pagamento?") },
            text = { Text("O pagamento de ${euros(p.valor)} sai e os dias que ele pagou voltam a ficar por pagar.") },
            confirmButton = { TextButton(onClick = { anular = null; vm.apagarPagamento(p) }) { Text("Anular", color = CorPorPagar) } },
            dismissButton = { TextButton(onClick = { anular = null }) { Text("Cancelar") } }
        )
    }
    if (mudarValor) DialogoValorHora(vm.valorHora, fechar = { mudarValor = false }) { vm.mudarValorHora(it) }
    if (confirmarPago) {
        AlertDialog(
            onDismissRequest = { confirmarPago = false },
            title = { Text("Marcar como pago?") },
            text = { Text("Todos os dias de ${mesTxt(mes.atDay(1)).lowercase()} ficam pagos na totalidade (${euros(t.valor)}).") },
            confirmButton = { TextButton(onClick = { confirmarPago = false; vm.pagarMes(mes) }) { Text("Sim, está pago") } },
            dismissButton = { TextButton(onClick = { confirmarPago = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun CartaoTotais(titulo: String, t: Totais, destaque: Boolean = false, emAtraso: Double = 0.0) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (destaque) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(titulo, style = MaterialTheme.typography.labelLarge)
                    Text(horasTxt(t.minutos), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (t.dias == 1) "1 dia" else "${t.dias} dias",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            HorizontalDivider()
            LinhaValor("A receber", euros(t.valor))
            LinhaValor("Recebido", euros(t.recebido), cor = CorPago)
            if (emAtraso > 0.0) LinhaValor("Por receber de meses anteriores", euros(emAtraso), cor = CorPorPagar)
            val falta = arred(t.falta + emAtraso)
            LinhaValor("Falta receber", euros(falta), forte = true, cor = if (falta > 0) CorPorPagar else CorPago)
        }
    }
}

@Composable
fun LinhaValor(rotulo: String, valor: String, forte: Boolean = false, cor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth()) {
        Text(rotulo, Modifier.weight(1f), fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal)
        Text(valor, color = cor, fontWeight = if (forte) FontWeight.Bold else FontWeight.Medium)
    }
}

private val NOMES_DIAS = listOf("S", "T", "Q", "Q", "S", "S", "D")

@Composable
private fun Calendario(vm: AppViewModel, mes: YearMonth) {
    val hoje = LocalDate.now()
    val primeiro = mes.atDay(1)
    val vazios = primeiro.dayOfWeek.value - 1
    val total = mes.lengthOfMonth()
    val semanas = (vazios + total + 6) / 7
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth()) {
                NOMES_DIAS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            for (s in 0 until semanas) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (c in 0 until 7) {
                        val n = s * 7 + c - vazios + 1
                        if (n < 1 || n > total) {
                            Spacer(Modifier.weight(1f).height(46.dp))
                        } else {
                            val d = mes.atDay(n)
                            CelulaDia(d, vm.dia(d), vm.previsto(d) != null, d == hoje, Modifier.weight(1f)) { vm.abrir(d) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CelulaDia(d: LocalDate, dia: Dia?, previsto: Boolean, hoje: Boolean, modifier: Modifier, abrir: () -> Unit) {
    val forma = RoundedCornerShape(10.dp)
    val soPrevisto = dia == null && previsto
    val fundo = dia?.let { corEstado(it.estado) } ?: if (soPrevisto) CorPrevisto.copy(alpha = 0.15f) else Color.Transparent
    val texto = when {
        dia != null -> Color.White
        soPrevisto -> CorPrevisto
        else -> MaterialTheme.colorScheme.onSurface
    }
    var m = modifier.height(46.dp).clip(forma).background(fundo, forma)
    if (soPrevisto) m = m.border(2.dp, CorPrevisto, forma)
    if (hoje) m = m.border(2.dp, MaterialTheme.colorScheme.secondary, forma)
    Column(
        m.clickable(onClick = abrir).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("${d.dayOfMonth}", color = texto, fontSize = 14.sp, lineHeight = 15.sp,
            fontWeight = if (hoje) FontWeight.Bold else FontWeight.Normal)
        if (dia != null) Text(horasTxt(dia.minutos), color = texto, fontSize = 11.sp, lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (soPrevisto) Text("Prev.", color = texto, fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (dia != null && dia.notas.isNotBlank()) Icon(Icons.Filled.EditNote, "Tem notas", tint = texto, modifier = Modifier.size(10.dp))
    }
}

/* ---------------- ano inteiro: os 12 meses em pequenino ---------------- */

@Composable
private fun VistaAno(vm: AppViewModel, abrirMes: (YearMonth) -> Unit) {
    var ano by remember { mutableStateOf(vm.mes.year) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { ano-- }) { Icon(Icons.Filled.ChevronLeft, "Ano anterior") }
            Text("$ano", Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { ano++ }) { Icon(Icons.Filled.ChevronRight, "Ano seguinte") }
        }
        Legenda()
        for (linha in 0 until 6) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (c in 0 until 2) {
                    val m = YearMonth.of(ano, linha * 2 + c + 1)
                    MiniMes(vm, m, Modifier.weight(1f)) { abrirMes(m) }
                }
            }
        }
        Text("Toca num mês para o abrir.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MiniMes(vm: AppViewModel, mes: YearMonth, modifier: Modifier, abrir: () -> Unit) {
    val hoje = LocalDate.now()
    val vazios = mes.atDay(1).dayOfWeek.value - 1
    val total = mes.lengthOfMonth()
    val semanas = (vazios + total + 6) / 7
    val t = totais(vm.diasDoMes(mes))
    Card(modifier.clickable(onClick = abrir)) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(mesTxt(mes.atDay(1)).substringBefore(" ").replaceFirstChar { it.uppercase() },
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth()) {
                NOMES_DIAS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            for (s in 0 until 6) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    for (c in 0 until 7) {
                        val n = s * 7 + c - vazios + 1
                        if (s >= semanas || n < 1 || n > total) {
                            Spacer(Modifier.weight(1f).height(18.dp))
                        } else {
                            val d = mes.atDay(n)
                            val dia = vm.dia(d)
                            val previsto = dia == null && vm.previsto(d) != null
                            val forma = RoundedCornerShape(4.dp)
                            var m = Modifier.weight(1f).height(18.dp).clip(forma)
                                .background(dia?.let { corEstado(it.estado) } ?: Color.Transparent, forma)
                            if (previsto) m = m.border(1.dp, CorPrevisto, forma)
                            if (d == hoje) m = m.border(1.5.dp, MaterialTheme.colorScheme.secondary, forma)
                            Box(m, contentAlignment = Alignment.Center) {
                                Text("$n", fontSize = 9.sp, maxLines = 1,
                                    color = if (dia != null) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Text(if (t.dias > 0) "${horasTxt(t.minutos)} · ${euros(t.valor)}" else " ",
                fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Resumo de cada mês do ano: horas, valor, recebido e o que falta. */
@Composable
private fun MesesDoAno(vm: AppViewModel, ano: Int, abrir: (YearMonth) -> Unit) {
    val meses = (1..12).map { YearMonth.of(ano, it) }.map { it to totais(vm.diasDoMes(it)) }
        .filter { it.second.dias > 0 || vm.bonusDoMes(it.first) > 0 }
    if (meses.isEmpty()) return
    val tAno = totais(vm.dias.filter { it.dData?.year == ano })
    Text("Meses de $ano", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            meses.forEachIndexed { i, (m, t) ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().clickable { abrir(m) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(mesTxt(m.atDay(1)).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Medium)
                        Text("Recebido ${euros(t.recebido)}", style = MaterialTheme.typography.bodySmall, color = CorPago)
                        val b = vm.bonusDoMes(m)
                        if (b > 0) Text("Bónus ${euros(b)}", style = MaterialTheme.typography.bodySmall, color = CorPago)
                        if (t.falta > 0) Text("Falta receber ${euros(t.falta)}",
                            style = MaterialTheme.typography.bodySmall, color = CorPorPagar)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(horasTxt(t.minutos), fontWeight = FontWeight.Bold)
                        Text(euros(t.valor), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            HorizontalDivider()
            LinhaValor("Ano: ${horasTxt(tAno.minutos)}", euros(tAno.valor), forte = true)
            LinhaValor("Recebido no ano", euros(tAno.recebido), cor = CorPago)
            LinhaValor("Bónus no ano", euros(vm.bonusDoAno(ano)), cor = CorPago)
            LinhaValor("Falta receber no ano", euros(tAno.falta), cor = if (tAno.falta > 0) CorPorPagar else CorPago)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Legenda() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(Estado.Pago, Estado.Parcial, Estado.PorPagar).forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(corEstado(e)))
                Spacer(Modifier.width(6.dp))
                Text(e.texto, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).border(2.dp, CorPrevisto, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("Previsto", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Total de cada semana (de segunda a domingo) que toca no mês. */
@Composable
private fun Semanas(vm: AppViewModel, mes: YearMonth) {
    var ini = inicioSemana(mes.atDay(1))
    val fim = mes.atEndOfMonth()
    val linhas = mutableListOf<Pair<LocalDate, Totais>>()
    while (!ini.isAfter(fim)) {
        linhas.add(ini to totais(vm.diasEntre(ini, ini.plusDays(6))))
        ini = ini.plusWeeks(1)
    }
    Text("Total por semana", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            linhas.forEachIndexed { i, (a, t) ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${dataCurta(a)} – ${dataCurta(a.plusDays(6))}", fontWeight = FontWeight.Medium)
                        if (t.dias > 0) Text(
                            if (t.falta > 0) "Falta receber ${euros(t.falta)}" else "Tudo pago",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (t.falta > 0) CorPorPagar else CorPago
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(horasTxt(t.minutos), fontWeight = FontWeight.Bold)
                        Text(euros(t.valor), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private fun nomeDia(d: LocalDate) =
    d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, PT).replaceFirstChar { it.uppercase() }

/** Recebi dinheiro: mete o valor e vê logo que dias ficam pagos. */
@Composable
private fun DialogoPagamento(vm: AppViewModel, fechar: () -> Unit) {
    var txt by remember { mutableStateOf("") }
    var notas by remember { mutableStateOf("") }
    var data by remember { mutableStateOf(LocalDate.now()) }
    var adiantamento by remember { mutableStateOf(false) }
    val v = numero(txt)
    val (partes, sobra) = repartir(vm.dias, v ?: 0.0)
    val faltaTudo = arred(vm.dias.sumOf { it.falta })
    Dialog(onDismissRequest = fechar) {
        Card {
            Column(
                Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Recebi um pagamento", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Em dívida: ${euros(faltaTudo)}. O dinheiro paga primeiro os dias mais antigos.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(txt, { txt = it }, label = { Text("Quanto recebeste (€)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                CampoData(data) { data = it }
                OutlinedTextField(notas, { notas = it }, label = { Text("Nota (ex.: dinheiro, transferência)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (partes.isNotEmpty() || sobra > 0) {
                    HorizontalDivider()
                    Text("Fica assim:", fontWeight = FontWeight.SemiBold)
                    partes.forEach { p ->
                        val d = p.dia.dData!!
                        val resto = arred(p.dia.falta - p.poe)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape)
                                .background(corEstado(if (p.ficaPago) Estado.Pago else Estado.Parcial)))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${nomeDia(d)}, ${dataCurta(d)} · ${horasTxt(p.dia.minutos)}", fontWeight = FontWeight.Medium)
                                Text(if (p.ficaPago) "Fica pago" else "Fica a faltar ${euros(resto)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (p.ficaPago) CorPago else CorParcial)
                            }
                            Text(euros(p.poe), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    val depois = arred(faltaTudo - (v ?: 0.0) + sobra)
                    LinhaValor("Continua em dívida", euros(depois), forte = true,
                        cor = if (depois > 0) CorPorPagar else CorPago)
                    if (sobra > 0) {
                        HorizontalDivider()
                        Text("Sobram ${euros(sobra)}. O que fazer com eles?", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().clickable { adiantamento = false }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !adiantamento, onClick = { adiantamento = false })
                            Column {
                                Text("Bónus", fontWeight = FontWeight.Medium)
                                Text("Ficam para mim, não contam para os próximos dias.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(Modifier.fillMaxWidth().clickable { adiantamento = true }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = adiantamento, onClick = { adiantamento = true })
                            Column {
                                Text("Adiantamento", fontWeight = FontWeight.Medium)
                                Text("Pagam sozinhos os próximos dias de trabalho.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = fechar) { Text("Cancelar") }
                    Button(enabled = v != null && v > 0, onClick = {
                        fechar(); vm.registarPagamento(v!!, data, notas.trim(), adiantamento && sobra > 0)
                    }) { Text("Registar") }
                }
            }
        }
    }
}

/** Histórico dos pagamentos recebidos neste mês, com os dias que cada um pagou. */
@Composable
private fun ListaPagamentos(vm: AppViewModel, mes: YearMonth, anular: (Pagamento) -> Unit) {
    val lista = vm.pagamentos.filter { p -> p.dData?.let { YearMonth.from(it) == mes } == true }
    Text("Pagamentos recebidos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (lista.isEmpty()) Text("Nenhum pagamento neste mês.", Modifier.padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            lista.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${dataCurta(p.dData!!)} · ${euros(p.valor)}", fontWeight = FontWeight.Bold)
                            if (p.notas.isNotBlank()) Text(p.notas, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { anular(p) }) { Icon(Icons.Filled.Delete, "Anular", tint = CorPorPagar) }
                    }
                    p.partes.forEach { (data, v) ->
                        val d = dataOuNull(data) ?: return@forEach
                        val dia = vm.dia(d)
                        Row(Modifier.fillMaxWidth()) {
                            Text("  ${nomeDia(d)}, ${dataCurta(d)}" + (dia?.let { " · ${horasTxt(it.minutos)}" } ?: ""),
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text(euros(v), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (p.sobrou > 0) Text(
                        if (p.adiantamento) "  Adiantamento por usar: ${euros(p.sobrou)}" else "  Bónus: ${euros(p.sobrou)}",
                        style = MaterialTheme.typography.bodySmall, color = CorPago, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DialogoValorHora(atual: Double, fechar: () -> Unit, guardar: (Double) -> Unit) {
    var txt by remember { mutableStateOf(numeroCampo(atual)) }
    val v = numero(txt)
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Valor por hora") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("É o valor que aparece nos dias novos. Os dias já guardados ficam com o valor que tinham.")
                OutlinedTextField(txt, { txt = it }, label = { Text("€ por hora") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { TextButton(enabled = v != null && v >= 0, onClick = { fechar(); guardar(v!!) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } }
    )
}

/* ---------------- editor de um dia ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorDia(vm: AppViewModel, inicial: Dia) {
    var dataTxt by remember(inicial) { mutableStateOf(inicial.data) }
    var me by remember(inicial) { mutableStateOf(inicial.me) }
    var ms by remember(inicial) { mutableStateOf(inicial.ms) }
    var te by remember(inicial) { mutableStateOf(inicial.te) }
    var ts by remember(inicial) { mutableStateOf(inicial.ts) }
    var horasTxtCampo by remember(inicial) { mutableStateOf(if (inicial.usaRelogios) "" else horasCampo(inicial.minutosDiretos)) }
    var vhTxt by remember(inicial) { mutableStateOf(numeroCampo(inicial.valorHora)) }
    var recTxt by remember(inicial) { mutableStateOf(if (inicial.recebido > 0) numeroCampo(inicial.recebido) else "") }
    var notas by remember(inicial) { mutableStateOf(inicial.notas) }
    var confirmarApagar by remember { mutableStateOf(false) }

    val atual = Dia(
        row = inicial.row, data = dataTxt, me = me, ms = ms, te = te, ts = ts,
        minutosDiretos = lerHoras(horasTxtCampo),
        valorHora = numero(vhTxt) ?: 0.0, recebido = numero(recTxt) ?: 0.0, notas = notas.trim()
    )
    val d = atual.dData ?: LocalDate.now()
    val manhaIncompleta = me.isNotBlank() != ms.isNotBlank()
    val tardeIncompleta = te.isNotBlank() != ts.isNotBlank()
    val podeGuardar = atual.minutos > 0 && !manhaIncompleta && !tardeIncompleta && numero(vhTxt) != null

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (inicial.row > 0) "Alterar dia" else "Novo dia") },
            navigationIcon = { IconButton(onClick = { vm.emEdicao = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
            actions = {
                if (inicial.row > 0) IconButton(onClick = { confirmarApagar = true }) { Icon(Icons.Filled.Delete, "Apagar") }
            },
            colors = barra()
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CampoData(d) { nova ->
                // Se esse dia já estiver registado, abre-o; senão muda só a data.
                val existente = vm.dia(nova)
                if (existente != null && existente.row != inicial.row) vm.emEdicao = existente
                else dataTxt = nova.toString()
            }

            // dia previsto (só para dias ainda sem horas)
            if (inicial.row == 0) {
                val jaPrevisto = vm.previsto(d) != null
                Card(
                    colors = CardDefaults.cardColors(containerColor = CorPrevisto.copy(alpha = 0.10f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (jaPrevisto) "Este dia está marcado como previsto." else "Ainda não trabalhaste neste dia?",
                            fontWeight = FontWeight.SemiBold, color = CorPrevisto
                        )
                        Text(
                            if (jaPrevisto) "Quando o trabalhares, mete as horas e guarda: deixa de estar previsto."
                            else "Marca-o como previsto para saberes que contas ir trabalhar. Não conta para as horas nem para o dinheiro.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = { vm.marcarPrevisto(dataTxt, !jaPrevisto, notas.trim()) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(if (jaPrevisto) Icons.Filled.EventBusy else Icons.Filled.EventAvailable, null, tint = CorPrevisto)
                            Spacer(Modifier.width(8.dp))
                            Text(if (jaPrevisto) "Tirar de previsto" else "Vou trabalhar neste dia", color = CorPrevisto)
                        }
                    }
                }
            }

            // relógios
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Horas trabalhadas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    LinhaRelogio("Manhã", me, ms, atual.minutosManha, { me = it; horasTxtCampo = "" }, { ms = it; horasTxtCampo = "" })
                    LinhaRelogio("Tarde", te, ts, atual.minutosTarde, { te = it; horasTxtCampo = "" }, { ts = it; horasTxtCampo = "" })
                    if (manhaIncompleta || tardeIncompleta) Text(
                        "Falta a hora de " + if ((me.isNotBlank() && ms.isBlank()) || (te.isNotBlank() && ts.isBlank())) "saída." else "entrada.",
                        color = CorPorPagar, style = MaterialTheme.typography.bodySmall
                    )
                    if (!atual.usaRelogios) {
                        Text("Ou mete só o total de horas do dia:", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            horasTxtCampo, { horasTxtCampo = it }, label = { Text("Horas (ex.: 1 ou 1,5)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Total do dia", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(horasTxt(atual.minutos), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // pagamento
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pagamento", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (atual.minutos > 0) EtiquetaEstado(atual.estado)
                    }
                    OutlinedTextField(
                        vhTxt, { vhTxt = it }, label = { Text("€ por hora") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    LinhaValor("${horasTxt(atual.minutos)} × ${euros(atual.valorHora)}", euros(atual.valor), forte = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            recTxt, { recTxt = it }, label = { Text("Recebido (€)") }, singleLine = true,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        FilledTonalButton(onClick = { recTxt = numeroCampo(atual.valor) }, enabled = atual.valor > 0) { Text("Pago tudo") }
                    }
                    LinhaValor("Falta receber", euros(atual.falta), forte = true, cor = if (atual.falta > 0) CorPorPagar else CorPago)
                    val pags = vm.pagamentosDoDia(inicial.data)
                    if (pags.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Quando foi pago:", style = MaterialTheme.typography.labelLarge)
                        pags.forEach { (p, v) ->
                            Column(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${euros(v)} pagos a ${dataCurta(p.dData!!)}", Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold, color = CorPago)
                                }
                                Text("Num pagamento de ${euros(p.valor)}" +
                                        (if (p.adiantamento) " (dinheiro adiantado)" else if (p.sobrou > 0) " (com ${euros(p.sobrou)} de bónus)" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EditNote, null); Spacer(Modifier.width(8.dp))
                        Text("Notas do dia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        notas, { notas = it }, placeholder = { Text("Escreve o que quiseres sobre este dia…") },
                        modifier = Modifier.fillMaxWidth(), minLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                    )
                }
            }

            Button(onClick = { vm.guardar(atual) }, enabled = podeGuardar, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text("Guardar")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmarApagar) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar este dia?") },
            text = { Text("${dataLonga(d)} sai da folha.") },
            confirmButton = { TextButton(onClick = { confirmarApagar = false; vm.apagar(inicial) }) { Text("Apagar", color = CorPorPagar) } },
            dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun EtiquetaEstado(e: Estado) {
    Text(
        e.texto, color = Color.White, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(corEstado(e)).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Um "relógio": entrada e saída, com o subtotal à direita. */
@Composable
private fun LinhaRelogio(
    titulo: String, entrada: String, saida: String, minutos: Int,
    mudarEntrada: (String) -> Unit, mudarSaida: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            if (minutos > 0) Text(horasTxt(minutos), fontWeight = FontWeight.SemiBold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoHora("Entrada", entrada, Modifier.weight(1f), mudarEntrada)
            BotaoHora("Saída", saida, Modifier.weight(1f), mudarSaida)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BotaoHora(rotulo: String, valor: String, modifier: Modifier, mudar: (String) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { aberto = true }, modifier = modifier.height(56.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rotulo, style = MaterialTheme.typography.labelSmall)
            Text(valor.ifBlank { "--:--" }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    if (aberto) {
        val ini = minutosDe(valor)
        val st = rememberTimePickerState(
            initialHour = ini?.div(60) ?: if (rotulo == "Entrada") 8 else 17,
            initialMinute = ini?.rem(60) ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { aberto = false },
            title = { Text(rotulo) },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(st) } },
            confirmButton = {
                TextButton(onClick = {
                    mudar(st.hour.toString().padStart(2, '0') + ":" + st.minute.toString().padStart(2, '0'))
                    aberto = false
                }) { Text("OK") }
            },
            dismissButton = {
                Row {
                    if (valor.isNotBlank()) TextButton(onClick = { mudar(""); aberto = false }) { Text("Limpar") }
                    TextButton(onClick = { aberto = false }) { Text("Cancelar") }
                }
            }
        )
    }
}

private fun paraMillis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun deMillis(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoData(d: LocalDate, mudar: (LocalDate) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Icon(Icons.Filled.CalendarMonth, null); Spacer(Modifier.width(8.dp))
        Text(dataLonga(d), fontSize = 16.sp)
    }
    if (aberto) {
        val st = rememberDatePickerState(initialSelectedDateMillis = paraMillis(d))
        DatePickerDialog(
            onDismissRequest = { aberto = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { mudar(deMillis(it)) }
                    aberto = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { aberto = false }) { Text("Cancelar") } }
        ) { DatePicker(st, showModeToggle = true) }
    }
}

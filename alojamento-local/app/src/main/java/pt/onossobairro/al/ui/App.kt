package pt.onossobairro.al.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import pt.onossobairro.al.*
import java.time.LocalDate

const val URL_FOLHA = "https://docs.google.com/spreadsheets/d/1VC_zcIs8JkfJ5ICteeseW0yTzjIvgSiN7_uniZoVp3M/edit"

private enum class Aba(val titulo: String, val icone: ImageVector) {
    Inicio("Início", Icons.Filled.Home),
    Reservas("Reservas", Icons.AutoMirrored.Filled.List),
    Calendario("Calendário", Icons.Filled.CalendarMonth),
    Despesas("Despesas", Icons.Filled.Receipt),
    Resumo("Resumo", Icons.Filled.BarChart)
}

@Composable
fun App(vm: AppViewModel) {
    var config by remember { mutableStateOf(!vm.configurado) }
    when {
        config -> Configuracao(vm, podeVoltar = vm.configurado) { config = false }
        vm.emEdicao != null -> {
            BackHandler { vm.emEdicao = null }
            EditorReserva(vm, vm.emEdicao!!)
        }
        else -> Principal(vm) { config = true }
    }
    if (!config && vm.emEdicao == null && vm.mostrarAlerta && vm.carregado) {
        AlertaProxima(vm)
    } else if (!config && vm.emEdicao == null && vm.mostrarAlertas) {
        ListaAlertas(vm)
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

/* ---------------- alerta ao abrir ---------------- */

@Composable
private fun AlertaProxima(vm: AppViewModel) {
    val hoje = vm.hoje
    val p = vm.proxima
    val casa = vm.emCasa
    val siba = vm.porComunicar
    val fechar = { vm.mostrarAlerta = false }
    AlertDialog(
        onDismissRequest = fechar,
        icon = { Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (p != null) "Próxima reserva" else "Reservas") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                casa.forEach { r ->
                    Faixa(Icons.Filled.Home, Certo,
                        "Em casa agora: ${r.titular.ifBlank { "reserva ${r.numero}" }} — sai ${quandoFalta(r.dSaida!!, hoje)} (${dataCurta(r.dSaida)})")
                }
                if (p != null) {
                    val d = p.dEntrada!!
                    Text(quandoFalta(d, hoje).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Text(dataLonga(d), style = MaterialTheme.typography.titleMedium)
                    ResumoReserva(p)
                    val depois = vm.futuras.size - 1
                    if (depois > 0) Text(
                        if (depois == 1) "Depois desta há mais 1 reserva marcada." else "Depois desta há mais $depois reservas marcadas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text("Não há reservas marcadas para os próximos dias.", style = MaterialTheme.typography.bodyLarge)
                }
                if (siba.isNotEmpty()) {
                    Faixa(Icons.Filled.Badge, Aviso,
                        if (siba.size == 1) "1 reserva com hóspedes estrangeiros por comunicar ao SIBA."
                        else "${siba.size} reservas com hóspedes estrangeiros por comunicar ao SIBA.")
                }
            }
        },
        confirmButton = {
            if (p != null) TextButton(onClick = { fechar(); vm.emEdicao = p }) { Text("Ver reserva") }
            else TextButton(onClick = { fechar(); vm.novaReserva() }) { Text("Nova reserva") }
        },
        dismissButton = { TextButton(onClick = fechar) { Text("OK") } }
    )
}

@Composable
fun Faixa(icone: ImageVector, cor: Color, texto: String) {
    Row(
        Modifier.fillMaxWidth().background(cor.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icone, null, tint = cor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ResumoReserva(r: Reserva) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(r.titular.ifBlank { "(sem nome)" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val partes = buildList {
            r.numHospedes?.let { add(if (it == 1.0) "1 hóspede" else "${it.toInt()} hóspedes") }
            r.nNoites?.let { add(if (it == 1L) "1 noite" else "$it noites") }
            if (r.plataforma.isNotBlank()) add(r.plataforma)
        }
        if (partes.isNotEmpty()) Text(partes.joinToString(" · "))
        Text("Entrada ${dataCurta(r.dEntrada)} · Saída ${dataCurta(r.dSaida)}", style = MaterialTheme.typography.bodySmall)
        if (r.valor != null) Text("Valor ${euro(r.valor)}" + (r.pagamento.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall)
    }
}

/* ---------------- alertas (entrada hoje e nos 4 dias antes) ---------------- */

/** Sininho na barra de cima, com o número de reservas a entrar nos próximos dias. */
@Composable
private fun Sininho(vm: AppViewModel) {
    val n = vm.alertas.size
    IconButton(onClick = { vm.mostrarAlertas = true }) {
        BadgedBox(badge = {
            if (n > 0) Badge(containerColor = Ocre, contentColor = Color.White) { Text("$n") }
        }) {
            Icon(if (n > 0) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone, "Alertas")
        }
    }
}

@Composable
private fun ListaAlertas(vm: AppViewModel) {
    val hoje = vm.hoje
    val lista = vm.alertas
    val fechar = { vm.mostrarAlertas = false }
    AlertDialog(
        onDismissRequest = fechar,
        icon = { Icon(Icons.Filled.NotificationsActive, null, tint = Aviso) },
        title = { Text("Alertas") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lista.isEmpty()) Text("Não há entradas nem saídas hoje nem nos próximos ${Alertas.DIAS_ANTES} dias, e não falta comunicar nada ao SIBA.")
                lista.forEach { a -> CartaoAlerta(a) { fechar(); vm.emEdicao = a.r } }
                Text("Entradas e saídas: alerta no próprio dia e nos ${Alertas.DIAS_ANTES} dias antes. " +
                    "SIBA: a partir do dia da entrada, até marcares \"Já comuniquei\". " +
                    "Também recebes uma notificação com som às 10h.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = fechar) { Text("OK") } }
    )
}

@Composable
fun CartaoAlerta(a: Alertas.Alerta, abrir: () -> Unit) {
    val cor = if (a.urgente) Aviso else Ocre
    val icone = when (a.tipo) {
        Alertas.Tipo.ENTRADA -> Icons.AutoMirrored.Filled.Login
        Alertas.Tipo.SAIDA -> Icons.AutoMirrored.Filled.Logout
        Alertas.Tipo.SIBA -> Icons.Filled.Badge
    }
    Card(
        Modifier.fillMaxWidth().clickable(onClick = abrir),
        colors = CardDefaults.cardColors(containerColor = cor)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icone, null, tint = Color.White, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(a.titulo, color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall)
                Text(a.texto, color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun barra() = TopAppBarDefaults.topAppBarColors(
    containerColor = Vinho, titleContentColor = Color.White,
    navigationIconContentColor = Color.White, actionIconContentColor = Color.White
)

/* ---------------- ecrã principal ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Principal(vm: AppViewModel, abrirConfig: () -> Unit) {
    val ctx = LocalContext.current
    var aba by rememberSaveable { mutableStateOf(Aba.Inicio) }
    var menu by remember { mutableStateOf(false) }
    var novaDespesa by remember { mutableStateOf<Despesa?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.aviso) {
        vm.aviso?.let {
            snack.showSnackbar(it, withDismissAction = true)
            vm.aviso = null
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("O Nosso Bairro · AL") },
                actions = {
                    Sininho(vm)
                    IconButton(onClick = { vm.carregar() }) { Icon(Icons.Filled.Refresh, "Atualizar") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Próxima reserva") }, leadingIcon = { Icon(Icons.Filled.NotificationsActive, null) },
                            onClick = { menu = false; vm.mostrarAlerta = true })
                        DropdownMenuItem(text = { Text("Abrir o SIBA") }, leadingIcon = { Icon(Icons.Filled.Badge, null) },
                            onClick = { menu = false; abrirLink(ctx, SIBA_URL) })
                        DropdownMenuItem(text = { Text("Abrir a folha") }, leadingIcon = { Icon(Icons.Filled.TableChart, null) },
                            onClick = { menu = false; abrirLink(ctx, URL_FOLHA) })
                        DropdownMenuItem(text = { Text("Ligação à folha") }, leadingIcon = { Icon(Icons.Filled.Settings, null) },
                            onClick = { menu = false; abrirConfig() })
                    }
                },
                colors = barra()
            )
        },
        bottomBar = {
            NavigationBar {
                Aba.entries.forEach { a ->
                    NavigationBarItem(selected = aba == a, onClick = { aba = a },
                        icon = { Icon(a.icone, null) }, label = { Text(a.titulo, maxLines = 1, softWrap = false, fontSize = 11.sp) })
                }
            }
        },
        floatingActionButton = {
            when (aba) {
                Aba.Inicio, Aba.Reservas, Aba.Calendario -> ExtendedFloatingActionButton(
                    onClick = { vm.novaReserva() }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Nova reserva") })
                Aba.Despesas -> ExtendedFloatingActionButton(
                    onClick = { novaDespesa = Despesa(data = LocalDate.now().toString(), temFatura = "Sim") },
                    icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Nova despesa") })
                else -> {}
            }
        },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (vm.aCarregar) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (aba) {
                Aba.Inicio -> Inicio(vm)
                Aba.Reservas -> ListaReservas(vm)
                Aba.Calendario -> Calendario(vm)
                Aba.Despesas -> ListaDespesas(vm) { novaDespesa = it }
                Aba.Resumo -> Resumo(vm)
            }
        }
    }
    novaDespesa?.let { d -> EditorDespesa(vm, d) { novaDespesa = null } }
}

/* ---------------- início ---------------- */

@Composable
private fun Inicio(vm: AppViewModel) {
    val hoje = vm.hoje
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(dataLonga(hoje).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
        if (!vm.carregado) {
            Text("A carregar as reservas…")
            return@Column
        }
        if (vm.alertas.isNotEmpty()) {
            Titulo("Alertas")
            vm.alertas.forEach { a ->
                CartaoAlerta(a) { vm.emEdicao = a.r }
            }
        }
        if (vm.emCasa.isNotEmpty()) Titulo("Em casa agora")
        vm.emCasa.forEach { r ->
            CartaoReserva(r, hoje, destaque = true) { vm.emEdicao = r }
        }
        Titulo("Próxima reserva")
        val p = vm.proxima
        if (p == null) {
            Text("Não há reservas marcadas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            CartaoReserva(p, hoje, destaque = true) { vm.emEdicao = p }
        }
        if (vm.porComunicar.isNotEmpty()) {
            Titulo("Por comunicar ao SIBA")
            vm.porComunicar.forEach { r -> CartaoReserva(r, hoje) { vm.emEdicao = r } }
        }
        val seguintes = vm.futuras.drop(1)
        if (seguintes.isNotEmpty()) {
            Titulo("Seguintes")
            seguintes.take(10).forEach { r -> CartaoReserva(r, hoje) { vm.emEdicao = r } }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
fun Titulo(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun CartaoReserva(r: Reserva, hoje: LocalDate, destaque: Boolean = false, abrir: () -> Unit) {
    val d = r.dEntrada
    Card(
        Modifier.fillMaxWidth().clickable(onClick = abrir),
        colors = if (destaque) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.width(62.dp).background(corPlataforma(r.plataforma), RoundedCornerShape(10.dp)).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(d?.dayOfMonth?.toString() ?: "?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(d?.month?.getDisplayName(java.time.format.TextStyle.SHORT, PT)?.trimEnd('.') ?: "", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                ResumoReserva(r)
                val estado = when {
                    r.cancelada -> "Cancelada"
                    r.emCasa(hoje) -> "Em casa · sai ${quandoFalta(r.dSaida!!, hoje)}"
                    d != null && !d.isBefore(hoje) -> "Entra ${quandoFalta(d, hoje)}"
                    else -> null
                }
                if (estado != null) Text(estado, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium)
                if (r.faltaSiba) Text("⚠ Falta comunicar ao SIBA", color = Aviso, style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (Alertas.daReserva(r, hoje).isNotEmpty())
                    Icon(Icons.Filled.NotificationsActive, "Alerta", tint = Aviso, modifier = Modifier.size(22.dp))
                Text("Nº ${r.numero}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/* ---------------- reservas ---------------- */

@Composable
private fun ListaReservas(vm: AppViewModel) {
    val hoje = vm.hoje
    var passadas by rememberSaveable { mutableStateOf(false) }
    val todas = vm.reservas.sortedBy { it.dEntrada ?: LocalDate.MAX }
    val futuras = todas.filter { val s = it.dSaida; s == null || !s.isBefore(hoje) }
    val antigas = todas.filter { val s = it.dSaida; s != null && s.isBefore(hoje) }.reversed()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !passadas, onClick = { passadas = false }, label = { Text("Atuais e futuras (${futuras.size})") })
            FilterChip(selected = passadas, onClick = { passadas = true }, label = { Text("Passadas (${antigas.size})") })
        }
        val lista = if (passadas) antigas else futuras
        if (lista.isEmpty()) Text("Não há reservas aqui.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        lista.forEach { r -> CartaoReserva(r, hoje) { vm.emEdicao = r } }
        Spacer(Modifier.height(80.dp))
    }
}

/* ---------------- despesas ---------------- */

@Composable
private fun ListaDespesas(vm: AppViewModel, editar: (Despesa) -> Unit) {
    val lista = vm.despesas.sortedByDescending { it.data }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (lista.isEmpty()) Text("Ainda não há despesas registadas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        lista.forEach { d ->
            Card(Modifier.fillMaxWidth().clickable { editar(d) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.descricao.ifBlank { d.categoria.ifBlank { "Despesa" } }, fontWeight = FontWeight.SemiBold)
                        Text(listOf(dataCurtaTxt(d.data), d.categoria, d.fornecedor).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text(euro(d.valor), fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun EditorDespesa(vm: AppViewModel, inicial: Despesa, fechar: () -> Unit) {
    var d by remember { mutableStateOf(inicial) }
    var valor by remember { mutableStateOf(fmtNum(inicial.valor)) }
    var confirmarApagar by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = fechar) {
        Card {
            Column(
                Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (inicial.row == 0) "Nova despesa" else "Editar despesa", style = MaterialTheme.typography.titleLarge)
                CampoData("Data", d.data) { d = d.copy(data = it) }
                Escolha("Categoria", d.categoria, CATEGORIAS) { d = d.copy(categoria = it) }
                Campo("Descrição", d.descricao) { d = d.copy(descricao = it) }
                Campo("Fornecedor", d.fornecedor, nomes = true) { d = d.copy(fornecedor = it) }
                Campo("Valor (€)", valor, numero = true) { valor = it }
                Escolha("Tem fatura", d.temFatura, listOf("Sim", "Não")) { d = d.copy(temFatura = it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (inicial.row != 0) TextButton(onClick = { confirmarApagar = true }) { Text("Apagar", color = Aviso) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = fechar) { Text("Cancelar") }
                    Button(onClick = { vm.guardarDespesa(d.copy(valor = parseNum(valor))) { fechar() } },
                        enabled = d.data.isNotBlank() && parseNum(valor) != null) { Text("Guardar") }
                }
            }
        }
    }
    if (confirmarApagar) AlertDialog(
        onDismissRequest = { confirmarApagar = false },
        title = { Text("Apagar esta despesa?") },
        text = { Text("A linha fica vazia na folha.") },
        confirmButton = { TextButton(onClick = { confirmarApagar = false; vm.apagarDespesa(inicial); fechar() }) { Text("Apagar", color = Aviso) } },
        dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Cancelar") } }
    )
}

/* ---------------- resumo ---------------- */

@Composable
private fun Resumo(vm: AppViewModel) {
    var ano by rememberSaveable { mutableIntStateOf(LocalDate.now().year) }
    val linhas = resumoDoAno(ano, vm.reservas, vm.despesas)
    val anosComDados = (vm.reservas.mapNotNull { it.dEntrada?.year } + vm.despesas.mapNotNull { dataOuNull(it.data)?.year }).toSet()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { ano-- }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Ano anterior") }
            Text("$ano", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton(onClick = { ano++ }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Ano seguinte") }
        }
        if (anosComDados.isNotEmpty()) Text("Anos com registos: " + anosComDados.sorted().joinToString(", "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val t = LinhaResumo(0, linhas.sumOf { it.reservas }, linhas.sumOf { it.noites }, linhas.sumOf { it.bruto },
            linhas.sumOf { it.comissoes }, linhas.sumOf { it.ivaAlojamento }, linhas.sumOf { it.liquido }, linhas.sumOf { it.despesas })
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Total do ano", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                LinhaValor("Reservas", "${t.reservas}")
                LinhaValor("Noites", "${t.noites}")
                LinhaValor("Receita bruta", euro(t.bruto))
                LinhaValor("Comissões", euro(t.comissoes))
                LinhaValor("IVA do alojamento", euro(t.ivaAlojamento))
                LinhaValor("Receita líquida", euro(t.liquido))
                LinhaValor("Despesas", euro(t.despesas))
                HorizontalDivider()
                LinhaValor("Resultado", euro(t.resultado), forte = true)
            }
        }
        linhas.filter { it.reservas > 0 || it.despesas != 0.0 }.forEach { l ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(MESES[l.mes - 1], fontWeight = FontWeight.Bold)
                    val ocupacao = l.noites * 100.0 / java.time.YearMonth.of(ano, l.mes).lengthOfMonth()
                    LinhaValor("Reservas · noites · ocupação", "${l.reservas} · ${l.noites} · ${"%.0f".format(ocupacao)}%")
                    LinhaValor("Receita líquida", euro(l.liquido))
                    LinhaValor("Despesas", euro(l.despesas))
                    LinhaValor("Resultado", euro(l.resultado), forte = true)
                }
            }
        }
        if (linhas.none { it.reservas > 0 || it.despesas != 0.0 }) Text("Sem reservas nem despesas em $ano.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun LinhaValor(rotulo: String, valor: String, forte: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(rotulo, Modifier.weight(1f), fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal)
        Text(valor, fontWeight = if (forte) FontWeight.Bold else FontWeight.Medium)
    }
}

package pt.ponte.despesas.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import pt.ponte.despesas.AppViewModel
import pt.ponte.despesas.MESES
import java.io.File

private enum class Aba(val titulo: String, val icone: ImageVector) {
    Leituras("Leituras", Icons.Filled.Speed),
    Faturas("Faturas", Icons.Filled.Description),
    Luz("Luz", Icons.Filled.Bolt),
    Contas("Contas", Icons.Filled.Euro),
    Ano("Ano", Icons.Filled.CalendarMonth),
    Arquivo("Arquivo", Icons.Filled.Inventory2)
}

@Composable
fun App(vm: AppViewModel) {
    var config by remember { mutableStateOf(!vm.configurado) }
    if (config) {
        Configuracao(vm, podeVoltar = vm.configurado) { config = false }
    } else {
        Principal(vm) { config = true }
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
            // Só desaparece quando carregas em OK.
            onDismissRequest = {},
            confirmButton = { TextButton(onClick = { vm.erro = null }) { Text("OK") } },
            title = { Text("Atenção") },
            text = { Text(msg) }
        )
    }
    // Avisos: ficam no ecrã até carregares em OK.
    if (vm.erro == null) {
        val av = vm.aviso ?: avisoGlobal
        if (av != null) {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {
                    TextButton(onClick = { if (vm.aviso != null) vm.aviso = null else avisoGlobal = null }) { Text("OK") }
                },
                title = { Text("Aviso") },
                text = { Text(av) }
            )
        }
    }
    DialogoTipo(vm)
    vm.conflitoFatura?.let { c ->
        val tipo = pt.ponte.despesas.nomeTipo(c.pendente.tipo)
        val certo = "${MESES[c.mesCerto - 1]} ${c.anoCerto}"
        val atual = "${MESES[c.mesAtual - 1]} ${c.anoAtual}"
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (c.anoDiferente) "⚠ Fatura de outro ano" else "⚠ Fatura de outro mês") },
            text = {
                Text(
                    "Esta fatura da $tipo ${c.motivo}, " +
                        "por isso devia ir para a folha de $certo.\n\nEstás em $atual. Onde a queres pôr?"
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (c.anoCerto in vm.anos) {
                        Button(onClick = { vm.conflitoIrParaCerto() }) { Text("Pôr em $certo") }
                    }
                    TextButton(onClick = { vm.conflitoDeixarAqui() }) { Text("Deixar em $atual") }
                    TextButton(onClick = { vm.conflitoCancelar() }) { Text("Cancelar") }
                }
            }
        )
    }
}

@Composable
private fun DialogoTipo(vm: AppViewModel) {
    val c = vm.conflitoTipo ?: return
    val escolhido = pt.ponte.despesas.nomeTipo(c.pendente.tipo)
    val detetado = pt.ponte.despesas.nomeTipo(c.tipoDetetado)
    AlertDialog(
        onDismissRequest = {},
        title = { Text("⚠ Fatura no sítio errado?") },
        text = {
            Text("Puseste esta fatura na $escolhido, mas parece ser uma fatura da $detetado.\n\nOnde a queres pôr?")
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                Button(onClick = { vm.tipoMudar() }) { Text("Pôr na $detetado") }
                TextButton(onClick = { vm.tipoDeixar() }) { Text("Deixar na $escolhido") }
                TextButton(onClick = { vm.tipoCancelar() }) { Text("Cancelar") }
            }
        }
    )
}

/** Aviso mostrado de qualquer ecrã; fica até carregares em OK. */
var avisoGlobal by mutableStateOf<String?>(null)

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
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Pinho, titleContentColor = androidx.compose.ui.graphics.Color.White,
                navigationIconContentColor = androidx.compose.ui.graphics.Color.White)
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

/* ---------------- ecrã principal ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Principal(vm: AppViewModel, abrirConfig: () -> Unit) {
    var aba by rememberSaveable { mutableStateOf(Aba.Leituras) }
    var menuAno by remember { mutableStateOf(false) }
    val porGuardar = vm.edits.size + vm.pendentes.size

    // Fatura que veio de outra aplicação ("Partilhar" ou "Abrir com"): pergunta de que tipo é.
    val ctx = LocalContext.current
    vm.faturaPartilhada?.let { uri ->
        AlertDialog(
            onDismissRequest = { vm.faturaPartilhada = null },
            title = { Text("📎 Anexar esta fatura") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Vai para a folha de:", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.mudarMes(-1) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mês anterior") }
                        Text("${MESES[vm.mes - 1]} ${vm.ano}", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        IconButton(onClick = { vm.mudarMes(1) }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Mês seguinte") }
                    }
                    Text("(a fatura de novembro vai para a folha de dezembro)", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text("Que fatura é?", style = MaterialTheme.typography.bodyMedium)
                    listOf(Triple("luz", "💡 Luz", CorLuz), Triple("agua", "💧 Água", CorAgua),
                        Triple("internet", "🌐 Internet", CorInternet)).forEach { (tipo, nome, cor) ->
                        Button(
                            onClick = {
                                vm.faturaPartilhada = null
                                aba = Aba.Faturas
                                vm.lerFatura(ctx, tipo, uri)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = cor,
                                contentColor = androidx.compose.ui.graphics.Color.White),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(nome, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { vm.faturaPartilhada = null }) { Text("Cancelar") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.mudarMes(-1) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mês anterior") }
                        TextButton(onClick = { menuAno = true }) {
                            Text("${MESES[vm.mes - 1]} ${vm.ano}", style = MaterialTheme.typography.titleMedium,
                                color = androidx.compose.ui.graphics.Color.White)
                        }
                        DropdownMenu(menuAno, { menuAno = false }) {
                            vm.anos.forEach { a ->
                                DropdownMenuItem(text = { Text("Folha de $a") }, onClick = { menuAno = false; vm.escolherAno(a) })
                            }
                        }
                        IconButton(onClick = { vm.mudarMes(1) }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Mês seguinte") }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.carregar() }) { Icon(Icons.Filled.Refresh, "Atualizar") }
                    IconButton(onClick = abrirConfig) { Icon(Icons.Filled.Settings, "Configuração") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Pinho,
                    titleContentColor = androidx.compose.ui.graphics.Color.White,
                    actionIconContentColor = androidx.compose.ui.graphics.Color.White,
                    navigationIconContentColor = androidx.compose.ui.graphics.Color.White
                )
            )
        },
        bottomBar = {
            NavigationBar {
                Aba.entries.forEach { a ->
                    NavigationBarItem(
                        selected = aba == a, onClick = { aba = a },
                        icon = { Icon(a.icone, null) },
                        label = { Text(a.titulo, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                        alwaysShowLabel = true
                    )
                }
            }
        },
        floatingActionButton = {
            if (porGuardar > 0 && aba != Aba.Arquivo) {
                Column(horizontalAlignment = Alignment.End) {
                    SmallFloatingActionButton(onClick = { vm.descartar() }) { Icon(Icons.AutoMirrored.Filled.Undo, "Descartar alterações") }
                    Spacer(Modifier.height(10.dp))
                    ExtendedFloatingActionButton(
                        onClick = { vm.guardar() },
                        icon = { Icon(Icons.Filled.Save, null) },
                        text = { Text("Guardar ($porGuardar)") },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val d = vm.dados
            if (aba == Aba.Arquivo) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EcraArquivo(vm)
                    Spacer(Modifier.height(24.dp))
                }
            } else if (d == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (vm.aCarregar) CircularProgressIndicator()
                    else Button(onClick = { vm.carregar() }) { Text("Carregar") }
                }
            } else {
                if (vm.aCarregar) LinearProgressIndicator(Modifier.fillMaxWidth())
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvisoLeituras()
                    if (aba != Aba.Ano) LegendaCores()
                    when (aba) {
                        Aba.Leituras -> EcraLeituras(vm, d)
                        Aba.Faturas -> EcraFaturas(vm, d)
                        Aba.Luz -> EcraLuz(vm, d)
                        Aba.Contas -> EcraContas(vm, d)
                        Aba.Ano -> EcraAno(vm)
                        Aba.Arquivo -> {}
                    }
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }
}

/* ---------------- lembretes das leituras ---------------- */

/** Faixa no topo: "Enviar a leitura da luz/água", até carregares em "Já enviei". */
@Composable
private fun AvisoLeituras() {
    val ctx = LocalContext.current
    val v = pt.ponte.despesas.lembretesVersao
    val lista = remember(v) { pt.ponte.despesas.Lembretes.pendentesHoje(ctx) }
    lista.forEach { l ->
        val cor = when (l.tipo) { "luz" -> CorLuz; "agua" -> CorAgua; else -> CorInternet }
        Card(
            colors = CardDefaults.cardColors(containerColor = cor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (l.tipo) { "luz" -> Icons.Filled.Bolt; "agua" -> Icons.Filled.WaterDrop; else -> Icons.Filled.Wifi }, null,
                    tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.titulo.drop(2).trim(), fontWeight = FontWeight.Bold,
                        color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(l.texto, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = {
                    pt.ponte.despesas.Lembretes.marcarEnviado(ctx, l.tipo)
                    pt.ponte.despesas.lembretesVersao++
                }) { Text(if (l.tipo == "internet") "Já pus" else "Já enviei", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/* ---------------- peças comuns ---------------- */

@Composable
fun Seccao(titulo: String, cor: androidx.compose.ui.graphics.Color? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    if (cor != null) {
        // Secção de um tipo de despesa (água, luz, internet): faixa de cor no título e moldura da mesma cor.
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(2.dp, cor),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Surface(color = cor, modifier = Modifier.fillMaxWidth()) {
                Text(titulo, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White)
            }
            Column(
                Modifier.fillMaxWidth().background(cor.copy(alpha = 0.06f)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) { conteudo() }
        }
        return
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            conteudo()
        }
    }
}

@Composable
private fun coresDoCampo(c: CoresCampo) = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = c.fundo, unfocusedContainerColor = c.fundo, disabledContainerColor = c.fundo,
    focusedBorderColor = c.borda, unfocusedBorderColor = c.borda, disabledBorderColor = c.borda,
    focusedTextColor = c.texto, unfocusedTextColor = c.texto, disabledTextColor = c.texto,
    focusedLabelColor = c.borda, unfocusedLabelColor = c.texto, disabledLabelColor = c.texto,
    focusedSuffixColor = c.texto, unfocusedSuffixColor = c.texto, disabledSuffixColor = c.texto,
    disabledTrailingIconColor = c.texto
)

/** Campo para preencher (amarelo). */
@Composable
fun CampoNumero(vm: AppViewModel, cell: String, label: String, modifier: Modifier = Modifier, sufixo: String = "") {
    val porGuardar = vm.edits.containsKey(cell)
    OutlinedTextField(
        value = vm.valor(cell),
        onValueChange = { vm.editar(cell, it) },
        label = { Text(label) },
        singleLine = true,
        suffix = if (sufixo.isNotEmpty()) ({ Text(sufixo) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = if (porGuardar) ({ Text("por guardar", color = MaterialTheme.colorScheme.secondary) }) else null,
        colors = coresDoCampo(corPreencher()),
        modifier = modifier
    )
}

/** Campo de texto para preencher (amarelo). */
@Composable
fun CampoTexto(vm: AppViewModel, cell: String, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = vm.valor(cell), onValueChange = { vm.editar(cell, it) },
        label = { Text(label) }, singleLine = true,
        colors = coresDoCampo(corPreencher()), modifier = modifier
    )
}

/**
 * Valor automático da folha (cinzento, bloqueado). Ao lado tem um lápis:
 * carregando nele (e confirmando) o campo fica laranja e pode ser alterado à mão.
 */
@Composable
fun CampoBloqueado(vm: AppViewModel, cell: String, label: String, modifier: Modifier = Modifier, sufixo: String = "") {
    val aberto = vm.desbloqueada(cell)
    var confirmar by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (aberto) {
            OutlinedTextField(
                value = vm.valor(cell),
                onValueChange = { vm.editar(cell, it) },
                label = { Text(label) },
                singleLine = true,
                suffix = if (sufixo.isNotEmpty()) ({ Text(sufixo) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                supportingText = { Text("à mão — substitui a conta da folha", color = corDesbloqueado().borda) },
                colors = coresDoCampo(corDesbloqueado()),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.bloquear(cell) }) {
                Icon(Icons.Filled.Lock, "Voltar a bloquear", tint = corDesbloqueado().borda)
            }
        } else {
            OutlinedTextField(
                value = vm.valor(cell).ifBlank { "—" }, onValueChange = {},
                readOnly = true, enabled = false, singleLine = true,
                label = { Text(label) },
                suffix = if (sufixo.isNotEmpty()) ({ Text(sufixo) }) else null,
                trailingIcon = { Icon(Icons.Filled.Lock, null, Modifier.size(16.dp)) },
                colors = coresDoCampo(corBloqueado()),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { confirmar = true }) {
                Icon(Icons.Filled.Edit, "Editar $label", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("Editar \"$label\"?") },
            text = {
                Text("Este valor é calculado automaticamente pela folha. Se o alterares, passa a ficar o número " +
                    "que escreveres e deixa de ser atualizado sozinho neste mês.")
            },
            confirmButton = { TextButton(onClick = { confirmar = false; vm.desbloquear(cell) }) { Text("Editar") } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
        )
    }
}

/** Legenda do código de cores. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegendaCores() {
    @Composable
    fun amostra(c: CoresCampo, txt: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = c.fundo, shape = MaterialTheme.shapes.extraSmall,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, c.borda), modifier = Modifier.size(16.dp)) {}
            Spacer(Modifier.width(6.dp))
            Text(txt, style = MaterialTheme.typography.bodySmall)
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        amostra(corPreencher(), "Preencher")
        amostra(corBloqueado(), "Automático 🔒 (✏️ editar)")
        amostra(corDesbloqueado(), "Alterado à mão")
    }
}

@Composable
fun LinhaValor(nome: String, valor: String, forte: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(nome, fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(valor, fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Alerta(texto: String) {
    if (texto.isBlank()) return
    val ok = texto.startsWith("✅")
    Surface(
        color = if (ok) Certo.copy(alpha = 0.12f) else Aviso.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()
    ) {
        Text(texto, Modifier.padding(10.dp), color = if (ok) Certo else Aviso, fontWeight = FontWeight.Medium)
    }
}

fun abrirLink(ctx: Context, url: String) {
    if (url.isBlank()) return
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        avisoGlobal = "Não há nenhuma aplicação para abrir o link."
    }
}

/** Cria um ficheiro temporário para a câmara gravar a foto. */
fun novaFotoUri(ctx: Context): Uri {
    val dir = File(ctx.cacheDir, "fotos").apply { mkdirs() }
    val f = File.createTempFile("foto_", ".jpg", dir)
    return FileProvider.getUriForFile(ctx, ctx.packageName + ".fotos", f)
}

/** Botões "Tirar foto" e "Galeria" que devolvem a imagem escolhida. */
@Composable
fun BotoesFoto(textoCamara: String = "Tirar foto", aoEscolher: (Uri) -> Unit) {
    val ctx = LocalContext.current
    var pendente by remember { mutableStateOf<Uri?>(null) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendente
        if (ok && u != null) aoEscolher(u)
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) aoEscolher(u)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = {
            val u = novaFotoUri(ctx)
            pendente = u
            camara.launch(u)
        }) {
            Icon(Icons.Filled.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(textoCamara)
        }
        OutlinedButton(onClick = { galeria.launch("image/*") }) {
            Icon(Icons.Filled.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galeria")
        }
    }
}

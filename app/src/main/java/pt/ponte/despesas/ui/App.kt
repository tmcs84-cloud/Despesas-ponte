package pt.ponte.despesas.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.aviso) {
        vm.aviso?.let {
            snack.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long)
            vm.aviso = null
        }
    }
    var menuAno by remember { mutableStateOf(false) }
    val porGuardar = vm.edits.size + vm.pendentes.size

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
        snackbarHost = { SnackbarHost(snack) }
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

/* ---------------- peças comuns ---------------- */

@Composable
fun Seccao(titulo: String, conteudo: @Composable ColumnScope.() -> Unit) {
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
        modifier = modifier
    )
}

@Composable
fun CampoTexto(vm: AppViewModel, cell: String, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = vm.valor(cell), onValueChange = { vm.editar(cell, it) },
        label = { Text(label) }, singleLine = true, modifier = modifier
    )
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
        Toast.makeText(ctx, "Não há nenhuma aplicação para abrir o link.", Toast.LENGTH_SHORT).show()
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

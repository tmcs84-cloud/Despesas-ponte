package pt.onossobairro.al.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pt.onossobairro.al.filtrarLista
import pt.onossobairro.al.semAcentos
import pt.onossobairro.al.dataCurta
import pt.onossobairro.al.dataOuNull
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

fun abrirLink(ctx: Context, url: String) {
    if (url.isBlank()) return
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Não há nenhuma aplicação para abrir o link.", Toast.LENGTH_SHORT).show()
    }
}

fun copiar(ctx: Context, titulo: String, texto: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(titulo, texto))
    Toast.makeText(ctx, "Copiado.", Toast.LENGTH_SHORT).show()
}

/** Campo de texto simples. */
@Composable
fun Campo(
    label: String, valor: String, modifier: Modifier = Modifier.fillMaxWidth(),
    numero: Boolean = false, nomes: Boolean = false, linhas: Int = 1, aoMudar: (String) -> Unit
) {
    OutlinedTextField(
        value = valor, onValueChange = aoMudar, label = { Text(label) }, modifier = modifier,
        singleLine = linhas == 1, minLines = linhas,
        keyboardOptions = when {
            numero -> KeyboardOptions(keyboardType = KeyboardType.Decimal)
            nomes -> KeyboardOptions(capitalization = KeyboardCapitalization.Words)
            else -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        }
    )
}

private fun paraMillis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun deMillis(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

/** Campo de data ("aaaa-mm-dd" por dentro, dd/mm/aaaa à vista) com calendário. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoData(
    label: String, valor: String, modifier: Modifier = Modifier.fillMaxWidth(),
    padrao: LocalDate? = null, aoMudar: (String) -> Unit
) {
    var aberto by remember { mutableStateOf(false) }
    val d = dataOuNull(valor)
    Box(modifier) {
        OutlinedTextField(
            value = if (d != null) dataCurta(d) else "", onValueChange = {}, readOnly = true,
            label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { Icon(Icons.Filled.CalendarMonth, null) }
        )
        Spacer(Modifier.matchParentSize().clickable { aberto = true })
    }
    if (aberto) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (d ?: padrao ?: LocalDate.now()).let { paraMillis(it) })
        DatePickerDialog(
            onDismissRequest = { aberto = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { aoMudar(deMillis(it).toString()) }
                    aberto = false
                }) { Text("OK") }
            },
            dismissButton = {
                Row {
                    if (valor.isNotBlank()) TextButton(onClick = { aoMudar(""); aberto = false }) { Text("Limpar") }
                    TextButton(onClick = { aberto = false }) { Text("Cancelar") }
                }
            }
        ) {
            DatePicker(st, showModeToggle = true)
        }
    }
}

/** Lista de escolha (como as listas da folha). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Escolha(
    label: String, valor: String, opcoes: List<String>, modifier: Modifier = Modifier.fillMaxWidth(),
    aoMudar: (String) -> Unit
) {
    var aberto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = aberto, onExpandedChange = { aberto = it }, modifier = modifier) {
        OutlinedTextField(
            value = valor, onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(aberto) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            if (valor.isNotBlank()) DropdownMenuItem(text = { Text("(nenhum)") }, onClick = { aoMudar(""); aberto = false })
            opcoes.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { aoMudar(o); aberto = false })
            }
        }
    }
}

/**
 * Campo que abre uma lista com pesquisa: ao tocar aparece a lista toda;
 * ao escrever as primeiras letras, a lista reduz logo.
 * [detalhe] mostra uma linha pequena por baixo de cada opção (ex.: o país) e também serve para pesquisar.
 */
@Composable
fun CampoLista(
    label: String, valor: String, opcoes: List<String>, modifier: Modifier = Modifier.fillMaxWidth(),
    detalhe: (String) -> String? = { null }, aoMudar: (String) -> Unit
) {
    var aberto by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = valor, onValueChange = {}, readOnly = true, label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) }
        )
        Spacer(Modifier.matchParentSize().clickable { aberto = true })
    }
    if (aberto) {
        var procura by remember { mutableStateOf("") }
        val foco = remember { FocusRequester() }
        val lista = remember(procura) { filtrarLista(opcoes, procura, detalhe) }
        Dialog(onDismissRequest = { aberto = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.85f), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp)) {
                    Text(label, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = procura, onValueChange = { procura = it }, singleLine = true,
                        placeholder = { Text("Escreve as primeiras letras") },
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        trailingIcon = { if (procura.isNotEmpty()) IconButton(onClick = { procura = "" }) { Icon(Icons.Filled.Close, "Limpar") } },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            // "OK" no teclado escolhe a primeira da lista.
                            lista.firstOrNull()?.let { aoMudar(it); aberto = false }
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(foco)
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        items(lista, key = { it }) { o ->
                            Column(
                                Modifier.fillMaxWidth().clickable { aoMudar(o); aberto = false }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Text(o, fontWeight = if (o == valor) FontWeight.Bold else FontWeight.Normal,
                                    color = if (o == valor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                detalhe(o)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            HorizontalDivider()
                        }
                        if (lista.isEmpty() && procura.isNotBlank()) item {
                            Text("Não encontrei nada com \"$procura\".", Modifier.padding(8.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (procura.isNotBlank() && lista.none { semAcentos(it) == semAcentos(procura) })
                            TextButton(onClick = { aoMudar(procura.trim()); aberto = false }) { Text("Usar \"${procura.trim()}\"") }
                        if (valor.isNotBlank()) TextButton(onClick = { aoMudar(""); aberto = false }) { Text("Limpar") }
                        TextButton(onClick = { aberto = false }) { Text("Cancelar") }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { foco.requestFocus() }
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
fun BotoesFoto(textoCamara: String = "Tirar foto", ativo: Boolean = true, aoEscolher: (Uri) -> Unit) {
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
        FilledTonalButton(enabled = ativo, onClick = {
            val u = novaFotoUri(ctx)
            pendente = u
            camara.launch(u)
        }) {
            Icon(Icons.Filled.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(textoCamara)
        }
        OutlinedButton(enabled = ativo, onClick = { galeria.launch("image/*") }) {
            Icon(Icons.Filled.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galeria")
        }
    }
}

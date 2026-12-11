package pt.onossobairro.al.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.onossobairro.al.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorReserva(vm: AppViewModel, inicial: Reserva) {
    val ctx = LocalContext.current
    var r by remember(inicial) { mutableStateOf(inicial) }
    var valor by remember(inicial) { mutableStateOf(fmtNum(inicial.valor)) }
    var nHosp by remember(inicial) { mutableStateOf(inicial.numHospedes?.toInt()?.toString() ?: "") }
    var visiveis by remember(inicial) {
        mutableIntStateOf(
            maxOf(1, inicial.hospedes.indexOfLast { !it.vazio } + 1).coerceAtMost(MAX_HOSPEDES)
        )
    }
    // Hóspede aberto para preencher; os outros aparecem só numa linha (nome e nacionalidade).
    var aberto by remember(inicial) {
        mutableIntStateOf(inicial.hospedes.indexOfFirst { it.vazio }.takeIf { it in 0 until MAX_HOSPEDES } ?: -1)
    }
    var menu by remember { mutableStateOf(false) }
    var sair by remember { mutableStateOf(false) }
    var apagar by remember { mutableStateOf(false) }

    fun montar() = r.copy(valor = parseNum(valor), numHospedes = parseNum(nHosp))
    val alterada = montar() != inicial
    val podeGuardar = r.entrada.isNotBlank() && r.saida.isNotBlank()
    val fechar: () -> Unit = { if (alterada) { sair = true } else { vm.emEdicao = null } }
    BackHandler { fechar() }

    fun hosp(i: Int, f: (Hospede) -> Hospede) {
        r = r.copy(hospedes = r.hospedes.mapIndexed { j, h -> if (j == i) f(h) else h })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (inicial.row == 0) "Nova reserva" else "Reserva nº ${inicial.numero}") },
                navigationIcon = { IconButton(onClick = fechar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
                actions = {
                    IconButton(onClick = { vm.guardarReserva(montar()) }, enabled = podeGuardar) {
                        Icon(Icons.Filled.Save, "Guardar")
                    }
                    if (inicial.row != 0) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (inicial.pastaFotos.isNotBlank()) DropdownMenuItem(
                                text = { Text("Pasta das fotos") }, leadingIcon = { Icon(Icons.Filled.Folder, null) },
                                onClick = { menu = false; abrirLink(ctx, inicial.pastaFotos) })
                            DropdownMenuItem(
                                text = { Text("Apagar reserva", color = Aviso) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Aviso) },
                                onClick = { menu = false; apagar = true })
                        }
                    }
                },
                colors = barra()
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { vm.guardarReserva(montar()) }, enabled = podeGuardar,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
                ) { Icon(Icons.Filled.Save, null); Spacer(Modifier.width(8.dp)); Text("Guardar reserva") }
            }
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            /* ---- reserva ---- */
            Titulo("Reserva")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoData("Entrada", r.entrada, Modifier.weight(1f)) { novo ->
                    var s = r.saida
                    val e = dataOuNull(novo); val sa = dataOuNull(s)
                    if (e != null && (sa == null || !sa.isAfter(e))) s = e.plusDays(1).toString()
                    r = r.copy(entrada = novo, saida = s)
                }
                CampoData("Saída", r.saida, Modifier.weight(1f), padrao = dataOuNull(r.entrada)?.plusDays(1)) { r = r.copy(saida = it) }
            }
            val e = dataOuNull(r.entrada); val s = dataOuNull(r.saida)
            if (e != null && s != null) {
                val n = ChronoUnit.DAYS.between(e, s)
                if (n > 0) Text(if (n == 1L) "1 noite · entra ${quandoFalta(e)}" else "$n noites · entra ${quandoFalta(e)}",
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                else Text("A saída tem de ser depois da entrada.", color = Aviso)
            }
            Campo("Titular da reserva", r.titular, nomes = true) { r = r.copy(titular = it) }
            Escolha("Plataforma", r.plataforma, PLATAFORMAS) { r = r.copy(plataforma = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo("Nº de hóspedes", nHosp, Modifier.weight(1f), numero = true) {
                    nHosp = it.filter { c -> c.isDigit() }.take(2)
                }
                Campo("Valor total (€)", valor, Modifier.weight(1f), numero = true) { valor = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Escolha("Pagamento", r.pagamento, PAGAMENTOS, Modifier.weight(1f)) { r = r.copy(pagamento = it) }
                Escolha("Modo", r.modoPagamento, MODOS_PAGAMENTO, Modifier.weight(1f)) { r = r.copy(modoPagamento = it) }
            }
            Campo("Notas", r.notas, linhas = 2) { r = r.copy(notas = it) }

            if (inicial.row != 0 && inicial.valor != null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Contas da folha", fontWeight = FontWeight.Bold)
                        LinhaValor("Comissão da plataforma", euro(inicial.comissao))
                        LinhaValor("IVA do alojamento", euro(inicial.ivaAlojamento))
                        if ((inicial.taxaTuristica ?: 0.0) != 0.0) LinhaValor("Taxa turística", euro(inicial.taxaTuristica))
                        LinhaValor("Líquido", euro(inicial.liquido), forte = true)
                        Text("Atualiza quando guardas.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            /* ---- hóspedes ---- */
            Titulo("Hóspedes")
            for (i in 0 until visiveis) {
                if (aberto != i && !r.hospedes[i].vazio) {
                    LinhaHospede(i, r.hospedes[i]) { aberto = i }
                } else CartaoHospede(
                    i, r.hospedes[i], r, podeFoto = podeGuardar,
                    mudar = { f -> hosp(i, f) },
                    foto = { uri ->
                        // Guarda primeiro (para a reserva e o nome do hóspede existirem na folha) e depois envia a foto.
                        vm.guardarReserva(montar(), fechar = false) { g ->
                            vm.enviarFotoDocumento(g, i, uri) { nova -> vm.emEdicao = nova }
                        }
                    }
                )
            }
            // O botão para acrescentar outro só aparece depois de preencher o nome do último hóspede.
            val ultimo = r.hospedes[visiveis - 1]
            if (visiveis > 1 && ultimo.vazio && aberto == visiveis - 1) TextButton(onClick = {
                visiveis--; aberto = -1
            }) { Icon(Icons.Filled.Close, null); Spacer(Modifier.width(6.dp)); Text("Tirar o hóspede ${visiveis}") }
            if (visiveis < MAX_HOSPEDES && ultimo.nome.isNotBlank()) OutlinedButton(
                onClick = { aberto = visiveis; visiveis++ }, modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.PersonAdd, null); Spacer(Modifier.width(8.dp)); Text("Acrescentar outro hóspede")
            }
            if (visiveis == MAX_HOSPEDES && ultimo.nome.isNotBlank())
                Text("Máximo de $MAX_HOSPEDES hóspedes.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (sair) AlertDialog(
        onDismissRequest = { sair = false },
        title = { Text("Sair sem guardar?") },
        text = { Text("As alterações a esta reserva perdem-se.") },
        confirmButton = { TextButton(onClick = { sair = false; vm.emEdicao = null }) { Text("Sair sem guardar") } },
        dismissButton = {
            TextButton(onClick = { sair = false; if (podeGuardar) vm.guardarReserva(montar()) }) { Text("Guardar") }
        }
    )
    if (apagar) AlertDialog(
        onDismissRequest = { apagar = false },
        title = { Text("Apagar a reserva nº ${inicial.numero}?") },
        text = { Text("Os dados saem da folha. As fotos dos documentos ficam na pasta do Drive. Se a reserva só foi cancelada, é melhor pôr o pagamento em \"Cancelado\".") },
        confirmButton = { TextButton(onClick = { apagar = false; vm.apagarReserva(inicial) }) { Text("Apagar", color = Aviso) } },
        dismissButton = { TextButton(onClick = { apagar = false }) { Text("Cancelar") } }
    )
}

/** Hóspede já preenchido, mostrado numa linha. Toca para abrir. */
@Composable
private fun LinhaHospede(i: Int, h: Hospede, abrir: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = abrir)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${i + 1}. ${h.nome.ifBlank { "(sem nome)" }}", fontWeight = FontWeight.SemiBold)
                val extra = listOfNotNull(
                    h.nacionalidade.takeIf { it.isNotBlank() },
                    if (h.estrangeiro) (if (h.foiComunicado) "SIBA comunicado" else "⚠ falta o SIBA") else null,
                    if (h.foto.isNotBlank()) "com foto" else null
                )
                if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = if (h.faltaSiba) Aviso else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.Edit, "Abrir", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CartaoHospede(
    i: Int, h: Hospede, r: Reserva, podeFoto: Boolean,
    mudar: ((Hospede) -> Hospede) -> Unit, foto: (android.net.Uri) -> Unit
) {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(if (i == 0) "Hóspede 1 (titular)" else "Hóspede ${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (h.foto.isNotBlank()) AssistChip(onClick = { abrirLink(ctx, h.foto) }, label = { Text("Documento") },
                    leadingIcon = { Icon(Icons.Filled.Badge, null, Modifier.size(18.dp)) })
            }
            Campo("Nome", h.nome, nomes = true) { v -> mudar { it.copy(nome = v) } }
            CampoLista("Nacionalidade", h.nacionalidade, NACIONALIDADES, detalhe = { paisDaNacionalidade(it) }) { v ->
                mudar { it.copy(nacionalidade = v, comunicar = "") }
            }

            if (!h.vazio && h.estrangeiro) {
                Faixa(Icons.Filled.Badge, if (h.foiComunicado) Certo else Aviso,
                    if (h.foiComunicado) "Comunicado ao SIBA" + (h.dataComunicacao.takeIf { it.isNotBlank() }?.let { " em ${dataCurtaTxt(it)}" } ?: "") + "."
                    else "Hóspede estrangeiro: comunicar a entrada e a saída ao SIBA (até 3 dias úteis).")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { copiar(ctx, "Dados do hóspede", h.textoSiba(r)) }) {
                        Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copiar dados")
                    }
                    OutlinedButton(onClick = { abrirLink(ctx, SIBA_URL) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Abrir o SIBA")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = h.foiComunicado, onCheckedChange = { ok ->
                        mudar {
                            if (ok) it.copy(comunicado = "Sim", dataComunicacao = it.dataComunicacao.ifBlank { LocalDate.now().toString() })
                            else it.copy(comunicado = "", dataComunicacao = "")
                        }
                    })
                    Text("Já comuniquei ao SIBA")
                }
                if (h.foiComunicado) CampoData("Data da comunicação", h.dataComunicacao) { v -> mudar { it.copy(dataComunicacao = v) } }
            }

            Escolha("Tipo de documento", h.tipoDoc, TIPOS_DOC) { v -> mudar { it.copy(tipoDoc = v) } }
            Campo("Nº do documento", h.numDoc) { v -> mudar { it.copy(numDoc = v.uppercase()) } }
            CampoLista("País emissor", h.paisEmissor, NOMES_PAISES) { v -> mudar { it.copy(paisEmissor = v) } }
            CampoData("Data de nascimento", h.dataNascimento, padrao = LocalDate.now().minusYears(35)) { v -> mudar { it.copy(dataNascimento = v) } }
            Campo("Local de nascimento", h.localNascimento, nomes = true) { v -> mudar { it.copy(localNascimento = v) } }
            CampoLista("País de residência", h.paisResidencia, NOMES_PAISES) { v -> mudar { it.copy(paisResidencia = v) } }

            Text("Foto do documento", style = MaterialTheme.typography.labelLarge)
            BotoesFoto(ativo = podeFoto, aoEscolher = foto)
            if (!podeFoto) Text("Escolhe primeiro as datas da reserva.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

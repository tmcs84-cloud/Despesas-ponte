package pt.ponte.despesas.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.ponte.despesas.AppViewModel
import pt.ponte.despesas.Casa
import pt.ponte.despesas.Contacto
import pt.ponte.despesas.LinhaResumo
import pt.ponte.despesas.MESES
import pt.ponte.despesas.Mes
import pt.ponte.despesas.Whats
import pt.ponte.despesas.euro
import pt.ponte.despesas.fmtNum

/* ---------------- Leituras dos contadores ---------------- */

@Composable
fun EcraLeituras(vm: AppViewModel, d: Mes) {
    val ctx = LocalContext.current
    listOf("agua" to "💧 Água — leituras", "luz" to "💡 Luz — leituras").forEach { (tipo, titulo) ->
        val cor = corDoTipo(tipo)
        Seccao(titulo, cor) {
            if (d.month == 1) Text(
                "Em janeiro, a leitura anterior é a leitura final de dezembro do ano passado.",
                style = MaterialTheme.typography.bodySmall
            )
            d.leituras.filter { it.tipo == tipo }.forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider(thickness = 1.5.dp, color = cor.copy(alpha = 0.45f))
                Text(l.label, fontWeight = FontWeight.Bold, color = cor, style = MaterialTheme.typography.titleSmall)
                if (l.calculado) {
                    Text("Calculado: geral − T1", style = MaterialTheme.typography.bodySmall)
                    CampoBloqueado(vm, "D${l.row}", "Consumo", Modifier.fillMaxWidth(), l.unit)
                    return@forEachIndexed
                }
                if (l.anteriorEditavel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CampoNumero(vm, "B${l.row}", "Anterior", Modifier.weight(1f), l.unit)
                        CampoNumero(vm, "C${l.row}", "Atual", Modifier.weight(1f), l.unit)
                    }
                } else {
                    CampoBloqueado(vm, "B${l.row}", "Anterior", Modifier.fillMaxWidth(), l.unit)
                    CampoNumero(vm, "C${l.row}", "Atual", Modifier.fillMaxWidth(), l.unit)
                }
                CampoBloqueado(vm, "D${l.row}", "Consumo", Modifier.fillMaxWidth(), l.unit)
                if (l.temFoto) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (l.foto.isNotBlank()) {
                            TextButton(onClick = { abrirLink(ctx, l.foto) }) {
                                Icon(Icons.Filled.Photo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Ver foto")
                            }
                        } else {
                            Text("Sem foto", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 8.dp))
                        }
                    }
                    BotoesFoto(if (l.foto.isBlank()) "Tirar foto" else "Nova foto") { uri -> vm.enviarFoto(ctx, l.row, uri) }
                }
            }
            if (tipo == "luz") {
                HorizontalDivider(thickness = 1.5.dp, color = cor.copy(alpha = 0.45f))
                LinhaValor("Diferença geral − T1 − T2", d.difLuzTexto())
                Alerta(d.alertaLuzLeituras)
            }
        }
    }
    if (d.pastaFotos.isNotBlank()) {
        OutlinedButton(onClick = { abrirLink(ctx, d.pastaFotos) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Folder, null); Spacer(Modifier.width(6.dp)); Text("Abrir pasta das fotos no Drive")
        }
    }
}

private fun Mes.difLuzTexto(): String {
    val g = leituras.firstOrNull { it.row == 22 }?.consumo
    val a = leituras.firstOrNull { it.row == 23 }?.consumo
    val b = leituras.firstOrNull { it.row == 24 }?.consumo
    return if (g == null || a == null || b == null) "—" else fmtNum(Math.round((g - a - b) * 10) / 10.0) + " kWh"
}

/* ---------------- Faturas ---------------- */

@Composable
fun EcraFaturas(vm: AppViewModel, d: Mes) {
    val ctx = LocalContext.current
    Text(
        "Escolhe o PDF da fatura (ou tira uma foto). A aplicação lê o valor e preenche os campos; " +
            "na luz preenche também as linhas. Confirma e carrega em Guardar: a fatura fica no Drive, " +
            "com o nome certo e a ligação na folha.",
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        "Dica: também podes abrir o PDF no e-mail ou nas Transferências, carregar em Partilhar e escolher Despesas Ponte.",
        style = MaterialTheme.typography.bodySmall
    )
    listOf(
        Triple("luz", "💡 Fatura da luz", "B51"),
        Triple("agua", "💧 Fatura da água", "B16"),
        Triple("internet", "🌐 Fatura da internet", "B7")
    ).forEach { (tipo, titulo, cell) ->
        Seccao(titulo, corDoTipo(tipo)) {
            CampoNumero(vm, cell, "Total a pagar (como vem na fatura)", Modifier.fillMaxWidth(), "€")
            val url = d.faturas[tipo]?.url.orEmpty()
            val pend = vm.pendentes[tipo]
            if (pend != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Fatura escolhida — fica anexada quando guardares.", color = MaterialTheme.colorScheme.secondary)
                }
                pend.leitura?.avisos?.forEach { Alerta("⚠ $it") }
            } else if (url.isNotBlank()) {
                TextButton(onClick = { abrirLink(ctx, url) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                    Text("Abrir fatura anexada")
                }
            } else {
                Text("Ainda sem fatura anexada.", style = MaterialTheme.typography.bodySmall)
            }
            EscolherFatura(if (url.isBlank()) "Escolher PDF" else "Substituir PDF") { uri -> vm.lerFatura(ctx, tipo, uri) }
            BotoesFoto("Foto da fatura") { uri -> vm.lerFatura(ctx, tipo, uri) }
            if (tipo == "luz") Text("As linhas da fatura estão no separador Luz.", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (d.pastaFaturas.isNotBlank()) {
        OutlinedButton(onClick = { abrirLink(ctx, d.pastaFaturas) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Folder, null); Spacer(Modifier.width(6.dp)); Text("Abrir pasta das faturas no Drive")
        }
    }
}

@Composable
private fun EscolherFatura(texto: String, aoEscolher: (Uri) -> Unit) {
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) aoEscolher(u) }
    Button(onClick = { abrir.launch(arrayOf("application/pdf", "image/*")) }) {
        Icon(Icons.Filled.AttachFile, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(texto)
    }
}

/* ---------------- Linhas da fatura da luz ---------------- */

@Composable
fun EcraLuz(vm: AppViewModel, d: Mes) {
    Seccao("💡 Linhas da fatura da luz (valores SEM IVA)", CorLuz) {
        Text("Se leste a fatura no separador Faturas, isto já vem preenchido.", style = MaterialTheme.typography.bodySmall)
        d.linhasLuz.forEach { l ->
            HorizontalDivider()
            if (l.outra) {
                CampoTexto(vm, "A${l.row}", "Outra linha (nome)", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CampoNumero(vm, "B${l.row}", "Sem IVA", Modifier.weight(1.2f), "€")
                    CampoNumero(vm, "C${l.row}", "IVA", Modifier.weight(0.8f), "%")
                    EscolhaTipo(vm, "E${l.row}", Modifier.weight(1f))
                }
                CampoBloqueado(vm, "D${l.row}", "Com IVA", Modifier.fillMaxWidth(), "€")
            } else {
                Text("${l.nome}  ·  ${l.tipo}", style = MaterialTheme.typography.bodyMedium)
                CampoNumero(vm, "B${l.row}", "Sem IVA", Modifier.fillMaxWidth(), "€")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CampoBloqueado(vm, "C${l.row}", "IVA", Modifier.weight(0.8f), "%")
                    CampoBloqueado(vm, "D${l.row}", "Com IVA", Modifier.weight(1.2f), "€")
                }
            }
        }
    }
    Seccao("💡 Totais da luz", CorLuz) {
        CampoBloqueado(vm, "B47", "Acerto de cêntimos (a meias)", Modifier.fillMaxWidth(), "€")
        CampoBloqueado(vm, "D48", "Total fixas c/ IVA", Modifier.fillMaxWidth(), "€")
        CampoBloqueado(vm, "D49", "Total consumo c/ IVA", Modifier.fillMaxWidth(), "€")
        CampoBloqueado(vm, "D50", "TOTAL FATURA LUZ (com acerto)", Modifier.fillMaxWidth(), "€")
        CampoNumero(vm, "B51", "Valor da fatura da luz (total a pagar)", Modifier.fillMaxWidth(), "€")
        CampoBloqueado(vm, "B70", "Confirmação: luz cobrada − fatura", Modifier.fillMaxWidth(), "€")
        d.alertas.filter { it.contains("LUZ") || it.contains("Luz") }.forEach { Alerta(it) }
    }
}

@Composable
private fun EscolhaTipo(vm: AppViewModel, cell: String, modifier: Modifier) {
    var aberto by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth()) {
            Text(vm.valor(cell).ifBlank { "Tipo" })
        }
        DropdownMenu(aberto, { aberto = false }) {
            listOf("Fixa", "Consumo").forEach { t ->
                DropdownMenuItem(text = { Text(t) }, onClick = { aberto = false; vm.editar(cell, t) })
            }
        }
    }
}

/* ---------------- Rendas, quanto paga cada casa e WhatsApp ---------------- */

@Composable
fun EcraContas(vm: AppViewModel, d: Mes) {
    Seccao("🏠 Rendas") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoNumero(vm, "B56", "Renda T1", Modifier.weight(1f), "€")
            CampoNumero(vm, "B57", "Renda T2", Modifier.weight(1f), "€")
        }
    }
    Seccao("↩️ Acerto do mês anterior") {
        Text("Positivo = falta pagar do mês anterior; negativo (ex. -5) = troco a devolver ao inquilino.",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoNumero(vm, "B67", "Acerto T1", Modifier.weight(1f), "€")
            CampoNumero(vm, "C67", "Acerto T2", Modifier.weight(1f), "€")
        }
    }
    Seccao("💶 Quanto paga cada casa") {
        TabelaCasas(d.t1, d.t2, d.total)
    }
    if (d.alertas.isNotEmpty()) {
        Seccao("Alertas") { d.alertas.forEach { Alerta(it) } }
    }
    if (vm.edits.isNotEmpty()) {
        Text("Guarda primeiro as alterações para as contas e as mensagens ficarem atualizadas.",
            color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
    }
    CartaoWhatsApp("T1", d.t1, d.whatsT1)
    CartaoWhatsApp("T2", d.t2, d.whatsT2)
}

@Composable
private fun TabelaCasas(t1: Casa, t2: Casa, tot: Casa) {
    @Composable
    fun linha(n: String, a: Double?, b: Double?, c: Double?, forte: Boolean = false,
              cor: androidx.compose.ui.graphics.Color? = null) {
        val w = if (forte || cor != null) FontWeight.Bold else FontWeight.Normal
        Row(Modifier.fillMaxWidth()) {
            Text(n, Modifier.weight(1.4f), fontWeight = w, color = cor ?: androidx.compose.ui.graphics.Color.Unspecified)
            Text(euro(a), Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = w)
            Text(euro(b), Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = w)
            Text(euro(c), Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = w)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text("", Modifier.weight(1.4f))
        listOf("T1", "T2", "Total").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
    linha("💡 Eletricidade", t1.luz, t2.luz, tot.luz, cor = CorLuz)
    linha("💧 Água", t1.agua, t2.agua, tot.agua, cor = CorAgua)
    linha("🌐 Internet", t1.internet, t2.internet, tot.internet, cor = CorInternet)
    linha("Renda", t1.renda, t2.renda, tot.renda)
    linha("Acerto mês ant.", t1.acerto, t2.acerto, tot.acerto)
    HorizontalDivider()
    linha("TOTAL A PAGAR", t1.total, t2.total, tot.total, forte = true)
}

@Composable
private fun CartaoWhatsApp(casa: String, c: Casa, pessoas: List<Whats>) {
    val ctx = LocalContext.current
    val nomes = pessoas.map { it.nome }.filter { it.isNotBlank() }.joinToString(" e ")
    Seccao("📲 $casa${if (nomes.isNotBlank()) " — $nomes" else ""}: ${euro(c.total)}") {
        pessoas.firstOrNull()?.let { Text(it.texto, style = MaterialTheme.typography.bodySmall) }
        // Um botão por pessoa da casa (cada mensagem começa com o nome dessa pessoa).
        pessoas.forEach { w ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        if (w.numero.isBlank()) {
                            Toast.makeText(ctx, "Põe o telemóvel de ${w.nome.ifBlank { "quem vive no $casa" }} no separador Ano > Contactos.",
                                Toast.LENGTH_LONG).show()
                        } else {
                            abrirLink(ctx, "https://wa.me/${w.numero}?text=" + Uri.encode(w.texto))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF25D366),
                        contentColor = androidx.compose.ui.graphics.Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text("Enviar a ${w.nome.ifBlank { casa }}", maxLines = 1)
                }
                OutlinedButton(onClick = {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, w.texto)
                    ctx.startActivity(Intent.createChooser(i, "Partilhar contas"))
                }) { Text("Partilhar…") }
            }
        }
    }
}

/* ---------------- Resumo do ano e contactos ---------------- */

@Composable
fun EcraAno(vm: AppViewModel) {
    Seccao("📊 Resumo de ${vm.ano} — quanto paga cada casa") {
        TabelaResumo(vm.resumo)
    }
    Contactos(vm)
}

@Composable
private fun TabelaResumo(resumo: List<LinhaResumo>) {
    if (resumo.isEmpty()) {
        Text("A carregar…")
        return
    }
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        val cab = listOf("Mês", "T1 Luz", "T1 Água", "T1 Net", "T1 Renda", "T1 TOTAL",
            "T2 Luz", "T2 Água", "T2 Net", "T2 Renda", "T2 TOTAL")
        Row { cab.forEachIndexed { i, h -> Celula(h, i == 0, true) } }
        resumo.forEach { r ->
            val forte = r.mes.startsWith("TOTAL")
            Row {
                Celula(r.mes, true, forte)
                listOf(r.t1.luz, r.t1.agua, r.t1.internet, r.t1.renda, r.t1.total,
                    r.t2.luz, r.t2.agua, r.t2.internet, r.t2.renda, r.t2.total).forEachIndexed { i, v ->
                    Celula(euro(v), false, forte || i == 4 || i == 9)
                }
            }
        }
    }
}

/* ---------------- Arquivo dos anos passados (só consulta) ---------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcraArquivo(vm: AppViewModel) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.prepararArquivo() }
    val anos = vm.anosArquivo
    Text(
        "Aqui consultas as folhas dos anos passados. É só para ver: nada do que está aqui pode ser alterado.",
        style = MaterialTheme.typography.bodyMedium
    )
    if (anos.isEmpty()) {
        Seccao("🗄️ Arquivo") {
            Text("Ainda não encontrei folhas de anos anteriores no Drive (\"Despesas T1 T2 Ponte <ano>\").")
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        anos.forEach { a ->
            FilterChip(
                selected = vm.arquivoAno == a,
                onClick = { vm.abrirArquivo(a) },
                label = { Text(a.toString()) },
                leadingIcon = { Icon(Icons.Filled.Inventory2, null, Modifier.size(18.dp)) }
            )
        }
    }
    val ano = vm.arquivoAno ?: return
    if (vm.arquivoACarregar) LinearProgressIndicator(Modifier.fillMaxWidth())

    Seccao("📊 Resumo de $ano — quanto pagou cada casa") {
        TabelaResumo(vm.arquivoResumo)
    }

    // Escolha do mês
    var menuMes by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = { vm.arquivoMudarMes(-1) }, enabled = vm.arquivoMes > 1) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mês anterior")
        }
        Box {
            OutlinedButton(onClick = { menuMes = true }) {
                Text("${MESES[vm.arquivoMes - 1]} $ano", style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(menuMes, { menuMes = false }) {
                MESES.forEachIndexed { i, nome ->
                    DropdownMenuItem(text = { Text(nome) }, onClick = { menuMes = false; vm.arquivoEscolherMes(i + 1) })
                }
            }
        }
        IconButton(onClick = { vm.arquivoMudarMes(1) }, enabled = vm.arquivoMes < 12) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, "Mês seguinte")
        }
    }

    val d = vm.arquivoDados
    if (d == null || d.year != ano || d.month != vm.arquivoMes) {
        if (!vm.arquivoACarregar) Text("Sem dados para este mês.")
        return
    }

    Seccao("💶 Quanto pagou cada casa — ${d.mes}") {
        TabelaCasas(d.t1, d.t2, d.total)
        d.alertas.forEach { Alerta(it) }
    }

    Seccao("📏 Leituras dos contadores") {
        d.leituras.forEach { l ->
            val txt = if (l.calculado) "consumo ${fmtNum(l.consumo)} ${l.unit}"
            else "${fmtNum(l.anterior)} → ${fmtNum(l.atual)} · consumo ${fmtNum(l.consumo)} ${l.unit}"
            LinhaValor(l.label, txt)
            if (l.foto.isNotBlank()) TextButton(onClick = { abrirLink(ctx, l.foto) }) {
                Icon(Icons.Filled.Photo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Ver foto")
            }
        }
        Alerta(d.alertaLuzLeituras)
    }

    Seccao("📄 Faturas") {
        listOf("luz" to "💡 Luz", "agua" to "💧 Água", "internet" to "🌐 Internet").forEach { (tipo, nome) ->
            val f = d.faturas[tipo]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("$nome: ${euro(f?.valor)}", Modifier.weight(1f), color = corDoTipo(tipo), fontWeight = FontWeight.SemiBold)
                if (!f?.url.isNullOrBlank()) {
                    TextButton(onClick = { abrirLink(ctx, f!!.url) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Abrir")
                    }
                } else {
                    Text("sem fatura", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (d.pastaFaturas.isNotBlank()) {
            OutlinedButton(onClick = { abrirLink(ctx, d.pastaFaturas) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Folder, null); Spacer(Modifier.width(6.dp)); Text("Abrir pasta das faturas no Drive")
            }
        }
    }

    Seccao("💡 Fatura da luz — linhas") {
        d.linhasLuz.filter { (it.semIva ?: 0.0) != 0.0 }.forEach { l ->
            LinhaValor(l.nome, euro(l.comIva))
        }
        HorizontalDivider()
        LinhaValor("TOTAL FATURA LUZ", euro(d.totalLuzCalculado), forte = true)
    }

    Seccao("🏠 Rendas") {
        LinhaValor("Renda T1", euro(d.rendaT1))
        LinhaValor("Renda T2", euro(d.rendaT2))
    }
}

@Composable
private fun Celula(t: String, primeira: Boolean, forte: Boolean) {
    Text(
        t, modifier = Modifier.width(if (primeira) 96.dp else 84.dp).padding(vertical = 4.dp, horizontal = 2.dp),
        textAlign = if (primeira) TextAlign.Start else TextAlign.End,
        fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun Contactos(vm: AppViewModel) {
    val base = vm.contactos
    if (base.isEmpty()) return
    var lista by remember(base) { mutableStateOf(base) }
    Seccao("👥 Contactos dos inquilinos") {
        Text("Usados nas mensagens de WhatsApp. O e-mail Google é quem pode abrir as faturas e as fotos no Drive.",
            style = MaterialTheme.typography.bodySmall)
        // Mostra por casa: T1 (1.ª e 2.ª pessoa), depois T2 (1.ª e 2.ª pessoa).
        val ordem = lista.indices.sortedWith(compareBy({ lista[it].casa }, { lista[it].pessoa }))
        ordem.forEach { i ->
            val c = lista[i]
            if (c.pessoa == 1) {
                HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                Text("🏠 ${c.casa}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
            } else {
                HorizontalDivider()
            }
            Text(if (c.pessoa == 1) "1.ª pessoa" else "2.ª pessoa (se a casa estiver arrendada a duas pessoas)",
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            fun muda(n: Contacto) { lista = lista.toMutableList().also { it[i] = n } }
            OutlinedTextField(c.nome, { muda(c.copy(nome = it)) }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(c.telemovel, { muda(c.copy(telemovel = it)) }, label = { Text("Telemóvel") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(c.email, { muda(c.copy(email = it)) }, label = { Text("E-mail (Google)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        }
        Button(onClick = { vm.guardarContactos(lista) }, enabled = lista != base, modifier = Modifier.fillMaxWidth()) {
            Text("Guardar contactos")
        }
    }
}

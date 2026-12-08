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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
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
import pt.ponte.despesas.Mes
import pt.ponte.despesas.Whats
import pt.ponte.despesas.euro
import pt.ponte.despesas.fmtNum

/* ---------------- Leituras dos contadores ---------------- */

@Composable
fun EcraLeituras(vm: AppViewModel, d: Mes) {
    val ctx = LocalContext.current
    listOf("agua" to "💧 Água — leituras", "luz" to "💡 Luz — leituras").forEach { (tipo, titulo) ->
        Seccao(titulo) {
            if (d.month == 1) Text(
                "Em janeiro, a leitura anterior é a leitura final de dezembro do ano passado.",
                style = MaterialTheme.typography.bodySmall
            )
            d.leituras.filter { it.tipo == tipo }.forEach { l ->
                HorizontalDivider()
                Text(l.label, fontWeight = FontWeight.SemiBold)
                if (l.calculado) {
                    Text("Calculado: geral − T1 = ${l.consumo?.let { fmtNum(it) } ?: "—"} ${l.unit}")
                    return@forEach
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (l.anteriorEditavel) {
                        CampoNumero(vm, "B${l.row}", "Anterior", Modifier.weight(1f), l.unit)
                    } else {
                        OutlinedTextField(
                            value = fmtNum(l.anterior), onValueChange = {}, readOnly = true, enabled = false,
                            label = { Text("Anterior") }, suffix = { Text(l.unit) }, modifier = Modifier.weight(1f)
                        )
                    }
                    CampoNumero(vm, "C${l.row}", "Atual", Modifier.weight(1f), l.unit)
                }
                Text("Consumo: ${l.consumo?.let { fmtNum(it) + " " + l.unit } ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium)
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
                HorizontalDivider()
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
    listOf(
        Triple("luz", "💡 Fatura da luz", "B51"),
        Triple("agua", "💧 Fatura da água", "B16"),
        Triple("internet", "🌐 Fatura da internet", "B7")
    ).forEach { (tipo, titulo, cell) ->
        Seccao(titulo) {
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
    Seccao("💡 Linhas da fatura da luz (valores SEM IVA)") {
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
            } else {
                Text(l.nome, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CampoNumero(vm, "B${l.row}", "Sem IVA", Modifier.weight(1f), "€")
                    Column(Modifier.weight(1f)) {
                        Text("IVA ${l.iva?.let { fmtNum(it * 100) + "%" } ?: "—"} · ${l.tipo}", style = MaterialTheme.typography.bodySmall)
                        Text("c/ IVA: ${euro(l.comIva)}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    Seccao("Totais da luz") {
        LinhaValor("Acerto de cêntimos (a meias)", euro(d.acertoCentimos))
        LinhaValor("Total fixas c/ IVA", euro(d.totalFixas))
        LinhaValor("Total consumo c/ IVA", euro(d.totalConsumo))
        LinhaValor("TOTAL FATURA LUZ (com acerto)", euro(d.totalLuzCalculado), forte = true)
        CampoNumero(vm, "B51", "Valor da fatura da luz (total a pagar)", Modifier.fillMaxWidth(), "€")
        LinhaValor("Confirmação: luz cobrada − fatura", euro(d.confirmacaoLuz))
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
    fun linha(n: String, a: Double?, b: Double?, c: Double?, forte: Boolean = false) {
        val w = if (forte) FontWeight.Bold else FontWeight.Normal
        Row(Modifier.fillMaxWidth()) {
            Text(n, Modifier.weight(1.4f), fontWeight = w)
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
    linha("Eletricidade", t1.luz, t2.luz, tot.luz)
    linha("Água", t1.agua, t2.agua, tot.agua)
    linha("Internet", t1.internet, t2.internet, tot.internet)
    linha("Renda", t1.renda, t2.renda, tot.renda)
    linha("Acerto mês ant.", t1.acerto, t2.acerto, tot.acerto)
    HorizontalDivider()
    linha("TOTAL A PAGAR", t1.total, t2.total, tot.total, forte = true)
}

@Composable
private fun CartaoWhatsApp(casa: String, c: Casa, w: Whats) {
    val ctx = LocalContext.current
    Seccao("📲 $casa${if (w.nome.isNotBlank()) " — " + w.nome else ""}: ${euro(c.total)}") {
        Text(w.texto, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (w.numero.isBlank()) {
                        Toast.makeText(ctx, "Põe o número do $casa no separador Ano > Contactos.", Toast.LENGTH_LONG).show()
                    } else {
                        abrirLink(ctx, "https://wa.me/${w.numero}?text=" + Uri.encode(w.texto))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF25D366),
                    contentColor = androidx.compose.ui.graphics.Color.White)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text("Enviar ao $casa")
            }
            OutlinedButton(onClick = {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, w.texto)
                ctx.startActivity(Intent.createChooser(i, "Partilhar contas"))
            }) { Text("Partilhar…") }
        }
    }
}

/* ---------------- Resumo do ano e contactos ---------------- */

@Composable
fun EcraAno(vm: AppViewModel) {
    Seccao("📊 Resumo de ${vm.ano} — quanto paga cada casa") {
        if (vm.resumo.isEmpty()) {
            Text("A carregar…")
        } else {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                val cab = listOf("Mês", "T1 Luz", "T1 Água", "T1 Net", "T1 Renda", "T1 TOTAL",
                    "T2 Luz", "T2 Água", "T2 Net", "T2 Renda", "T2 TOTAL")
                Row { cab.forEachIndexed { i, h -> Celula(h, i == 0, true) } }
                vm.resumo.forEach { r ->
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
    }
    Contactos(vm)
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
        lista.forEachIndexed { i, c ->
            HorizontalDivider()
            Text(c.casa, fontWeight = FontWeight.SemiBold)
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

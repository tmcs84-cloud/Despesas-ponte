/**
 * Despesas Ponte — ligação entre a aplicação Android e as folhas
 * "Despesas T1 T2 Ponte <ano>" do Google Sheets.
 *
 * Como instalar (só uma vez):
 *  1. Abre https://script.google.com e cria um "Novo projeto".
 *  2. Apaga o que lá estiver e cola este ficheiro todo. Guarda.
 *  2b. À esquerda, em "Serviços", carrega no + e adiciona "Drive API" (serve para ler as faturas).
 *  3. Escolhe a função "configurar" lá em cima e carrega em "Executar".
 *     Aceita as autorizações. No "Registo de execução" aparece a CHAVE SECRETA.
 *  4. "Implementar" > "Nova implementação" > tipo "Aplicação Web":
 *       Executar como: Eu
 *       Quem tem acesso: Qualquer pessoa
 *     Copia o URL da aplicação Web (acaba em /exec).
 *  5. Na aplicação Android, mete esse URL e a chave secreta.
 *
 * A aplicação encontra sozinha a folha de cada ano pelo nome
 * "Despesas T1 T2 Ponte <ano>", por isso continua a funcionar em 2028, 2029…
 */

var NOME_FOLHA = 'Despesas T1 T2 Ponte ';
var MESES = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho',
  'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];

/* Células que a aplicação pode escrever (o resto são fórmulas da folha). */
var LEITURAS = [
  { row: 13, label: 'Água — geral', unit: 'm³', tipo: 'agua', foto: true },
  { row: 14, label: 'Água — T1', unit: 'm³', tipo: 'agua', foto: true },
  { row: 15, label: 'Água — T2', unit: 'm³', tipo: 'agua', foto: false, calculado: true },
  { row: 22, label: 'Luz — geral', unit: 'kWh', tipo: 'luz', foto: true },
  { row: 23, label: 'Luz — T1', unit: 'kWh', tipo: 'luz', foto: true },
  { row: 24, label: 'Luz — T2', unit: 'kWh', tipo: 'luz', foto: true }
];
var LINHAS_LUZ_INI = 30, LINHAS_LUZ_FIM = 46, OUTRAS_LINHAS_INI = 44;
var FATURAS = {
  luz: { cell: 'B4', label: 'Luz', subpasta: 'Faturas Luz', valor: 'B51', nome: 'Luz' },
  agua: { cell: 'C4', label: 'Água', subpasta: 'Faturas Água', valor: 'B16', nome: 'Água' },
  internet: { cell: 'D4', label: 'Internet', subpasta: 'Faturas Internet', valor: 'B7', nome: 'Internet' }
};

/* ---------- instalação ---------- */

function configurar() {
  var props = PropertiesService.getScriptProperties();
  var key = props.getProperty('APP_KEY');
  if (!key) {
    key = Utilities.getUuid().replace(/-/g, '') + Utilities.getUuid().replace(/-/g, '').slice(0, 8);
    props.setProperty('APP_KEY', key);
  }
  // Força as autorizações de Drive e Sheets.
  DriveApp.getRootFolder();
  anosDisponiveis_().forEach(function (y) { abrirAno_(y).getName(); });
  Logger.log('CHAVE SECRETA (mete-a na aplicação): ' + key);
  return key;
}

/* ---------- entrada ---------- */

function doGet() {
  return json_({ ok: true, app: 'Despesas Ponte', msg: 'Ligação ativa. Usa a aplicação Android.' });
}

function doPost(e) {
  try {
    var req = JSON.parse(e.postData.contents || '{}');
    var key = PropertiesService.getScriptProperties().getProperty('APP_KEY');
    if (!key || req.key !== key) return json_({ ok: false, error: 'Chave secreta errada.' });
    var lock = LockService.getScriptLock();
    lock.waitLock(20000);
    try {
      var out;
      switch (req.action) {
        case 'ping': out = { anos: anosDisponiveis_() }; break;
        case 'getMonth': out = getMonth_(req.year, req.month); break;
        case 'save': out = save_(req.year, req.month, req.values || {}, req.forcar || []); break;
        case 'uploadPhoto': out = uploadPhoto_(req); break;
        case 'uploadInvoice': out = uploadInvoice_(req); break;
        case 'readInvoice': out = readInvoice_(req); break;
        case 'summary': out = summary_(req.year); break;
        case 'contacts': out = contacts_(req.year); break;
        case 'saveContacts': out = saveContacts_(req.year, req.contacts || []); break;
        default: throw new Error('Ação desconhecida: ' + req.action);
      }
      out.ok = true;
      return json_(out);
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return json_({ ok: false, error: String(err && err.message || err) });
  }
}

function json_(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}

/* ---------- utilitários ---------- */

function abrirAno_(year) {
  var it = DriveApp.searchFiles('title = "' + NOME_FOLHA + year + '" and mimeType = "application/vnd.google-apps.spreadsheet" and trashed = false');
  if (!it.hasNext()) throw new Error('Não encontrei a folha "' + NOME_FOLHA + year + '" no Drive.');
  return SpreadsheetApp.openById(it.next().getId());
}

function anosDisponiveis_() {
  var it = DriveApp.searchFiles('title contains "' + NOME_FOLHA.trim() + '" and mimeType = "application/vnd.google-apps.spreadsheet" and trashed = false');
  var anos = [];
  while (it.hasNext()) {
    var m = it.next().getName().match(/(\d{4})\s*$/);
    if (m && anos.indexOf(+m[1]) < 0) anos.push(+m[1]);
  }
  return anos.sort();
}

function folhaMes_(ss, month) {
  var sh = ss.getSheetByName(MESES[month - 1]);
  if (!sh) throw new Error('Não encontrei o separador ' + MESES[month - 1] + '.');
  return sh;
}

function num_(v) { return (v === '' || v === null || v === undefined) ? null : (typeof v === 'number' ? v : (isNaN(+v) ? null : +v)); }
function str_(v) { return v === null || v === undefined ? '' : String(v); }

function urlDeFormula_(f) {
  var m = String(f || '').match(/https:\/\/[^"]+/);
  return m ? m[0] : '';
}

function idDeUrl_(url) {
  var m = String(url || '').match(/\/(?:d|folders)\/([A-Za-z0-9_-]{10,})/);
  return m ? m[1] : '';
}

function fixed2_(n) { return (Math.round((+n || 0) * 100) / 100).toFixed(2).replace('.', ','); }

/* ---------- ler um mês ---------- */

function getMonth_(year, month) {
  var ss = abrirAno_(year);
  var sh = folhaMes_(ss, month);
  var vals = sh.getRange('A1:F92').getValues();
  var forms = sh.getRange('A1:F92').getFormulas();
  var v = function (a1) { var r = sh.getRange(a1); return vals[r.getRow() - 1][r.getColumn() - 1]; };
  var f = function (a1) { var r = sh.getRange(a1); return forms[r.getRow() - 1][r.getColumn() - 1]; };

  var leituras = LEITURAS.map(function (l) {
    return {
      row: l.row, label: l.label, unit: l.unit, tipo: l.tipo, temFoto: l.foto,
      calculado: !!l.calculado,
      anterior: num_(v('B' + l.row)), anteriorEditavel: !l.calculado && !f('B' + l.row),
      atual: num_(v('C' + l.row)), atualEditavel: !l.calculado,
      consumo: num_(v('D' + l.row)),
      foto: urlDeFormula_(f('E' + l.row))
    };
  });

  var linhas = [];
  for (var r = LINHAS_LUZ_INI; r <= LINHAS_LUZ_FIM; r++) {
    linhas.push({
      row: r, nome: str_(v('A' + r)), semIva: num_(v('B' + r)), iva: num_(v('C' + r)),
      comIva: num_(v('D' + r)), tipo: str_(v('E' + r)), outra: r >= OUTRAS_LINHAS_INI
    });
  }

  var faturas = {};
  Object.keys(FATURAS).forEach(function (k) {
    faturas[k] = { url: urlDeFormula_(f(FATURAS[k].cell)), valor: num_(v(FATURAS[k].valor)) };
  });

  var casa = function (col) {
    return {
      luz: num_(v(col + '63')), agua: num_(v(col + '64')), internet: num_(v(col + '65')),
      renda: num_(v(col + '66')), acerto: num_(v(col + '67')), total: num_(v(col + '68'))
    };
  };

  var res = {
    year: year, month: month, mes: MESES[month - 1],
    pastas: { fotos: urlDeFormula_(f('E4')), faturas: urlDeFormula_(f('F4')) },
    leituras: leituras,
    alertaLuzLeituras: str_(v('F25')), difLuz: num_(v('D25')),
    internet: num_(v('B7')), agua: num_(v('B16')),
    linhasLuz: linhas,
    acertoCentimos: num_(v('B47')), totalFixas: num_(v('D48')), totalConsumo: num_(v('D49')),
    totalLuzCalculado: num_(v('D50')), faturaLuz: num_(v('B51')),
    rendaT1: num_(v('B56')), rendaT2: num_(v('B57')),
    acertoT1: num_(v('B67')), acertoT2: num_(v('C67')),
    t1: casa('B'), t2: casa('C'),
    total: {
      luz: num_(v('D63')), agua: num_(v('D64')), internet: num_(v('D65')),
      renda: num_(v('D66')), acerto: num_(v('D67')), total: num_(v('D68'))
    },
    alertas: [str_(v('F63')), str_(v('F64')), str_(v('F65')), str_(v('F68'))].filter(function (s) { return s; }),
    confirmacaoLuz: num_(v('B70')),
    faturas: faturas
  };
  var cts = contacts_(year).contacts;
  var temDados = function (c) { return c && (c.nome || c.telemovel); };
  var todos = function (casa, a, b) {
    var l = [mensagemWhatsApp_(res, casa, a)];
    if (temDados(b)) l.push(mensagemWhatsApp_(res, casa, b));
    return l;
  };
  res.whatsapp = {
    t1: mensagemWhatsApp_(res, 't1', cts[0]),
    t2: mensagemWhatsApp_(res, 't2', cts[1]),
    t1Todos: todos('t1', cts[0], cts[2]),
    t2Todos: todos('t2', cts[1], cts[3])
  };
  return res;
}

/* A mesma mensagem que os botões verdes da folha. */
function mensagemWhatsApp_(m, casa, c) {
  c = c || {};
  var d = m[casa];
  var p = String(c.telemovel || '').replace(/[^0-9]/g, '');
  var numero = p.length === 9 ? '351' + p : p;
  var t = 'Olá' + (c.nome ? ' ' + c.nome : '') + '! Seguem as contas de ' + m.mes.toLowerCase() + ':\n\n' +
    '💡 Luz: ' + fixed2_(d.luz) + ' €\n' +
    '💧 Água: ' + fixed2_(d.agua) + ' €\n' +
    '🌐 Internet: ' + fixed2_(d.internet) + ' €' +
    ((d.renda || 0) > 0 ? '\n🏠 Renda: ' + fixed2_(d.renda) + ' €' : '') +
    ((d.acerto || 0) > 0 ? '\n↩️ Falta pagar do mês anterior: ' + fixed2_(d.acerto) + ' €' :
      ((d.acerto || 0) < 0 ? '\n↩️ Troco a descontar do mês anterior: ' + fixed2_(d.acerto) + ' €' : '')) +
    '\n\n💶 Total a pagar: ' + fixed2_(d.total) + ' €\n\nFaturas:\n' +
    'Luz: ' + (m.faturas.luz.url || '(ainda não disponível)') + '\n\n' +
    'Água: ' + (m.faturas.agua.url || '(ainda não disponível)') + '\n\n' +
    'Internet: ' + (m.faturas.internet.url || '(ainda não disponível)');
  return { numero: numero, nome: c.nome || '', texto: t };
}

/* ---------- gravar valores ---------- */

function celulaPermitida_(sh, a1) {
  var m = String(a1).match(/^([A-F])(\d+)$/);
  if (!m) return false;
  var col = m[1], row = +m[2];
  if (col === 'C' && [13, 14, 22, 23, 24].indexOf(row) >= 0) return true;
  if (col === 'B' && [13, 14, 22, 23, 24].indexOf(row) >= 0) return !sh.getRange(a1).getFormula(); // só em janeiro
  if (col === 'B' && [7, 16, 51, 56, 57, 67].indexOf(row) >= 0) return true;
  if (col === 'C' && row === 67) return true;
  if (col === 'B' && row >= LINHAS_LUZ_INI && row <= LINHAS_LUZ_FIM) return true;
  if ((col === 'A' || col === 'C' || col === 'E') && row >= OUTRAS_LINHAS_INI && row <= LINHAS_LUZ_FIM) return true;
  return false;
}

/* Valor automático que o utilizador desbloqueou com o lápis na aplicação:
   pode substituir a fórmula, exceto as ligações (fotos e faturas). */
function celulaDesbloqueavel_(sh, a1) {
  var m = String(a1).match(/^([A-F])(\d+)$/);
  if (!m) return false;
  var row = +m[2];
  if (row < 7 || row > 70) return false;
  return !/HYPERLINK/i.test(sh.getRange(a1).getFormula());
}

function save_(year, month, values, forcar) {
  var ss = abrirAno_(year);
  var sh = folhaMes_(ss, month);
  var gravadas = [];
  Object.keys(values).forEach(function (a1) {
    var forcada = (forcar || []).indexOf(a1) >= 0 && celulaDesbloqueavel_(sh, a1);
    if (!forcada && !celulaPermitida_(sh, a1)) throw new Error('A célula ' + a1 + ' não pode ser alterada pela aplicação.');
    var val = values[a1];
    if (val === null || val === '') sh.getRange(a1).clearContent();
    else sh.getRange(a1).setValue(val);
    gravadas.push(a1);
  });
  SpreadsheetApp.flush();
  var res = getMonth_(year, month);
  res.gravadas = gravadas;
  return res;
}

/* ---------- pastas no Drive ----------
 * Despesas Casa Ponte / <ano> / "02 Fevereiro" / (faturas do mês)
 *                                              / Fotos contadores / (fotos do mês)
 * As pastas que faltarem são criadas sozinhas, e os links da linha 4 da folha (E4 e F4) são atualizados.
 */
var PASTA_RAIZ = 'Despesas Casa Ponte';

function subpasta_(pai, nome) {
  var it = pai.getFoldersByName(nome);
  return it.hasNext() ? it.next() : pai.createFolder(nome);
}

function pastasDoMes_(sh, year, month) {
  var nomeMes = ('0' + month).slice(-2) + ' ' + MESES[month - 1];
  var mes = null;
  // 1) a pasta do mês que já está ligada na folha (F4)
  var id = idDeUrl_(urlDeFormula_(sh.getRange('F4').getFormula()));
  if (id) {
    try { var f = DriveApp.getFolderById(id); if (f.getName() === nomeMes && !f.isTrashed()) mes = f; } catch (e) {}
  }
  // 2) senão, cria/encontra Despesas Casa Ponte / ano / mês
  if (!mes) {
    var it = DriveApp.getFoldersByName(PASTA_RAIZ);
    var raiz = it.hasNext() ? it.next() : DriveApp.createFolder(PASTA_RAIZ);
    mes = subpasta_(subpasta_(raiz, String(year)), nomeMes);
  }
  var fotos = subpasta_(mes, 'Fotos contadores');
  sh.getRange('E4').setFormula('=HYPERLINK("https://drive.google.com/drive/folders/' + fotos.getId() + '";"📷 Fotos contadores")');
  sh.getRange('F4').setFormula('=HYPERLINK("https://drive.google.com/drive/folders/' + mes.getId() + '";"📁 Pasta do mês")');
  return { mes: mes, fotos: fotos };
}

/* ---------- fotos dos contadores ---------- */

function uploadPhoto_(req) {
  var ss = abrirAno_(req.year);
  var sh = folhaMes_(ss, req.month);
  var l = LEITURAS.filter(function (x) { return x.row === +req.row && x.foto; })[0];
  if (!l) throw new Error('Esse contador não tem foto.');
  var pasta = pastasDoMes_(sh, req.year, req.month).fotos;
  var leitura = sh.getRange('C' + l.row).getValue();
  var nome = l.label.replace(' — ', ' ') + ' ' + MESES[req.month - 1].toLowerCase() + ' ' + req.year +
    (leitura !== '' ? ' - leitura ' + String(leitura).replace('.', ',') : '') + '.jpg';
  var blob = Utilities.newBlob(Utilities.base64Decode(req.data), req.mime || 'image/jpeg', nome);
  var file = pasta.createFile(blob);
  partilharComInquilinos_(ss, file);
  var url = 'https://drive.google.com/file/d/' + file.getId() + '/view';
  sh.getRange('E' + l.row).setFormula('=HYPERLINK("' + url + '";"📷 Foto")');
  SpreadsheetApp.flush();
  return { url: url, nome: nome, mes: getMonth_(req.year, req.month) };
}

/* ---------- faturas ---------- */

function uploadInvoice_(req) {
  var tipo = FATURAS[req.tipo];
  if (!tipo) throw new Error('Tipo de fatura desconhecido.');
  var ss = abrirAno_(req.year);
  var sh = folhaMes_(ss, req.month);
  if (req.valor !== undefined && req.valor !== null && req.valor !== '') {
    sh.getRange(tipo.valor).setValue(+req.valor);
  }
  var valor = sh.getRange(tipo.valor).getValue();
  var pasta = pastasDoMes_(sh, req.year, req.month).mes;
  var ext = (req.mime === 'application/pdf') ? '.pdf' : (req.mime === 'image/png' ? '.png' : (/^image\//.test(req.mime || '') ? '.jpg' : ''));
  var nome = tipo.nome + ' ' + MESES[req.month - 1].toLowerCase() + ' ' + req.year +
    (valor !== '' ? ' - ' + fixed2_(valor) + '€' : '') + ext;
  var blob = Utilities.newBlob(Utilities.base64Decode(req.data), req.mime || 'application/pdf', nome);
  var file = pasta.createFile(blob);
  partilharComInquilinos_(ss, file);
  var url = 'https://drive.google.com/file/d/' + file.getId() + '/view';
  sh.getRange(tipo.cell).setFormula('=HYPERLINK("' + url + '";"📄 ' + tipo.label + '")');
  SpreadsheetApp.flush();
  return { url: url, nome: nome, mes: getMonth_(req.year, req.month) };
}

/* Só os inquilinos (e-mails do separador WhatsApp) podem abrir, em modo leitura. */
function partilharComInquilinos_(ss, file) {
  try { file.setSharing(DriveApp.Access.PRIVATE, DriveApp.Permission.NONE); } catch (e) {}
  contacts_(null, ss).contacts.forEach(function (c) {
    if (!c.email) return;
    try { file.addViewer(c.email); } catch (e) { /* e-mail sem conta Google: ignora */ }
  });
}

/* ---------- resumo e contactos ---------- */

function summary_(year) {
  var ss = abrirAno_(year);
  var sh = ss.getSheetByName('Resumo do ano');
  var vals = sh.getRange('A4:K16').getValues();
  return {
    year: year,
    linhas: vals.map(function (r) {
      return {
        mes: str_(r[0]),
        t1: { luz: num_(r[1]), agua: num_(r[2]), internet: num_(r[3]), renda: num_(r[4]), total: num_(r[5]) },
        t2: { luz: num_(r[6]), agua: num_(r[7]), internet: num_(r[8]), renda: num_(r[9]), total: num_(r[10]) }
      };
    })
  };
}

/* Separador WhatsApp, agrupado por casa:
   linha 4 = T1 (1.ª pessoa), linha 5 = T1 (2.ª pessoa),
   linha 6 = T2 (1.ª pessoa), linha 7 = T2 (2.ª pessoa).
   (A ordem da lista abaixo é a que a aplicação espera: T1, T2, T1 2.ª, T2 2.ª.) */
var CASAS_CONTACTOS = [
  { casa: 'T1', pessoa: 1, row: 4 }, { casa: 'T2', pessoa: 1, row: 6 },
  { casa: 'T1', pessoa: 2, row: 5 }, { casa: 'T2', pessoa: 2, row: 7 }
];

function contacts_(year, ss) {
  ss = ss || abrirAno_(year);
  var sh = ss.getSheetByName('WhatsApp');
  var vals = sh.getRange('A4:D7').getValues();
  return {
    contacts: CASAS_CONTACTOS.map(function (k, i) {
      var r = vals[k.row - 4];
      return { casa: k.casa, pessoa: k.pessoa, nome: str_(r[1]), telemovel: str_(r[2]), email: str_(r[3]) };
    })
  };
}

function saveContacts_(year, list) {
  var ss = abrirAno_(year);
  var sh = ss.getSheetByName('WhatsApp');
  list.forEach(function (c, i) {
    var k = null;
    CASAS_CONTACTOS.forEach(function (x) { if (x.casa === c.casa && x.pessoa === +c.pessoa) k = x; });
    if (!k) k = CASAS_CONTACTOS[i];
    if (!k) return;
    if (k.pessoa === 2) sh.getRange(k.row, 1).setValue(k.casa + ' (2.ª pessoa)');
    sh.getRange(k.row, 2, 1, 3).setValues([[str_(c.nome), str_(c.telemovel), str_(c.email)]]);
  });
  return contacts_(year, ss);
}

/* ---------- ler a fatura e preencher os campos ---------- */

/*
 * Converte o PDF (ou a foto da fatura) num documento de texto com o OCR do Google Drive,
 * lê os valores e apaga o documento temporário. Não grava nada na folha:
 * a aplicação mostra os valores para confirmares antes de guardar.
 * Precisa do serviço avançado "Drive API" (ver LEIA-ME).
 */
function readInvoice_(req) {
  if (!FATURAS[req.tipo]) throw new Error('Tipo de fatura desconhecido.');
  var texto = textoDaFatura_(req.data, req.mime || 'application/pdf');
  var r = parseFatura_(req.tipo, texto);
  r.tipo = req.tipo;
  r.amostra = texto.slice(0, 400);
  r.texto = texto; // a aplicação usa-o para saber o tipo da fatura e a data de pagamento
  return r;
}

function textoDaFatura_(b64, mime) {
  if (typeof Drive === 'undefined' || !Drive.Files) {
    throw new Error('Falta ativar o serviço "Drive API" no projeto do script (Serviços > + > Drive API).');
  }
  var blob = Utilities.newBlob(Utilities.base64Decode(b64), mime, 'fatura-temporaria');
  var doc = Drive.Files.create({ name: 'fatura-temporaria (apagar)', mimeType: 'application/vnd.google-apps.document' },
    blob, { ocrLanguage: 'pt' });
  try {
    return DocumentApp.openById(doc.id).getBody().getText();
  } finally {
    try { Drive.Files.remove(doc.id); } catch (e) { try { DriveApp.getFileById(doc.id).setTrashed(true); } catch (e2) {} }
  }
}

function numPt_(s) {
  if (s === undefined || s === null) return null;
  s = String(s).replace(/[€\s]/g, '');
  if (/,\d+$/.test(s)) s = s.replace(/\./g, '').replace(',', '.');
  var n = parseFloat(s);
  return isNaN(n) ? null : n;
}

/* Lê os valores de uma fatura (Goldenergy, NOS, Câmara de Lamego ou outra). Função pura, para testar. */
function parseFatura_(tipo, texto) {
  var t = String(texto || '').replace(/ /g, ' ').replace(/\\/g, '').replace(/\s+/g, ' ');
  var D = '\\d{2}[\\/-]\\d{2}[\\/-]\\d{4}', N = '-?[\\d.]*\\d(?:,\\d+)?', S = '\\s+';
  var res = { total: null, linhas: {}, avisos: [] };

  // Total a pagar (por ordem de confiança).
  var totais = [
    /Valor Total a Pagar\s*€?\s*(-?[\d.]*\d,\d{2})/i,
    /TOTAL A PAGAR\s*€?\s*([\d.]*\d,\d{2})\s*€/,
    /Total da Fatura\s*€?\s*([\d.]*\d,\d{2})\s*€/i,
    /Total Faturado Per[íi]odo[^€]*?([\d.]*\d,\d{2})\s*€/i,
    /Valor desta fatura com IVA\s*€\s*([\d.]*\d,\d{2})/i,
    /Total a pagar até[^€]*€\s*([\d.]*\d,\d{2})/i,
    /Valor a Pagar\s*€?\s*([\d.]*\d,\d{2})/i,
    /Total a pagar\s*:?\s*€?\s*([\d.]*\d,\d{2})/i,
    /Montante\s*:?\s*€?\s*([\d.]*\d,\d{2})/i,
    /Total\s*\(?€\)?\s*:?\s*([\d.]*\d,\d{2})\s*€?/i
  ];
  for (var i = 0; i < totais.length && res.total === null; i++) {
    var m = t.match(totais[i]);
    if (m) res.total = numPt_(m[1]);
  }
  if (res.total === null) res.avisos.push('Não encontrei o total a pagar — escreve-o à mão.');

  // Período faturado (ex.: "Novembro de 2026").
  var per = t.match(/(Janeiro|Fevereiro|Março|Abril|Maio|Junho|Julho|Agosto|Setembro|Outubro|Novembro|Dezembro) de (20\d{2})/i);
  if (per) {
    var nomes = MESES.map(function (x) { return x.toLowerCase(); });
    res.periodo = { mes: nomes.indexOf(per[1].toLowerCase()) + 1, ano: +per[2] };
  }

  if (tipo === 'agua') {
    // Câmara de Lamego: "LEITURA ANTERIOR … 2026/10/22 380 2026/11/21 399 19".
    var la = t.match(/LEITURA ANTERIOR[\s\S]{0,300}?(\d{4}\/\d{2}\/\d{2})\s+(\d+(?:,\d+)?)\s+(\d{4}\/\d{2}\/\d{2})\s+(\d+(?:,\d+)?)\s+(\d+(?:,\d+)?)/i);
    if (la) {
      res.leitura = { dataAnterior: la[1], anterior: numPt_(la[2]), dataAtual: la[3], atual: numPt_(la[4]), consumo: numPt_(la[5]) };
      if (res.leitura.atual - res.leitura.anterior !== res.leitura.consumo) {
        res.avisos.push('Na fatura, ' + la[4] + ' − ' + la[2] + ' não dá o consumo de ' + la[5] + ' m³ — confirma as leituras.');
      }
    }
    // Confirmação: total sem IVA + IVA = total da fatura.
    var sIva = t.match(/Total S\/ IVA\s*([\d.]*\d,\d{2})\s*€/i), iva = t.match(/Total Iva[^)]*\)\s*([\d.]*\d,\d{2})\s*€/i);
    if (sIva && iva && res.total !== null) {
      var soma2 = Math.round((numPt_(sIva[1]) + numPt_(iva[1])) * 100) / 100;
      if (Math.abs(soma2 - res.total) > 0.01) {
        res.avisos.push('Sem IVA + IVA dá ' + fixed2_(soma2) + ' € e o total diz ' + fixed2_(res.total) + ' € — confirma o total.');
      }
    }
    return res;
  }
  if (tipo !== 'luz') return res;

  // Linhas da fatura da luz (valores sem IVA), para as linhas 30 a 43 da folha.
  var linha = function (prefixo, unid) {
    return new RegExp(prefixo + '[^\\d]*?(?:[\\d,]+ kVA' + S + ')?' + D + S + D + S + N + S + unid + S + N + S + '(' + N + ')' + S + '(\\d{1,2})(?!\\d)', 'gi');
  };
  var soma = function (row, v) {
    res.linhas[row] = Math.round(((res.linhas[row] || 0) + v) * 100) / 100;
  };
  var todas = function (re, fn) { var m; while ((m = re.exec(t)) !== null) fn(m); };

  todas(linha('Acesso às Redes Potência Contratada', 'Dia'), function (m) { soma(30, numPt_(m[1])); });
  todas(linha('(?<!Redes )Potência Contratada', 'Dia'), function (m) { soma(31, numPt_(m[1])); });
  todas(new RegExp('Consumo Eletricidade (Vazio|Ponta|Cheia)(?: medido| estimado)?' + S + D + S + D + S + N + S + 'kWh' + S + N + S + '(' + N + ')' + S + '(\\d{1,2})(?!\\d)', 'gi'),
    function (m) {
      var base = { vazio: 32, ponta: 33, cheia: 34 }[m[1].toLowerCase()];
      soma(+m[3] >= 20 ? base + 3 : base, numPt_(m[2]));
    });
  todas(linha('Contribuição Audiovisual', 'M[êe]s'), function (m) { soma(38, numPt_(m[1])); });
  todas(linha('Taxa de Exploração DGEG', 'M[êe]s'), function (m) { soma(39, numPt_(m[1])); });
  todas(linha('Imposto Especial de Consumo', 'kWh'), function (m) { soma(40, numPt_(m[1])); });
  todas(new RegExp('Encargo Tarifa Social[^\\d]*?(?:\\([^)]*\\))?[^\\d]*?' + D + S + D + S + N + S + 'kWh' + S + N + S + '(' + N + ')' + S + '(\\d{1,2})(?!\\d)', 'gi'),
    function (m) { soma(+m[2] >= 20 ? 42 : 41, numPt_(m[1])); });
  todas(new RegExp('Oferta Perman[êe]ncia' + S + D + S + D + S + N + S + N + S + '(' + N + ')' + S + '(\\d{1,2})(?!\\d)', 'gi'),
    function (m) { soma(43, -Math.abs(numPt_(m[1]))); });

  var ivas = { 30: .23, 31: .23, 32: .06, 33: .06, 34: .06, 35: .23, 36: .23, 37: .23, 38: .06, 39: .23, 40: .23, 41: .06, 42: .23, 43: .23 };
  var comIva = 0;
  Object.keys(res.linhas).forEach(function (r) { comIva += res.linhas[r] * (1 + ivas[r]); });
  res.totalLinhasComIva = Math.round(comIva * 100) / 100;
  if (!Object.keys(res.linhas).length) {
    res.avisos.push('Não consegui ler as linhas da fatura — só preenchi o total.');
  } else if (res.total !== null && Math.abs(res.totalLinhasComIva - res.total) > 0.05) {
    res.avisos.push('As linhas somam ' + fixed2_(res.totalLinhasComIva) + ' € e a fatura diz ' + fixed2_(res.total) +
      ' € — confirma as linhas antes de guardar.');
  }
  return res;
}

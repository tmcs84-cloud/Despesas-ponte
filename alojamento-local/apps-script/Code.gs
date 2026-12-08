/**
 * Alojamento Local — ligação entre a aplicação Android e a folha
 * "Controlo Alojamento Local - O Nosso Bairro" do Google Sheets.
 *
 * Como instalar (só uma vez):
 *  1. Abre https://script.google.com e cria um "Novo projeto".
 *  2. Apaga o que lá estiver e cola este ficheiro todo. Guarda.
 *  3. Escolhe a função "configurar" lá em cima e carrega em "Executar".
 *     Aceita as autorizações. No "Registo de execução" aparece a CHAVE SECRETA.
 *     O script também se arruma sozinho na pasta
 *     "Alojamento Local / ⚠️ Não mexer nem apagar" do Drive.
 *  4. "Implementar" > "Nova implementação" > tipo "Aplicação Web":
 *       Executar como: Eu
 *       Quem tem acesso: Qualquer pessoa
 *     Copia o URL da aplicação Web (acaba em /exec).
 *  5. Na aplicação Android, mete esse URL e a chave secreta.
 */

var ID_FOLHA = '1VC_zcIs8JkfJ5ICteeseW0yTzjIvgSiN7_uniZoVp3M';
var ID_PASTA_AL = '1JybnqjnkGCZrMCjPXRYMwiS2c7NiqmXO';           // "Alojamento Local"
var ID_PASTA_DOCS = '1vjGHBDl7_uXxynhL9pNOlkP5SlyVInhs';         // "Alojamento Local - Identificação dos hóspedes"
var NOME_PASTA_SCRIPT = '⚠️ Não mexer nem apagar';
var TZ = 'Europe/Lisbon';

/* Separador Reservas (colunas a contar de 1). As colunas D, I, J, K, L, M e
 * "Comunicar ao SIBA" de cada hóspede são fórmulas da folha: o script nunca lhes mexe. */
var NCOL = 89;            // A … CK
var MAX_HOSPEDES = 6;
var HOSP_INI = 18;        // R = Hóspede 1 - Nome
var HOSP_LARG = 12;
// posição dentro do bloco de cada hóspede
var H = { nome: 0, nacionalidade: 1, comunicar: 2, comunicado: 3, dataComunicacao: 4, tipoDoc: 5,
  numDoc: 6, paisEmissor: 7, dataNascimento: 8, localNascimento: 9, paisResidencia: 10, foto: 11 };

/* ---------- instalação ---------- */

function configurar() {
  var props = PropertiesService.getScriptProperties();
  var key = props.getProperty('APP_KEY');
  if (!key) {
    key = Utilities.getUuid().replace(/-/g, '') + Utilities.getUuid().replace(/-/g, '').slice(0, 8);
    props.setProperty('APP_KEY', key);
  }
  SpreadsheetApp.openById(ID_FOLHA).getName();
  DriveApp.getFolderById(ID_PASTA_DOCS).getName();
  arrumarScript_();
  Logger.log('CHAVE SECRETA (mete-a na aplicação): ' + key);
  return key;
}

/* Põe este script dentro de "Alojamento Local / ⚠️ Não mexer nem apagar". */
function arrumarScript_() {
  try {
    var al = DriveApp.getFolderById(ID_PASTA_AL);
    var it = al.getFoldersByName(NOME_PASTA_SCRIPT);
    var pasta = it.hasNext() ? it.next() : al.createFolder(NOME_PASTA_SCRIPT);
    var f = DriveApp.getFileById(ScriptApp.getScriptId());
    if (f.getName() === 'Projeto sem nome' || f.getName() === 'Untitled project') f.setName('Ligação da aplicação Alojamento Local');
    f.moveTo(pasta);
    Logger.log('Script guardado na pasta "Alojamento Local / ' + NOME_PASTA_SCRIPT + '".');
  } catch (e) {
    Logger.log('Não consegui mudar o script de pasta (não faz mal): ' + e);
  }
}

/* ---------- entrada ---------- */

function doGet() {
  return json_({ ok: true, app: 'Alojamento Local', msg: 'Ligação ativa. Usa a aplicação Android.' });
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
        case 'ping': out = { folha: SpreadsheetApp.openById(ID_FOLHA).getName() }; break;
        case 'tudo': out = tudo_(); break;
        case 'guardarReserva': out = guardarReserva_(req); break;
        case 'apagarReserva': out = apagarReserva_(req); break;
        case 'fotoDocumento': out = fotoDocumento_(req); break;
        case 'guardarDespesa': out = guardarDespesa_(req); break;
        case 'apagarDespesa': out = apagarDespesa_(req); break;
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

function folha_(nome) {
  var sh = SpreadsheetApp.openById(ID_FOLHA).getSheetByName(nome);
  if (!sh) throw new Error('Não encontrei o separador "' + nome + '" na folha.');
  return sh;
}

function str_(v) { return v === null || v === undefined ? '' : String(v).trim(); }
function num_(v) {
  if (v === '' || v === null || v === undefined) return null;
  if (typeof v === 'number') return v;
  var n = +String(v).replace(/\s|€/g, '').replace(',', '.');
  return isNaN(n) ? null : n;
}
/* Data da folha → "aaaa-mm-dd" (ou "" se vazia). */
function dataTxt_(v) {
  if (v instanceof Date && !isNaN(v)) return Utilities.formatDate(v, TZ, 'yyyy-MM-dd');
  var s = str_(v);
  var m = s.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  if (m) return m[3] + '-' + ('0' + m[2]).slice(-2) + '-' + ('0' + m[1]).slice(-2);
  return s;
}
/* "aaaa-mm-dd" → Date (meia-noite em Lisboa) ou "" */
function data_(s) {
  s = str_(s);
  if (!s) return '';
  var m = s.match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!m) throw new Error('Data inválida: ' + s);
  return new Date(+m[1], +m[2] - 1, +m[3]);
}
function link_(valor, formula) {
  var m = String(formula || '').match(/https:\/\/[^"]+/);
  if (m) return m[0];
  var s = str_(valor);
  return /^https:\/\//.test(s) ? s : '';
}
function idDeUrl_(url) {
  var m = String(url || '').match(/\/(?:d|folders)\/([A-Za-z0-9_-]{10,})/);
  return m ? m[1] : '';
}
function col_(n) { var s = ''; while (n > 0) { var r = (n - 1) % 26; s = String.fromCharCode(65 + r) + s; n = Math.floor((n - 1) / 26); } return s; }

/* ---------- ler tudo ---------- */

function tudo_() {
  return { reservas: reservas_(), despesas: despesas_(), hoje: Utilities.formatDate(new Date(), TZ, 'yyyy-MM-dd') };
}

function reservas_() {
  var sh = folha_('Reservas');
  var last = sh.getLastRow();
  if (last < 2) return [];
  var rg = sh.getRange(2, 1, last - 1, NCOL);
  var vals = rg.getValues(), forms = rg.getFormulas();
  var lista = [];
  for (var i = 0; i < vals.length; i++) {
    var r = vals[i], f = forms[i];
    if (!str_(r[0]) && !str_(r[1]) && !str_(r[2]) && !str_(r[4]) && !str_(r[7])) continue;
    var hosp = [];
    for (var h = 0; h < MAX_HOSPEDES; h++) {
      var b = HOSP_INI - 1 + h * HOSP_LARG;
      var g = {
        nome: str_(r[b + H.nome]), nacionalidade: str_(r[b + H.nacionalidade]),
        comunicar: str_(r[b + H.comunicar]), comunicado: str_(r[b + H.comunicado]),
        dataComunicacao: dataTxt_(r[b + H.dataComunicacao]), tipoDoc: str_(r[b + H.tipoDoc]),
        numDoc: str_(r[b + H.numDoc]), paisEmissor: str_(r[b + H.paisEmissor]),
        dataNascimento: dataTxt_(r[b + H.dataNascimento]), localNascimento: str_(r[b + H.localNascimento]),
        paisResidencia: str_(r[b + H.paisResidencia]), foto: link_(r[b + H.foto], f[b + H.foto])
      };
      hosp.push(g);
    }
    lista.push({
      row: i + 2, numero: str_(r[0]), entrada: dataTxt_(r[1]), saida: dataTxt_(r[2]), noites: num_(r[3]),
      titular: str_(r[4]), plataforma: str_(r[5]), numHospedes: num_(r[6]), valor: num_(r[7]),
      comissao: num_(r[8]), ivaComissao: num_(r[9]), ivaAlojamento: num_(r[10]), taxaTuristica: num_(r[11]),
      liquido: num_(r[12]), pagamento: str_(r[13]), modoPagamento: str_(r[14]), notas: str_(r[15]),
      pastaFotos: link_(r[16], f[16]), hospedes: hosp
    });
  }
  return lista;
}

function despesas_() {
  var sh = folha_('Despesas');
  var last = sh.getLastRow();
  if (last < 2) return [];
  var vals = sh.getRange(2, 1, last - 1, 6).getValues();
  var lista = [];
  vals.forEach(function (r, i) {
    if (!str_(r[0]) && !str_(r[2]) && !str_(r[4])) return;
    lista.push({ row: i + 2, data: dataTxt_(r[0]), categoria: str_(r[1]), descricao: str_(r[2]),
      fornecedor: str_(r[3]), valor: num_(r[4]), temFatura: str_(r[5]) });
  });
  return lista;
}

/* ---------- gravar reservas ---------- */

function proximoNumero_(sh) {
  var last = sh.getLastRow();
  if (last < 2) return 1;
  var max = 0;
  sh.getRange(2, 1, last - 1, 1).getValues().forEach(function (r) {
    var n = parseInt(String(r[0]).replace(/\D/g, ''), 10);
    if (!isNaN(n) && n > max) max = n;
  });
  return max + 1;
}

function linhaLivre_(sh) {
  var last = Math.max(sh.getLastRow(), 1);
  if (last >= 2) {
    var vals = sh.getRange(2, 1, last - 1, 8).getValues();
    for (var i = 0; i < vals.length; i++) {
      var r = vals[i];
      if (!str_(r[0]) && !str_(r[1]) && !str_(r[2]) && !str_(r[4]) && !str_(r[7])) return i + 2;
    }
  }
  return last + 1;
}

/* Confirma que a linha ainda é a mesma reserva (outra pessoa pode ter mexido entretanto). */
function confirmarLinha_(sh, row, numero) {
  var atual = str_(sh.getRange(row, 1).getValue());
  if (atual !== str_(numero)) {
    throw new Error('A reserva mudou na folha entretanto (outra pessoa pode ter alterado). Atualiza a lista e tenta outra vez.');
  }
}

function guardarReserva_(req) {
  var sh = folha_('Reservas');
  var r = req.reserva || {};
  if (!data_(r.entrada) || !data_(r.saida)) throw new Error('Falta a data de entrada ou de saída.');
  if (data_(r.saida) <= data_(r.entrada)) throw new Error('A saída tem de ser depois da entrada.');
  var row = +req.row || 0, numero;
  if (row >= 2) {
    confirmarLinha_(sh, row, req.numero);
    numero = str_(req.numero) || proximoNumero_(sh);
  } else {
    row = linhaLivre_(sh);
    numero = proximoNumero_(sh);
  }
  var nH = r.numHospedes === null || r.numHospedes === undefined || r.numHospedes === '' ? '' : +r.numHospedes;
  var valor = r.valor === null || r.valor === undefined || r.valor === '' ? '' : +r.valor;
  sh.getRange(row, 1, 1, 3).setValues([[numero, data_(r.entrada), data_(r.saida)]]);
  sh.getRange(row, 5, 1, 4).setValues([[str_(r.titular), str_(r.plataforma), nH, valor]]);
  sh.getRange(row, 14, 1, 3).setValues([[str_(r.pagamento), str_(r.modoPagamento), str_(r.notas)]]);
  sh.getRange(row, 2, 1, 2).setNumberFormat('dd/mm/yyyy');

  var hosp = req.hospedes || [];
  for (var h = 0; h < MAX_HOSPEDES; h++) {
    var g = hosp[h] || {};
    var c = HOSP_INI + h * HOSP_LARG;
    sh.getRange(row, c, 1, 2).setValues([[str_(g.nome), str_(g.nacionalidade)]]);
    sh.getRange(row, c + H.comunicado, 1, 8).setValues([[
      str_(g.comunicado), data_(g.dataComunicacao), str_(g.tipoDoc), str_(g.numDoc),
      str_(g.paisEmissor), data_(g.dataNascimento), str_(g.localNascimento), str_(g.paisResidencia)
    ]]);
    sh.getRange(row, c + H.dataComunicacao).setNumberFormat('dd/mm/yyyy');
    sh.getRange(row, c + H.dataNascimento).setNumberFormat('dd/mm/yyyy');
    if (!str_(g.nome) && !str_(g.numDoc)) sh.getRange(row, c + H.foto).clearContent();
  }
  SpreadsheetApp.flush();
  var out = tudo_();
  out.row = row;
  out.numero = String(numero);
  return out;
}

/* Apaga só o que foi escrito à mão (as fórmulas da linha continuam).
 * As fotos dos documentos ficam no Drive. */
function apagarReserva_(req) {
  var sh = folha_('Reservas');
  var row = +req.row;
  if (!(row >= 2)) throw new Error('Reserva inválida.');
  confirmarLinha_(sh, row, req.numero);
  ['A', 'B', 'C', 'E', 'F', 'G', 'H', 'N', 'O', 'P', 'Q'].forEach(function (c) { sh.getRange(c + row).clearContent(); });
  for (var h = 0; h < MAX_HOSPEDES; h++) {
    var c0 = HOSP_INI + h * HOSP_LARG;
    sh.getRange(row, c0, 1, 2).clearContent();
    sh.getRange(row, c0 + H.comunicado, 1, 9).clearContent();
  }
  SpreadsheetApp.flush();
  return tudo_();
}

/* ---------- fotos dos documentos ----------
 * Alojamento Local - Identificação dos hóspedes / "Reserva 3 - João Silva - 06-12-2026" / foto.jpg
 */
function fotoDocumento_(req) {
  var sh = folha_('Reservas');
  var row = +req.row, h = +req.hospede;
  if (!(row >= 2)) throw new Error('Guarda primeiro a reserva e depois junta a foto.');
  if (!(h >= 0 && h < MAX_HOSPEDES)) throw new Error('Hóspede inválido.');
  confirmarLinha_(sh, row, req.numero);
  var linha = sh.getRange(row, 1, 1, NCOL).getValues()[0];
  var pasta = null;
  var idQ = idDeUrl_(link_(linha[16], sh.getRange(row, 17).getFormula()));
  if (idQ) { try { pasta = DriveApp.getFolderById(idQ); if (pasta.isTrashed()) pasta = null; } catch (e) { pasta = null; } }
  if (!pasta) {
    var entrada = linha[1] instanceof Date ? Utilities.formatDate(linha[1], TZ, 'dd-MM-yyyy') : '';
    var nomePasta = 'Reserva ' + str_(linha[0]) + ' - ' + (str_(linha[4]) || 'sem nome') + (entrada ? ' - ' + entrada : '');
    var docs = DriveApp.getFolderById(ID_PASTA_DOCS);
    var it = docs.getFoldersByName(nomePasta);
    pasta = it.hasNext() ? it.next() : docs.createFolder(nomePasta);
    sh.getRange(row, 17).setFormula('=HYPERLINK("https://drive.google.com/drive/folders/' + pasta.getId() + '";"📁 Fotos")');
  }
  var c = HOSP_INI + h * HOSP_LARG;
  var nomeHosp = str_(linha[c - 1 + H.nome]) || ('Hóspede ' + (h + 1));
  var nome = 'Hóspede ' + (h + 1) + ' - ' + nomeHosp + ' - documento ' +
    Utilities.formatDate(new Date(), TZ, 'yyyy-MM-dd HH.mm') + '.jpg';
  var file = pasta.createFile(Utilities.newBlob(Utilities.base64Decode(req.data), req.mime || 'image/jpeg', nome));
  var url = 'https://drive.google.com/file/d/' + file.getId() + '/view';
  sh.getRange(row, c + H.foto).setFormula('=HYPERLINK("' + url + '";"🪪 Documento")');
  SpreadsheetApp.flush();
  var out = tudo_();
  out.url = url;
  return out;
}

/* ---------- despesas ---------- */

function guardarDespesa_(req) {
  var sh = folha_('Despesas');
  var d = req.despesa || {};
  if (!data_(d.data)) throw new Error('Falta a data da despesa.');
  if (num_(d.valor) === null) throw new Error('Falta o valor da despesa.');
  var row = +req.row || 0;
  if (!(row >= 2)) {
    row = 0;
    var last = sh.getLastRow();
    if (last >= 2) {
      var vals = sh.getRange(2, 1, last - 1, 6).getValues();
      for (var i = 0; i < vals.length && !row; i++) {
        if (!str_(vals[i][0]) && !str_(vals[i][2]) && !str_(vals[i][4])) row = i + 2;
      }
    }
    if (!row) row = Math.max(last, 1) + 1;
  }
  sh.getRange(row, 1, 1, 6).setValues([[data_(d.data), str_(d.categoria), str_(d.descricao), str_(d.fornecedor),
    num_(d.valor), str_(d.temFatura)]]);
  sh.getRange(row, 1).setNumberFormat('dd/mm/yyyy');
  SpreadsheetApp.flush();
  return tudo_();
}

function apagarDespesa_(req) {
  var sh = folha_('Despesas');
  var row = +req.row;
  if (!(row >= 2)) throw new Error('Despesa inválida.');
  sh.getRange(row, 1, 1, 6).clearContent();
  SpreadsheetApp.flush();
  return tudo_();
}

/**
 * Controlo de Horas — ligação entre a aplicação Android e a folha
 * "Controlo de Horas" do Google Sheets (criada sozinha por este script).
 *
 * Como instalar (só uma vez):
 *  1. Abre https://script.google.com e cria um "Novo projeto".
 *  2. Apaga o que lá estiver e cola este ficheiro todo. Guarda.
 *  3. Escolhe a função "configurar" lá em cima e carrega em "Executar".
 *     Aceita as autorizações. No "Registo de execução" aparece a CHAVE SECRETA.
 *     O script cria a pasta "Controlo de Horas" no Drive, com a folha lá dentro,
 *     e arruma-se sozinho na subpasta "⚠️ Não mexer nem apagar".
 *  4. "Implementar" > "Nova implementação" > tipo "Aplicação Web":
 *       Executar como: Eu
 *       Quem tem acesso: Qualquer pessoa
 *     Copia o URL da aplicação Web (acaba em /exec).
 *  5. Na aplicação Android, mete esse URL e a chave secreta.
 */

var NOME_PASTA = 'Controlo de Horas';
var NOME_FOLHA = 'Controlo de Horas';
var NOME_PASTA_SCRIPT = '⚠️ Não mexer nem apagar';
var TZ = 'Europe/Lisbon';
var VALOR_HORA_PADRAO = 10;

/* Separador Registos — uma linha por dia de trabalho. */
var CAB = ['Data', 'Dia', 'Manhã entrada', 'Manhã saída', 'Tarde entrada', 'Tarde saída',
  'Horas', '€ / hora', 'Valor', 'Recebido', 'Falta receber', 'Estado', 'Notas'];
var C = { data: 1, dia: 2, me: 3, ms: 4, te: 5, ts: 6, horas: 7, valorHora: 8, valor: 9,
  recebido: 10, falta: 11, estado: 12, notas: 13 };
var DIAS = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'];

/* ---------- instalação ---------- */

function configurar() {
  var props = PropertiesService.getScriptProperties();
  var key = props.getProperty('APP_KEY');
  if (!key) {
    key = Utilities.getUuid().replace(/-/g, '') + Utilities.getUuid().replace(/-/g, '').slice(0, 8);
    props.setProperty('APP_KEY', key);
  }
  var ss = livro_();
  Logger.log('Folha: ' + ss.getUrl());
  Logger.log('CHAVE SECRETA (mete-a na aplicação): ' + key);
  return key;
}

/* Abre a folha; se ainda não existir, cria a pasta, a folha e os separadores. */
function livro_() {
  var props = PropertiesService.getScriptProperties();
  var id = props.getProperty('FOLHA_ID');
  if (id) {
    try { return SpreadsheetApp.openById(id); } catch (e) { /* foi apagada: cria outra */ }
  }
  var it = DriveApp.getRootFolder().getFoldersByName(NOME_PASTA);
  var pasta = it.hasNext() ? it.next() : DriveApp.getRootFolder().createFolder(NOME_PASTA);
  var ss = SpreadsheetApp.create(NOME_FOLHA);
  DriveApp.getFileById(ss.getId()).moveTo(pasta);
  props.setProperty('FOLHA_ID', ss.getId());
  prepararFolha_(ss);
  arrumarScript_(pasta);
  return ss;
}

function prepararFolha_(ss) {
  ss.setSpreadsheetLocale('pt_PT');
  ss.setSpreadsheetTimeZone(TZ);
  var sh = ss.getSheets()[0];
  sh.setName('Registos');
  sh.getRange(1, 1, 1, CAB.length).setValues([CAB]).setFontWeight('bold')
    .setBackground('#1F4E5F').setFontColor('#FFFFFF');
  sh.setFrozenRows(1);
  sh.getRange('A:A').setNumberFormat('dd/mm/yyyy');
  sh.getRange('C:F').setNumberFormat('@');
  sh.getRange('G:G').setNumberFormat('[h]:mm');
  sh.getRange('H:K').setNumberFormat('#,##0.00 €');
  sh.setColumnWidths(1, CAB.length, 105);
  sh.setColumnWidth(C.notas, 220);
  var regras = [
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Pago').setBackground('#D7EFD9')
      .setRanges([sh.getRange('L2:L')]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Parcial').setBackground('#FCE8C3')
      .setRanges([sh.getRange('L2:L')]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Por pagar').setBackground('#F8D4D1')
      .setRanges([sh.getRange('L2:L')]).build()
  ];
  sh.setConditionalFormatRules(regras);

  var cfg = ss.insertSheet('Definições');
  cfg.getRange('A1:B1').setValues([['Valor por hora (padrão)', VALOR_HORA_PADRAO]]);
  cfg.getRange('B1').setNumberFormat('#,##0.00 €');
  cfg.getRange('A1').setFontWeight('bold');
  cfg.setColumnWidth(1, 200);

  var rs = ss.insertSheet('Resumo');
  var ano = new Date().getFullYear();
  rs.getRange('A1:B1').setValues([['Ano', ano]]).setFontWeight('bold');
  rs.getRange('A3:F3').setValues([['Mês', 'Dias', 'Horas', 'Valor', 'Recebido', 'Falta receber']])
    .setFontWeight('bold').setBackground('#1F4E5F').setFontColor('#FFFFFF');
  var meses = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto',
    'Setembro', 'Outubro', 'Novembro', 'Dezembro'];
  var linhas = meses.map(function (m, i) {
    var r = i + 4, n = i + 1;
    var cond = '(YEAR(Registos!$A$2:$A)=$B$1)*(MONTH(Registos!$A$2:$A)=' + n + ')*(Registos!$A$2:$A<>"")';
    return [m,
      '=SUMPRODUCT(' + cond + ')',
      '=SUMPRODUCT(' + cond + '*N(+Registos!$G$2:$G))',
      '=SUMPRODUCT(' + cond + '*N(+Registos!$I$2:$I))',
      '=SUMPRODUCT(' + cond + '*N(+Registos!$J$2:$J))',
      '=D' + r + '-E' + r];
  });
  rs.getRange(4, 1, 12, 6).setValues(linhas);
  rs.getRange('A16:F16').setValues([['Total', '=SUM(B4:B15)', '=SUM(C4:C15)', '=SUM(D4:D15)', '=SUM(E4:E15)', '=SUM(F4:F15)']])
    .setFontWeight('bold');
  rs.getRange('C4:C16').setNumberFormat('[h]:mm');
  rs.getRange('D4:F16').setNumberFormat('#,##0.00 €');
  rs.setColumnWidths(1, 6, 110);
}

/* Põe este script dentro de "Controlo de Horas / ⚠️ Não mexer nem apagar". */
function arrumarScript_(pasta) {
  try {
    var it = pasta.getFoldersByName(NOME_PASTA_SCRIPT);
    var sub = it.hasNext() ? it.next() : pasta.createFolder(NOME_PASTA_SCRIPT);
    var f = DriveApp.getFileById(ScriptApp.getScriptId());
    if (f.getName() === 'Projeto sem nome' || f.getName() === 'Untitled project') f.setName('Ligação da aplicação Controlo de Horas');
    f.moveTo(sub);
  } catch (e) {
    Logger.log('Não consegui mudar o script de pasta (não faz mal): ' + e);
  }
}

/* ---------- entrada ---------- */

function doGet() {
  return json_({ ok: true, app: 'Controlo de Horas', msg: 'Ligação ativa. Usa a aplicação Android.' });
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
        case 'ping': out = { folha: livro_().getName() }; break;
        case 'tudo': out = tudo_(); break;
        case 'guardarDia': out = guardarDia_(req); break;
        case 'apagarDia': out = apagarDia_(req); break;
        case 'valorHora': out = valorHora_(req); break;
        case 'pagarMes': out = pagarMes_(req); break;
        case 'registarPagamento': out = registarPagamento_(req); break;
        case 'apagarPagamento': out = apagarPagamento_(req); break;
        case 'previsto': out = previsto_(req); break;
        default: throw new Error('Ação desconhecida: ' + req.action);
      }
      if (req.action !== 'ping' && req.action !== 'tudo' && req.action !== 'previsto' && req.action !== 'valorHora') {
        refazerFormulas_(registos_());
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

function registos_() { return livro_().getSheetByName('Registos'); }

function str_(v) { return v === null || v === undefined ? '' : String(v).trim(); }
function num_(v) {
  if (v === '' || v === null || v === undefined) return null;
  if (typeof v === 'number') return v;
  var n = +String(v).replace(/\s|€/g, '').replace(',', '.');
  return isNaN(n) ? null : n;
}
function dataTxt_(v) {
  if (v instanceof Date && !isNaN(v)) return Utilities.formatDate(v, TZ, 'yyyy-MM-dd');
  var s = str_(v);
  var m = s.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  if (m) return m[3] + '-' + ('0' + m[2]).slice(-2) + '-' + ('0' + m[1]).slice(-2);
  return s;
}
function data_(s) {
  var m = str_(s).match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!m) throw new Error('Data inválida: ' + s);
  return new Date(+m[1], +m[2] - 1, +m[3]);
}
/* "7:30" / "07:30" → "07:30"; vazio → "" */
function hora_(v) {
  if (v instanceof Date && !isNaN(v)) return Utilities.formatDate(v, TZ, 'HH:mm');
  var s = str_(v);
  if (!s) return '';
  var m = s.match(/^(\d{1,2})[:hH](\d{2})$/);
  if (!m || +m[1] > 23 || +m[2] > 59) throw new Error('Hora inválida: ' + s);
  return ('0' + m[1]).slice(-2) + ':' + m[2];
}
function min_(h) { var p = h.split(':'); return +p[0] * 60 + +p[1]; }
/* Minutos entre entrada e saída; se a saída for antes da entrada, passou da meia-noite. */
function periodo_(a, b) {
  if (!a || !b) return 0;
  var d = min_(b) - min_(a);
  return d <= 0 ? d + 1440 : d;
}
function minutosDia_(me, ms, te, ts) { return periodo_(me, ms) + periodo_(te, ts); }

function valorPadrao_() {
  var v = num_(livro_().getSheetByName('Definições').getRange('B1').getValue());
  return v === null ? VALOR_HORA_PADRAO : v;
}

/* ---------- leitura ---------- */

function tudo_() {
  var sh = registos_();
  var last = sh.getLastRow();
  var dias = [];
  if (last >= 2) {
    // A coluna das horas vem como texto ("9:00"): lida como valor, o Google devolve uma data de 1899.
    var horasTxt = sh.getRange(2, C.horas, last - 1, 1).getDisplayValues();
    sh.getRange(2, 1, last - 1, CAB.length).getValues().forEach(function (r, i) {
      var d = dataTxt_(r[C.data - 1]);
      if (!d) return;
      dias.push({
        row: i + 2, data: d,
        me: hora_(r[C.me - 1]), ms: hora_(r[C.ms - 1]), te: hora_(r[C.te - 1]), ts: hora_(r[C.ts - 1]),
        minutos: minutosTxt_(horasTxt[i][0]),
        valorHora: num_(r[C.valorHora - 1]), recebido: num_(r[C.recebido - 1]) || 0,
        notas: str_(r[C.notas - 1])
      });
    });
  }
  return { dias: dias, pagamentos: lerPagamentos_(), previstos: lerPrevistos_(), valorHora: valorPadrao_(), folha: livro_().getUrl() };
}

function minutosTxt_(t) {
  var m = String(t || '').trim().match(/^(\d+):(\d{2})/);
  return m ? (+m[1]) * 60 + (+m[2]) : 0;
}

/* ---------- escrita ---------- */

function linhaDaData_(sh, d) {
  var last = sh.getLastRow();
  if (last < 2) return 0;
  var vals = sh.getRange(2, 1, last - 1, 1).getValues();
  for (var i = 0; i < vals.length; i++) if (dataTxt_(vals[i][0]) === d) return i + 2;
  return 0;
}

function escreverLinha_(sh, row, d, me, ms, te, ts, vh, rec, notas, minsDiretos) {
  var dt = data_(d);
  var mins = (me || te) ? minutosDia_(me, ms, te, ts) : (minsDiretos || 0);
  sh.getRange(row, 1, 1, CAB.length).setValues([[
    dt, DIAS[dt.getDay()], me, ms, te, ts, mins / 1440, vh, '', rec, '', '', notas
  ]]);
  // Fórmulas sem vírgulas nem ponto e vírgula: funcionam em qualquer idioma da folha.
  sh.getRange(row, C.valor).setFormula('=G' + row + '*24*H' + row);
  sh.getRange(row, C.falta).setFormula('=(I' + row + '-J' + row + ')*(I' + row + '>J' + row + ')');
}

function ordenar_(sh) {
  var last = sh.getLastRow();
  if (last > 2) sh.getRange(2, 1, last - 1, CAB.length).sort(1);
}

function guardarDia_(req) {
  var sh = registos_();
  var d = str_(req.data);
  data_(d);
  var me = hora_(req.me), ms = hora_(req.ms), te = hora_(req.te), ts = hora_(req.ts);
  if (!!me !== !!ms) throw new Error('Na manhã falta a hora de ' + (me ? 'saída' : 'entrada') + '.');
  if (!!te !== !!ts) throw new Error('Na tarde falta a hora de ' + (te ? 'saída' : 'entrada') + '.');
  var minsDiretos = Math.round((num_(req.horas) || 0) * 60);
  if (!me && !te && minsDiretos <= 0) throw new Error('Mete as horas desse dia.');
  var vh = num_(req.valorHora);
  if (vh === null) vh = valorPadrao_();
  var rec = num_(req.recebido) || 0;
  var row = +req.row || 0;
  var existente = linhaDaData_(sh, d);
  // Se já houver outra linha para esse dia, usa essa (um registo por dia).
  if (existente && existente !== row) {
    if (row) sh.deleteRow(row);
    row = linhaDaData_(sh, d);
  }
  if (!row) row = sh.getLastRow() + 1;
  escreverLinha_(sh, row, d, me, ms, te, ts, vh, rec, str_(req.notas), minsDiretos);
  tirarPrevisto_(d); // o dia já foi trabalhado: deixa de ser só previsto
  ordenar_(sh);
  // As fórmulas referem a própria linha: depois de ordenar, volta a escrevê-las.
  refazerFormulas_(sh);
  aplicarAdiantamentos_(); // se houver dinheiro adiantado, paga já este dia
  return tudo_();
}

function refazerFormulas_(sh) {
  sh = sh || registos_();
  var last = sh.getLastRow();
  if (last < 2) return;
  var f = [], g = [];
  for (var r = 2; r <= last; r++) {
    f.push(['=G' + r + '*24*H' + r]);
    g.push(['=(I' + r + '-J' + r + ')*(I' + r + '>J' + r + ')']);
  }
  sh.getRange(2, C.valor, last - 1, 1).setFormulas(f);
  sh.getRange(2, C.falta, last - 1, 1).setFormulas(g);
  SpreadsheetApp.flush();
  // O estado vai como texto (as fórmulas com IF davam #ERROR! na folha em português).
  var v = sh.getRange(2, C.valor, last - 1, 2).getValues();
  sh.getRange(2, C.estado, last - 1, 1).setValues(v.map(function (x) {
    var val = num_(x[0]) || 0, rec = num_(x[1]) || 0;
    return [val <= 0 ? '' : rec >= val - 0.005 ? 'Pago' : rec > 0 ? 'Parcial' : 'Por pagar'];
  }));
}

function apagarDia_(req) {
  var sh = registos_();
  var row = linhaDaData_(sh, str_(req.data));
  if (!row) throw new Error('Esse dia já não está na folha.');
  sh.deleteRow(row);
  refazerFormulas_(sh);
  return tudo_();
}

function valorHora_(req) {
  var v = num_(req.valor);
  if (v === null || v < 0) throw new Error('Valor por hora inválido.');
  livro_().getSheetByName('Definições').getRange('B1').setValue(v);
  return tudo_();
}

/* ---------- pagamentos do patrão ----------
 * Cada pagamento fica numa linha do separador "Pagamentos" e é repartido pelos
 * dias por pagar, do mais antigo para o mais recente. A coluna "Repartição"
 * guarda quanto foi para cada dia (aaaa-mm-dd=valor;...) para se poder anular.
 * O que sobra depois de pagar tudo pode ser:
 *  - "Bónus": fica para o Tiago e não conta para os dias seguintes;
 *  - "Adiantamento": fica guardado e paga sozinho os próximos dias de trabalho
 *    (a coluna "Bónus/Sobrou" mostra quanto ainda falta usar). */

var CAB_PAG = ['Data do pagamento', 'Valor', 'Notas', 'Dias pagos', 'Bónus', 'Repartição', 'Tipo'];

function folhaPagamentos_() {
  var ss = livro_();
  var sh = ss.getSheetByName('Pagamentos');
  if (sh) {
    if (str_(sh.getRange(1, 5).getValue()) === 'Sobrou') sh.getRange(1, 5).setValue('Bónus');
    if (!str_(sh.getRange(1, 7).getValue())) sh.getRange(1, 7).setValue('Tipo').setFontWeight('bold')
      .setBackground('#1F4E5F').setFontColor('#FFFFFF');
    return sh;
  }
  sh = ss.insertSheet('Pagamentos', 1);
  sh.getRange(1, 1, 1, CAB_PAG.length).setValues([CAB_PAG]).setFontWeight('bold')
    .setBackground('#1F4E5F').setFontColor('#FFFFFF');
  sh.setFrozenRows(1);
  sh.getRange('A:A').setNumberFormat('dd/mm/yyyy');
  sh.getRange('B:B').setNumberFormat('#,##0.00 €');
  sh.getRange('E:E').setNumberFormat('#,##0.00 €');
  sh.getRange('F:F').setNumberFormat('@');
  sh.setColumnWidths(1, CAB_PAG.length, 120);
  sh.setColumnWidth(4, 320);
  sh.setColumnWidth(6, 260);
  return sh;
}

function lerPagamentos_() {
  var sh = livro_().getSheetByName('Pagamentos');
  if (!sh || sh.getLastRow() < 2) return [];
  return sh.getRange(2, 1, sh.getLastRow() - 1, CAB_PAG.length).getValues().map(function (r, i) {
    return {
      row: i + 2, data: dataTxt_(r[0]), valor: num_(r[1]) || 0, notas: str_(r[2]),
      sobrou: num_(r[4]) || 0, reparticao: str_(r[5]),
      tipo: str_(r[6]) === 'Adiantamento' ? 'adiantamento' : 'bonus'
    };
  }).filter(function (p) { return p.data; });
}

function centimos_(v) { return Math.round(v * 100); }

/* Põe "resto" (cêntimos) nos dias por pagar, do mais antigo para o mais recente.
 * Devolve o que sobrou e a repartição feita. */
function repartir_(resto) {
  var sh = registos_();
  var last = sh.getLastRow();
  var partes = [], textos = [];
  if (last >= 2 && resto > 0) {
    var vals = sh.getRange(2, 1, last - 1, CAB.length).getValues();
    var horasTxt = sh.getRange(2, C.horas, last - 1, 1).getDisplayValues();
    var linhas = vals.map(function (r, i) { return { r: r, row: i + 2, d: dataTxt_(r[0]), h: horasTxt[i][0] }; })
      .filter(function (x) { return x.d; })
      .sort(function (a, b) { return a.d < b.d ? -1 : a.d > b.d ? 1 : 0; });
    for (var k = 0; k < linhas.length && resto > 0; k++) {
      var x = linhas[k];
      var mins = minutosTxt_(x.h);
      var devido = centimos_(mins / 60 * (num_(x.r[C.valorHora - 1]) || 0));
      var rec = centimos_(num_(x.r[C.recebido - 1]) || 0);
      var falta = devido - rec;
      if (falta <= 0) continue;
      var poe = Math.min(falta, resto);
      sh.getRange(x.row, C.recebido).setValue((rec + poe) / 100);
      resto -= poe;
      partes.push(x.d + '=' + (poe / 100));
      var p = x.d.split('-');
      textos.push(p[2] + '/' + p[1] + ': ' + (poe / 100).toFixed(2).replace('.', ',') + ' €' + (poe < falta ? ' (parte)' : ''));
    }
  }
  return { resto: resto, partes: partes, textos: textos };
}

function registarPagamento_(req) {
  var valor = num_(req.valor);
  if (valor === null || valor <= 0) throw new Error('Mete o valor que recebeste.');
  var dataPag = str_(req.data);
  data_(dataPag);
  var r = repartir_(centimos_(valor));
  var tipo = str_(req.tipo) === 'adiantamento' ? 'Adiantamento' : 'Bónus';
  var ps = folhaPagamentos_();
  ps.appendRow([data_(dataPag), valor, str_(req.notas), r.textos.join(' · ') || '—', r.resto / 100, r.partes.join(';'), tipo]);
  return tudo_();
}

/* Usa o dinheiro adiantado que ainda não foi gasto para pagar os dias por pagar.
 * Corre sempre que se guarda um dia. */
function aplicarAdiantamentos_() {
  var ps = livro_().getSheetByName('Pagamentos');
  if (!ps || ps.getLastRow() < 2) return;
  var vals = ps.getRange(2, 1, ps.getLastRow() - 1, CAB_PAG.length).getValues();
  var lista = vals.map(function (r, i) { return { r: r, row: i + 2, d: dataTxt_(r[0]) }; })
    .filter(function (x) { return x.d && str_(x.r[6]) === 'Adiantamento' && (num_(x.r[4]) || 0) > 0; })
    .sort(function (a, b) { return a.d < b.d ? -1 : a.d > b.d ? 1 : 0; });
  lista.forEach(function (x) {
    var r = repartir_(centimos_(num_(x.r[4]) || 0));
    if (!r.partes.length) return;
    var txt = str_(x.r[3]);
    txt = (txt && txt !== '—' ? txt + ' · ' : '') + r.textos.join(' · ');
    var rep = str_(x.r[5]);
    rep = (rep ? rep + ';' : '') + r.partes.join(';');
    ps.getRange(x.row, 4, 1, 3).setValues([[txt, r.resto / 100, rep]]);
  });
}

/* Anula um pagamento: tira de cada dia o que lá tinha sido posto. */
function apagarPagamento_(req) {
  var ps = folhaPagamentos_();
  var row = +req.row || 0;
  if (row < 2 || row > ps.getLastRow()) throw new Error('Esse pagamento já não está na folha.');
  var rep = str_(ps.getRange(row, 6).getValue());
  var sh = registos_();
  rep.split(';').forEach(function (s) {
    var m = s.match(/^(\d{4}-\d{2}-\d{2})=([\d.]+)$/);
    if (!m) return;
    var r = linhaDaData_(sh, m[1]);
    if (!r) return;
    var rec = centimos_(num_(sh.getRange(r, C.recebido).getValue()) || 0);
    sh.getRange(r, C.recebido).setValue(Math.max(0, rec - centimos_(+m[2])) / 100);
  });
  ps.deleteRow(row);
  return tudo_();
}

/* Marca como pagos todos os dias de um mês ("aaaa-mm"): recebido = valor. */
function pagarMes_(req) {
  var mes = str_(req.mes);
  if (!/^\d{4}-\d{2}$/.test(mes)) throw new Error('Mês inválido.');
  var sh = registos_();
  var last = sh.getLastRow();
  if (last < 2) return tudo_();
  var vals = sh.getRange(2, 1, last - 1, CAB.length).getValues();
  vals.forEach(function (r, i) {
    if (dataTxt_(r[0]).slice(0, 7) !== mes) return;
    var mins = Math.round((num_(r[C.horas - 1]) || 0) * 1440);
    var valor = Math.round(mins / 60 * (num_(r[C.valorHora - 1]) || 0) * 100) / 100;
    sh.getRange(i + 2, C.recebido).setValue(valor);
  });
  return tudo_();
}


/* ---------- dias previstos (dias em que se conta ir trabalhar) ---------- */

function folhaPrevistos_() {
  var ss = livro_();
  var sh = ss.getSheetByName('Previstos');
  if (!sh) {
    sh = ss.insertSheet('Previstos');
    sh.getRange(1, 1, 1, 2).setValues([['Data', 'Notas']]).setFontWeight('bold')
      .setBackground('#1F4E5F').setFontColor('#FFFFFF');
    sh.setFrozenRows(1);
    sh.getRange('A:A').setNumberFormat('dd/mm/yyyy');
    sh.setColumnWidth(2, 260);
  }
  return sh;
}

function lerPrevistos_() {
  var sh = livro_().getSheetByName('Previstos');
  if (!sh || sh.getLastRow() < 2) return [];
  var out = [];
  sh.getRange(2, 1, sh.getLastRow() - 1, 2).getValues().forEach(function (r) {
    var d = dataTxt_(r[0]);
    if (d) out.push({ data: d, notas: str_(r[1]) });
  });
  return out;
}

function tirarPrevisto_(d) {
  var sh = livro_().getSheetByName('Previstos');
  if (!sh || sh.getLastRow() < 2) return;
  var vals = sh.getRange(2, 1, sh.getLastRow() - 1, 1).getValues();
  for (var i = vals.length - 1; i >= 0; i--) if (dataTxt_(vals[i][0]) === d) sh.deleteRow(i + 2);
}

function previsto_(req) {
  var d = str_(req.data);
  var dt = data_(d);
  tirarPrevisto_(d);
  if (req.marcar === true || req.marcar === 'true') {
    var sh = folhaPrevistos_();
    sh.appendRow([dt, str_(req.notas)]);
    if (sh.getLastRow() > 2) sh.getRange(2, 1, sh.getLastRow() - 1, 2).sort(1);
  }
  return tudo_();
}

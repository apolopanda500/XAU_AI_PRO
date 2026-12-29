/**
 * Parser detalhado das linhas reais do Journal/Experts do MetaTrader 5.
 *
 * Formato medido no log do terminal (2026-12-29):
 *   "MG 0 07:02:15.501 XAI_RefreshPredictions [REFRESC] http 404 | BTCUSD | corpo=35B | descartado (nao e previsao)"
 *   "PL 0 07:04:09.610 XAU_AI_PRO (GOLD,M15) [RESUMO] master=SIM | posicoes: 0 EA ... [magic 2026001] ..."
 *   "2026.12.29 07:05:01.231 XAU_AI_PRO (GOLD,M15) [ATR] SEM LEITURA | ..."
 *
 * Regra de ouro: NADA é inventado. Campo ausente fica `null` e a UI Mostra '--'.
 * A hora exibida é a do EVENTO (segundo campo do prefixo MT5), nunca a da leitura.
 */

export type JournalDetail = {
  /** Hora do evento no log, em ms desde a epoch (UTC local do terminal). */
  eventMs: number | null;
  /** Texto bruto da hora do evento (HH:MM:SS.mmm). */
  eventTime: string;
  /** Código curto do thread/ordem do MT5 (ex.: MG, QE, PL). */
  code: string | null;
  /** Arquivo/EA que escreveu a linha (ex.: XAU_AI_PRO, XAI_RefreshPredictions). */
  source: string | null;
  /** Símbolo/par citado, quando presente. */
  symbol: string | null;
  /** Timeframe citado, quando presente (ex.: M15). */
  timeframe: string | null;
  /** Tag entre colchetes (ex.: [ATR], [CENARIO], [RESUMO], [REFRESC]). */
  tag: string | null;
  /** Status HTTP, quando a linha registra uma chamada. */
  httpStatus: number | null;
  /** Código de retorno/sinal curto (ex.: SEM_LEITURA, TENDENCIA_FORTE). */
  signal: string | null;
  /** Pedaços `chave=valor` (ex.: ADX=36.5, ATR%=0.35, lote x1.00). */
  metrics: Array<{ key: string; value: string }>;
  /** Mensagem limpa, sem o prefixo técnico repetido. */
  message: string;
};

const HORA_MT5 = /^(\d{4}\.\d{2}\.\d{2}\s+)?([A-Z]{1,3})\s+(\d+)\s+(\d{2}:\d{2}:\d{2}(?:\.\d{1,3})?)\s+(.*)$/;

const SYMBOLOS_CONHECIDOS = /(?:^|[|\s(])([A-Z]{3,8}(?:USD|EUR|GBP|JPY|GOLD|SILVER|XAU|XAG|BTC|ETH|SOL|BNB|USDT)(?:[._-]?(?:M\d+|H\d+|D1|W1|MN1))?)(?=[,|\s)]|$)/;

export function parseJournalLine(raw: string): JournalDetail {
  const linha = String(raw ?? '').trim();
  const base: JournalDetail = {
    eventMs: null,
    eventTime: '',
    code: null,
    source: null,
    symbol: null,
    timeframe: null,
    tag: null,
    httpStatus: null,
    signal: null,
    metrics: [],
    message: linha,
  };
  if (!linha) return base;

  let resto = linha;
  const m = linha.match(HORA_MT5);
  if (m) {
    const [, dataPrefixo, code, , hora, corpo] = m;
    base.code = code;
    base.eventTime = hora;
    const data = dataPrefixo ? dataPrefixo.trim().replace(/^(\d{4})\.(\d{2})\.(\d{2})/, '$1-$2-$3T') : '';
    const parsed = data ? new Date(`${data}${hora.length === 8 ? `${hora}.000` : hora}`) : null;
    if (parsed && !Number.isNaN(parsed.getTime())) base.eventMs = parsed.getTime();
    resto = corpo.trim();
  } else {
    const dataHora = linha.match(/^(\d{4}\.\d{2}\.\d{2}\s+\d{2}:\d{2}:\d{2}(?:\.\d{1,3})?)\s+(.*)$/);
    if (dataHora) {
      base.eventTime = dataHora[1].slice(-12);
      const parsed = new Date(dataHora[1].replace(/^(\d{4})\.(\d{2})\.(\d{2}) /, '$1-$2-$3T'));
      if (!Number.isNaN(parsed.getTime())) base.eventMs = parsed.getTime();
      resto = dataHora[2].trim();
    }
  }

  // Arquivo/EA: primeiro token antes do primeiro espaço ou '('.
  constNomeFonte(resto, base);

  const tag = resto.match(/\[([A-Z][A-Z0-9_/-]{1,24})\]/);
  if (tag) {
    base.tag = tag[1];
    resto = resto.replace(tag[0], '').trim();
  }

  const http = resto.match(/\bhttp\s+(\d{3})\b/i);
  if (http) base.httpStatus = Number(http[1]);

  // Símbolo e timeframe: preferir o parêntese (GOLD,M15), depois o pipe/campo.
  const par = resto.match(/\(([A-Z0-9_]+),([A-Z]\d+|D1|W1|MN1)\)/);
  if (par) {
    base.symbol = par[1];
    base.timeframe = par[2];
  }
  const tf = resto.match(/\b(M\d+|H\d+|D1|W1|MN1)\b/);
  if (tf && !base.timeframe) base.timeframe = tf[1];
  if (!base.symbol) {
    const simb = resto.match(SYMBOLOS_CONHECIDOS);
    if (simb) base.symbol = simb[1].replace(/[._-]?(?:M\d+|H\d+|D1|W1|MN1)$/, '');
  }

  const sinal = resto.match(/\b(SEM_LEITURA|TENDENCIA_FORTE|NEUTRAL|COMPRA|VENDA|BUY|SELL|SEM_SINAL|OK|FAIL|ERROR)\b/);
  if (sinal) base.signal = sinal[1];

  const metrics: Array<{ key: string; value: string }> = [];
  for (const pedaco of resto.split('|')) {
    const kv = pedaco.trim().match(/^([A-Za-z][A-Za-z0-9_%./-]{0,28})\s*=\s*(.+)$/);
    if (kv) {
      metrics.push({ key: kv[1], value: kv[2].trim().slice(0, 120) });
    }
  }
  base.metrics = metrics.slice(0, 8);
  base.message = resto.replace(/\s{2,}/g, ' ').trim();
  return base;
}

function constNomeFonte(texto: string, base: JournalDetail): void {
  const m = texto.match(/^([A-Za-z_][A-Za-z0-9_.-]*)(?:\s|\()/);
  if (m) {
    const candidato = m[1];
    // Descarta palavras comuns de prosa que não são nome de EA/script.
    if (!/^(http|info|error|warn|master|posicoes|dia|flutuante|entradas|acerto|escada|banca|trava|retorno)$/i.test(candidato)) {
      base.source = candidato;
    }
  }
}

/** Formata ms para HH:MM:SS no fuso do navegador, com fallback para o texto do log. */
export function horaDoEvento(d: JournalDetail, fallback: Date): string {
  if (d.eventTime) return d.eventTime.length > 8 ? d.eventTime.slice(-12) : d.eventTime;
  return fallback.toLocaleTimeString('pt-BR', { hour12: false });
}

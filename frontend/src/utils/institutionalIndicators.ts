export interface OhlcCandle {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
  volume?: number;
}

export interface LiquidityZone {
  priceLevel: number;
  strengthPct: number;
  type: "SUPPORT_LIQUIDITY" | "RESISTANCE_LIQUIDITY" | "POC_VOLUME";
  label: string;
}

/** VWAP Institucional + Bandas de Desvio Padrão (±1σ e ±2σ) */
export function computeVwapBands(candles: OhlcCandle[]) {
  let cumPV = 0;
  let cumVol = 0;
  let cumVar = 0;

  return candles.map((c) => {
    const typical = (c.high + c.low + c.close) / 3;
    const vol = Math.max(1, Number(c.volume ?? 1));
    cumPV += typical * vol;
    cumVol += vol;
    const vwap = cumPV / cumVol;
    cumVar += vol * Math.pow(typical - vwap, 2);
    const std = Math.sqrt(cumVar / cumVol);

    return {
      time: c.time,
      vwap,
      upper1: vwap + std,
      lower1: vwap - std,
      upper2: vwap + 2 * std,
      lower2: vwap - 2 * std,
    };
  });
}

/** Radar de Liquidez & Perfil de Volume (POC + Zonas de Varredura de Stops) */
export function detectLiquidityRadarZones(
  candles: OhlcCandle[],
  digits: number,
  bins = 24,
): LiquidityZone[] {
  if (candles.length < 20) return [];

  let minP = Infinity;
  let maxP = -Infinity;
  for (const c of candles) {
    if (c.low < minP) minP = c.low;
    if (c.high > maxP) maxP = c.high;
  }
  const range = maxP - minP;
  if (range <= 0) return [];

  const step = range / bins;
  const volBuckets = new Array<number>(bins).fill(0);

  for (const c of candles) {
    const mid = (c.high + c.low + c.close) / 3;
    const idx = Math.min(bins - 1, Math.max(0, Math.floor((mid - minP) / step)));
    volBuckets[idx] += Math.max(1, Number(c.volume ?? 1));
  }

  const maxVol = Math.max(...volBuckets, 1);
  const pocIdx = volBuckets.indexOf(maxVol);
  const pocPrice = Number((minP + (pocIdx + 0.5) * step).toFixed(digits));

  const recent = candles.slice(-60);
  const highSweep = Number(Math.max(...recent.map((c) => c.high)).toFixed(digits));
  const lowSweep = Number(Math.min(...recent.map((c) => c.low)).toFixed(digits));

  return [
    { priceLevel: pocPrice, strengthPct: 100, type: "POC_VOLUME", label: `POC Volume (${pocPrice.toFixed(digits)})` },
    { priceLevel: highSweep, strengthPct: 85, type: "RESISTANCE_LIQUIDITY", label: `Liquidez Compra/Stops (${highSweep.toFixed(digits)})` },
    { priceLevel: lowSweep, strengthPct: 85, type: "SUPPORT_LIQUIDITY", label: `Liquidez Venda/Stops (${lowSweep.toFixed(digits)})` },
  ];
}

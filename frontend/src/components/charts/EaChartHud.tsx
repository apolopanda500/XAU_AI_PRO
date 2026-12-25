import React from "react";

export interface EaLiveHudState {
  symbol: string;
  timeframe: string;
  digits: number;
  eaActive: boolean;
  eaReason?: string;
  signal: string;
  confidencePct: number | null;
  spreadPoints: number | null;
  positionSide: "BUY" | "SELL" | "NONE";
  positionVolume: number | null;
  floatingPnl: number | null;
  currency: string;
  entryPrice: number | null;
  stopLoss: number | null;
  takeProfit: number | null;
}

function formatPriceDynamic(value: number | null | undefined, digits: number): string {
  if (value === null || value === undefined || !Number.isFinite(value) || value <= 0) {
    return "—";
  }
  const safeDigits = Math.max(0, Math.min(8, Math.trunc(digits)));
  return value.toFixed(safeDigits);
}

export const EaChartHud: React.FC<{ state: EaLiveHudState | null }> = ({ state }) => {
  if (!state || !state.symbol) return null;

  const sigUpper = (state.signal || "NEUTRAL").toUpperCase();
  const sigColor =
    sigUpper.includes("BUY") ? "#10b981" : sigUpper.includes("SELL") ? "#ef4444" : "#94a3b8";
  const pnlVal = state.floatingPnl ?? 0;
  const pnlColor = pnlVal >= 0 ? "#10b981" : "#ef4444";

  return (
    <div
      style={{
        position: "absolute",
        top: "8px",
        left: "8px",
        zIndex: 20,
        pointerEvents: "none",
        background: "rgba(7, 11, 20, 0.84)",
        border: "1px solid rgba(148, 163, 184, 0.22)",
        borderRadius: "8px",
        padding: "6px 10px",
        fontFamily: "'JetBrains Mono', 'Consolas', monospace",
        fontVariantNumeric: "tabular-nums",
        fontSize: "11px",
        lineHeight: 1.45,
        color: "#e2e8f0",
      }}
    >
      <div style={{ display: "flex", gap: "8px", alignItems: "center" }}>
        <strong style={{ color: "#f8fafc" }}>
          {state.symbol} {state.timeframe}
        </strong>
        {state.spreadPoints !== null && (
          <span style={{ color: "#94a3b8", fontSize: "10px" }}>Spread: {state.spreadPoints} pts</span>
        )}
      </div>

      <div>
        <span style={{ color: "#94a3b8" }}>EA: </span>
        <strong style={{ color: state.eaActive ? "#10b981" : "#f59e0b" }}>
          {state.eaActive ? "OPERANDO" : "AGUARDANDO"}
        </strong>
      </div>

      <div>
        <span style={{ color: "#94a3b8" }}>IA: </span>
        <strong style={{ color: sigColor }}>
          {sigUpper}
          {state.confidencePct !== null && state.confidencePct > 0 ? ` (${state.confidencePct.toFixed(1)}%)` : ""}
        </strong>
      </div>

      <div>
        <span style={{ color: "#94a3b8" }}>POS: </span>
        {state.positionSide === "NONE" || !state.positionVolume ? (
          <span>SEM POSIÇÃO</span>
        ) : (
          <strong style={{ color: pnlColor }}>
            {state.positionSide} {state.positionVolume} · {pnlVal >= 0 ? "+" : ""}
            {pnlVal.toFixed(2)} {state.currency}
          </strong>
        )}
      </div>

      {state.positionSide !== "NONE" && (
        <div style={{ fontSize: "10px", color: "#cbd5e1", marginTop: "2px" }}>
          IN: {formatPriceDynamic(state.entryPrice, state.digits)} | SL:{" "}
          <span style={{ color: "#ef4444" }}>{formatPriceDynamic(state.stopLoss, state.digits)}</span> | TP:{" "}
          <span style={{ color: "#10b981" }}>{formatPriceDynamic(state.takeProfit, state.digits)}</span>
        </div>
      )}
    </div>
  );
};

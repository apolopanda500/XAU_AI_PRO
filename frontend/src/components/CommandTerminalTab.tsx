import React, { useState } from "react";
import { apiBase } from "../lib/api";

interface TerminalLine {
  id: string;
  type: "cmd" | "out" | "err";
  text: string;
}

function tokenLocal(): string {
  try {
    return (localStorage.getItem("xau-session-token") || "").trim();
  } catch {
    return "";
  }
}

async function apiGet(path: string) {
  const headers: Record<string, string> = {};
  const tok = tokenLocal();
  if (tok) headers.Authorization = `Bearer ${tok}`;
  const r = await fetch(`${apiBase()}${path}`, { headers });
  return r.json();
}

async function apiPost(path: string, body: unknown) {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  const tok = tokenLocal();
  if (tok) headers.Authorization = `Bearer ${tok}`;
  const r = await fetch(`${apiBase()}${path}`, { method: "POST", headers, body: JSON.stringify(body) });
  return r.json();
}

export const CommandTerminalTab: React.FC<{ activeSymbol: string; activeTimeframe: string }> = ({
  activeSymbol,
  activeTimeframe,
}) => {
  const [cmdInput, setCmdInput] = useState("");
  const [lines, setLines] = useState<TerminalLine[]>([
    { id: "init_1", type: "out", text: "XAU AI PRO · Terminal Unificado (Gateway 9027 Fail-Closed)" },
    { id: "init_2", type: "out", text: "Comandos: help | @ea | @ia | @risco | @modelos | @logs | clear" },
  ]);

  const appendLine = (type: TerminalLine["type"], text: string) => {
    setLines((prev) => [...prev.slice(-60), { id: `${Date.now()}_${Math.random()}`, type, text }]);
  };

  const runTerminalCommand = async (raw: string) => {
    const clean = raw.trim();
    if (!clean) return;
    appendLine("cmd", `$ ${clean}`);
    setCmdInput("");

    const token = clean.toLowerCase();
    if (token === "clear" || token === "limpar") {
      setLines([]);
      return;
    }
    if (token === "help" || token === "ajuda") {
      appendLine("out", "Comandos: @ea @ia @risco @modelos @logs clear (outros vão para /api/copilot/executar)");
      return;
    }

    try {
      if (token === "@ea" || token === "status") {
        const health = await apiGet("/api/health");
        const pos = await apiGet("/api/positions");
        appendLine("out", `[EA/GATEWAY] build=${health.gateway_build ?? "?"} | mt5=${health.terminal_connected ? "CONECTADO" : "OFF"} | posições=${(pos.positions || []).length}`);
        return;
      }
      if (token === "@ia") {
        if (!activeSymbol || !activeTimeframe) {
          appendLine("err", "[@ia] Selecione um ativo e timeframe no gráfico antes de consultar a IA.");
          return;
        }
        const data = await apiGet(`/api/ai/predict?symbol=${encodeURIComponent(activeSymbol)}&timeframe=${encodeURIComponent(activeTimeframe)}`);
        if (data.available) appendLine("out", `[@ia ${activeSymbol} ${activeTimeframe}] sinal=${data.signal} | conf=${data.confianca ?? data.confidence}% | modelo=${data.modelo || data.model}`);
        else appendLine("err", `[@ia] indisponível: ${data.reason || "sem modelo publicável"}`);
        return;
      }
      if (token === "@risco") {
        const r = await apiGet("/api/risk/state");
        appendLine("out", `[@risco] ok=${r.ok} | posições=${r.open_positions ?? 0} | trades_dia=${r.daily_trades ?? 0} | pnl_dia=${r.daily_pnl ?? 0}`);
        return;
      }
      if (token === "@modelos") {
        const m = await apiGet("/api/ai/trained");
        const pubs = m.publishable || [];
        appendLine("out", `[@modelos] total=${(m.models || []).length} | publicáveis=${pubs.length ? pubs.join(", ") : "nenhum"}`);
        return;
      }
      if (token === "@logs") {
        const j = await apiGet("/api/journal?limit=8");
        const entries: string[] = j.lines || j.entries || [];
        if (!entries.length) appendLine("out", "[@logs] Nenhuma linha recente retornada.");
        else entries.slice(-6).forEach((l) => appendLine("out", `  ${typeof l === "string" ? l : JSON.stringify(l)}`));
        return;
      }

      const execData = await apiPost("/api/copilot/executar", {
        comando: clean,
        symbol: activeSymbol,
        timeframe: activeTimeframe,
        confirm: false,
      });
      appendLine(execData.ok ? "out" : "err", JSON.stringify(execData));
    } catch {
      appendLine("err", "Erro de conexão com o Gateway 9027.");
    }
  };

  return (
    <div className="panel-box" style={{ background: "#050810", borderColor: "#1e293b" }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "8px", flexWrap: "wrap", gap: "6px" }}>
        <strong style={{ fontSize: "12.5px", color: "#10b981", fontFamily: "monospace" }}>TERMINAL UNIFICADO & BOTS (@ea · @ia · @risco · @modelos)</strong>
        <div style={{ display: "flex", gap: "4px", flexWrap: "wrap" }}>
          {["@ea", "@ia", "@risco", "@modelos", "@logs", "clear"].map((shortcut) => (
            <button key={shortcut} type="button" onClick={() => runTerminalCommand(shortcut)} style={{ height: "26px", minHeight: "26px", padding: "0 8px", fontSize: "11px" }}>
              {shortcut}
            </button>
          ))}
        </div>
      </div>

      <div style={{ height: "240px", overflowY: "auto", background: "#03050a", border: "1px solid #0f172a", borderRadius: "6px", padding: "8px", fontFamily: "'JetBrains Mono', 'Consolas', monospace", fontSize: "11px", lineHeight: 1.45, marginBottom: "8px" }}>
        {lines.map((l) => (
          <div key={l.id} style={{ color: l.type === "cmd" ? "#38bdf8" : l.type === "err" ? "#f87171" : "#cbd5e1", wordBreak: "break-word" }}>
            {l.text}
          </div>
        ))}
      </div>

      <form onSubmit={(e) => { e.preventDefault(); void runTerminalCommand(cmdInput); }} style={{ display: "flex", gap: "6px" }}>
        <input type="text" value={cmdInput} onChange={(e) => setCmdInput(e.target.value)} placeholder="Digite @ea, @ia, @risco, @modelos, @logs ou comando..." style={{ flex: 1, fontFamily: "monospace" }} />
        <button type="submit" style={{ borderColor: "#10b981", color: "#10b981" }}>Executar</button>
      </form>
    </div>
  );
};

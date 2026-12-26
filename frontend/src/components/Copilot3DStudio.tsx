import React, { useEffect, useRef, useState } from "react";
import { apiBase } from "../lib/api";

interface Copilot3DStudioProps {
  activeSymbol: string;
  activeTimeframe: string;
  aiSignal: string;
  eaActive: boolean;
}

interface CommandHistoryItem {
  id: string;
  role: "user" | "copilot";
  text: string;
  pendingConfirmCommand?: string;
}

function tokenLocal(): string {
  try {
    return (localStorage.getItem("xau-session-token") || "").trim();
  } catch {
    return "";
  }
}

export const Copilot3DStudio: React.FC<Copilot3DStudioProps> = ({
  activeSymbol,
  activeTimeframe,
  aiSignal,
  eaActive,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [input, setInput] = useState("");
  const [voiceEnabled, setVoiceEnabled] = useState(true);
  const [listening, setListening] = useState(false);
  const [busy, setBusy] = useState(false);
  const [history, setHistory] = useState<CommandHistoryItem[]>([
    { id: "boot", role: "copilot", text: "Núcleo EA + Copiloto 3D + IA pronto. Peça análise, status, limites ou controle do motor." },
  ]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    let animId = 0;
    let angle = 0;
    const sig = (aiSignal || "NEUTRAL").toUpperCase();
    const coreColor = sig.includes("BUY") ? "#10b981" : sig.includes("SELL") ? "#ef4444" : eaActive ? "#38bdf8" : "#f59e0b";

    const renderFrame = () => {
      if (document.visibilityState === "visible") {
        const w = canvas.width;
        const h = canvas.height;
        const cx = w / 2;
        const cy = h / 2;
        ctx.clearRect(0, 0, w, h);
        const grad = ctx.createRadialGradient(cx, cy, 4, cx, cy, 42);
        grad.addColorStop(0, coreColor);
        grad.addColorStop(1, "rgba(5, 8, 16, 0)");
        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.arc(cx, cy, 42, 0, Math.PI * 2);
        ctx.fill();
        for (let rIdx = 0; rIdx < 3; rIdx++) {
          ctx.save();
          ctx.translate(cx, cy);
          ctx.rotate(angle * (rIdx % 2 === 0 ? 1 : -0.8) + (rIdx * Math.PI) / 3);
          ctx.scale(1, 0.42);
          ctx.strokeStyle = coreColor;
          ctx.lineWidth = 1.6;
          ctx.globalAlpha = 0.75 - rIdx * 0.15;
          ctx.beginPath();
          ctx.arc(0, 0, 32 + rIdx * 5, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
        }
        ctx.fillStyle = "#f8fafc";
        ctx.beginPath();
        ctx.arc(cx, cy, 5, 0, Math.PI * 2);
        ctx.fill();
        angle += 0.025;
      }
      animId = window.requestAnimationFrame(renderFrame);
    };
    animId = window.requestAnimationFrame(renderFrame);
    return () => window.cancelAnimationFrame(animId);
  }, [aiSignal, eaActive]);

  const speakPtBr = (text: string) => {
    if (!voiceEnabled || typeof window === "undefined" || !("speechSynthesis" in window)) return;
    try {
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(text);
      utter.lang = "pt-BR";
      utter.rate = 1.05;
      window.speechSynthesis.speak(utter);
    } catch { /* noop */ }
  };

  const sendCommand = async (rawCmd: string, confirm = false) => {
    const cmd = rawCmd.trim();
    if (!cmd || busy) return;
    if (!confirm) {
      setHistory((prev) => [...prev.slice(-15), { id: `${Date.now()}_u`, role: "user", text: cmd }]);
      setInput("");
    }
    setBusy(true);
    try {
      const headers: Record<string, string> = { "Content-Type": "application/json" };
      const tok = tokenLocal();
      if (tok) headers.Authorization = `Bearer ${tok}`;
      const res = await fetch(`${apiBase()}/api/copilot/executar`, {
        method: "POST",
        headers,
        body: JSON.stringify({ comando: cmd, symbol: activeSymbol, timeframe: activeTimeframe, confirm }),
      });
      const data = await res.json();
      let replyText = "";
      if (data.requires_confirmation && !confirm) {
        replyText = data.message || "Esta ação exige sua confirmação explícita para prosseguir.";
      } else if (data.ok && data.analise) {
        const a = data.analise;
        replyText = `Análise ${activeSymbol} ${activeTimeframe}: Sinal ${a.signal || "NEUTRAL"} com confiança ${(a.confianca ?? 0).toFixed(1)}%.`;
      } else if (data.ok && data.ea_copilot_ia) {
        const s = data.ea_copilot_ia;
        replyText = `Motor ${s.motor_ativo ? "ATIVO" : "PAUSADO"} | Posições: ${s.posicoes_abertas} | Modelos prontos: ${(s.modelos_publicaveis || []).length}.`;
      } else if (data.ok) {
        replyText = `Comando executado com sucesso (${data.intent || "OK"}).`;
      } else {
        replyText = data.error || "Não foi possível executar o comando.";
      }
      setHistory((prev) => [...prev.slice(-15), { id: `${Date.now()}_c`, role: "copilot", text: replyText, pendingConfirmCommand: data.requires_confirmation && !confirm ? cmd : undefined }]);
      speakPtBr(replyText);
    } catch {
      const errMsg = "Falha de comunicação com o Gateway 9027.";
      setHistory((prev) => [...prev.slice(-15), { id: `${Date.now()}_e`, role: "copilot", text: errMsg }]);
    } finally {
      setBusy(false);
    }
  };

  const startVoiceRecognition = () => {
    const SpeechRec = (window as unknown as { SpeechRecognition?: new () => any; webkitSpeechRecognition?: new () => any }).SpeechRecognition
      || (window as unknown as { webkitSpeechRecognition?: new () => any }).webkitSpeechRecognition;
    if (!SpeechRec) {
      setHistory((prev) => [...prev, { id: `${Date.now()}_v`, role: "copilot", text: "Microfone não disponível neste navegador; use os botões rápidos ou digite abaixo." }]);
      return;
    }
    const rec = new SpeechRec();
    rec.lang = "pt-BR";
    rec.interimResults = false;
    rec.onstart = () => setListening(true);
    rec.onend = () => setListening(false);
    rec.onerror = () => setListening(false);
    rec.onresult = (event: any) => {
      const transcript = event?.results?.[0]?.[0]?.transcript;
      if (transcript) void sendCommand(transcript, false);
    };
    rec.start();
  };

  return (
    <div className="panel-box" style={{ marginBottom: "10px" }}>
      <div style={{ display: "flex", alignItems: "center", gap: "12px", marginBottom: "10px", flexWrap: "wrap" }}>
        <canvas ref={canvasRef} width={96} height={96} style={{ flexShrink: 0, borderRadius: "12px", background: "#050810" }} />
        <div style={{ flex: 1, minWidth: "180px" }}>
          <div style={{ display: "flex", alignItems: "center", gap: "6px", flexWrap: "wrap" }}>
            <strong style={{ fontSize: "14px", color: "#f8fafc" }}>COPILOTO 3D · EA + IA AO VIVO</strong>
            <span className="badge" style={{ background: "rgba(56,189,248,0.15)", color: "#38bdf8", border: "1px solid #38bdf8" }}>
              {activeSymbol || "SEM ATIVO"} {activeTimeframe}
            </span>
          </div>
          <div style={{ fontSize: "11px", color: "#94a3b8", marginTop: "3px" }}>Controle por voz ou texto conectado ao Gateway 9027 e aos modelos treinados por classe.</div>
          <div style={{ display: "flex", gap: "6px", marginTop: "8px", flexWrap: "wrap" }}>
            <button type="button" onClick={startVoiceRecognition} style={{ borderColor: listening ? "#ef4444" : "#38bdf8", color: listening ? "#ef4444" : "#38bdf8" }}>
              {listening ? "● Ouvindo..." : "🎤 Falar Comando"}
            </button>
            <button type="button" onClick={() => setVoiceEnabled((v) => !v)}>{voiceEnabled ? "🔊 Voz: ON" : "🔇 Voz: OFF"}</button>
          </div>
        </div>
      </div>

      <div style={{ display: "flex", gap: "6px", flexWrap: "wrap", marginBottom: "10px" }}>
        <button type="button" onClick={() => void sendCommand("Status completo da conta e EA")}>Status EA</button>
        <button type="button" onClick={() => void sendCommand("Analisar mercado atual com IA")}>Analisar IA</button>
        <button type="button" onClick={() => void sendCommand("Sugerir limites seguros")}>Sugerir Limites</button>
        <button type="button" onClick={() => void sendCommand("Pausar automatico")}>Pausar Auto</button>
      </div>

      <div style={{ maxHeight: "170px", overflowY: "auto", background: "#050810", border: "1px solid #1e293b", borderRadius: "8px", padding: "8px", marginBottom: "8px", display: "flex", flexDirection: "column", gap: "6px" }}>
        {history.map((item) => (
          <div key={item.id} style={{ fontSize: "11.5px", color: item.role === "user" ? "#38bdf8" : "#e2e8f0", padding: "4px 6px", borderRadius: "6px", background: item.role === "user" ? "rgba(56,189,248,0.08)" : "rgba(15,23,42,0.8)" }}>
            <strong>{item.role === "user" ? "Você: " : "Copiloto: "}</strong>
            <span>{item.text}</span>
            {item.pendingConfirmCommand && (
              <div style={{ marginTop: "6px" }}>
                <button type="button" onClick={() => void sendCommand(item.pendingConfirmCommand!, true)} style={{ background: "rgba(16,185,129,0.2)", borderColor: "#10b981", color: "#10b981" }}>
                  ✓ Confirmar Execução
                </button>
              </div>
            )}
          </div>
        ))}
      </div>

      <form onSubmit={(e) => { e.preventDefault(); void sendCommand(input, false); }} style={{ display: "flex", gap: "6px" }}>
        <input type="text" value={input} onChange={(e) => setInput(e.target.value)} placeholder="Digite um comando para EA + IA..." style={{ flex: 1 }} />
        <button type="submit" disabled={busy || !input.trim()} style={{ borderColor: "#f59e0b", color: "#f59e0b" }}>Enviar</button>
      </form>
    </div>
  );
};

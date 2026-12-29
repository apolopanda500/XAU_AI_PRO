import React from "react";

interface AutoMissingCheckProps {
  symbol: string;
  timeframe: string;
  broker: string;
  market: string;
  lotOrRiskSet: boolean;
  modelReady: boolean;
  /** Na visão de risco não se liga o AUTO: não exibir checklist de ativação. */
  visaoRisco?: boolean;
  lastGatewayError?: string;
}

export const AutoActivationDiagnostic: React.FC<AutoMissingCheckProps> = ({
  symbol,
  timeframe,
  broker,
  market,
  lotOrRiskSet,
  modelReady,
  visaoRisco = false,
  lastGatewayError,
}) => {
  if (visaoRisco) {
    if (!lastGatewayError) return null;
    return (
      <div className="panel-box" style={{ borderColor: "rgba(248, 113, 113, 0.5)", background: "rgba(248, 113, 113, 0.08)", marginBottom: "8px" }}>
        <div style={{ fontSize: "11px", color: "#f87171" }}>
          Retorno do Gateway: <strong>{lastGatewayError}</strong>
        </div>
      </div>
    );
  }

  const pendencias: string[] = [];
  if (!broker) pendencias.push("Selecione a Corretora em Configurações → Conexões");
  if (!market) pendencias.push("Selecione o Mercado em Configurações → Conexões");
  if (!symbol) pendencias.push("Escolha o Par em \"Par para operar\" ou na barra de ativos");
  if (!timeframe) pendencias.push("Escolha o Timeframe na barra superior");
  if (!lotOrRiskSet) pendencias.push("Defina o Lote ou um limite de risco");
  if (symbol && !modelReady) pendencias.push(`Treine/publique o modelo de ${symbol}`);

  if (pendencias.length === 0 && !lastGatewayError) return null;

  return (
    <div
      className="panel-box"
      style={{
        borderColor: "rgba(245, 158, 11, 0.5)",
        background: "rgba(245, 158, 11, 0.08)",
        marginBottom: "8px",
      }}
    >
      <div style={{ fontSize: "11.5px", fontWeight: 800, color: "#f59e0b", marginBottom: "4px" }}>
        Para ligar o automático (AUTO):
      </div>
      {pendencias.map((item) => (
        <div key={item} style={{ fontSize: "11px", color: "#fcd34d" }}>
          • {item}
        </div>
      ))}
      {lastGatewayError && (
        <div style={{ fontSize: "11px", color: "#f87171", marginTop: "4px" }}>
          Retorno do Gateway: <strong>{lastGatewayError}</strong>
        </div>
      )}
    </div>
  );
};

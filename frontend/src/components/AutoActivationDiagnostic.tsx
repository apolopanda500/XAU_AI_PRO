import React from "react";

interface AutoMissingCheckProps {
  symbol: string;
  timeframe: string;
  broker: string;
  market: string;
  lotOrRiskSet: boolean;
  modelReady: boolean;
  lastGatewayError?: string;
}

export const AutoActivationDiagnostic: React.FC<AutoMissingCheckProps> = ({
  symbol,
  timeframe,
  broker,
  market,
  lotOrRiskSet,
  modelReady,
  lastGatewayError,
}) => {
  const pendencias: string[] = [];
  if (!broker) pendencias.push("Selecione a Corretora (ex.: MT5)");
  if (!market) pendencias.push("Selecione o Mercado");
  if (!symbol) pendencias.push("Selecione o Ativo no grafico");
  if (!timeframe) pendencias.push("Selecione o Timeframe");
  if (!lotOrRiskSet) pendencias.push("Defina o Lote ou os Limites de Risco");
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
        CHECKLIST PARA LIGAR O AUTOMATICO (AUTO):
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

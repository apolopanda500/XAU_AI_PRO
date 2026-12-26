import React from "react";
import { APP_VERSION } from "../version";
import { DEVELOPER_PROFILE } from "../config/developerProfile";

interface DeveloperAndBrandCardProps {
  repositoryUrl?: string;
}

export const DeveloperAndBrandCard: React.FC<DeveloperAndBrandCardProps> = ({
  repositoryUrl = DEVELOPER_PROFILE.channels.find((c) => c.id === "repo_app")?.href ?? "https://github.com/apolopanda500/XAU_AI_PRO",
}) => {
  const seals = [
    { label: "LOCAL-FIRST", color: "#10b981", desc: "Execucao local sem intermediarios" },
    { label: "FAIL-CLOSED", color: "#f59e0b", desc: "Bloqueio automatico sem token ou risco" },
    { label: "ZERO-CUSTODIA", color: "#38bdf8", desc: "Capital 100% na sua corretora" },
    { label: "MULTI-ATIVO", color: "#a855f7", desc: "Agnostico a pares, metais e indices" },
    { label: "EA+COPILOT+IA", color: "#22d3ee", desc: "Integracao do modulo Copilot 3D no ecossistema" },
  ];

  return (
    <div
      className="panel-box"
      style={{
        background: "linear-gradient(145deg, #0b1120 0%, #050810 100%)",
        border: "1px solid rgba(245, 158, 11, 0.35)",
        marginBottom: "10px",
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: "12px", marginBottom: "12px", flexWrap: "wrap" }}>
        <svg width="44" height="44" viewBox="0 0 64 64" fill="none" aria-hidden="true" style={{ flexShrink: 0 }}>
          <rect x="2" y="2" width="60" height="60" rx="14" fill="#070b14" stroke="#f59e0b" strokeWidth="2.5" />
          <polyline points="14,42 26,31 35,36 50,20" stroke="#10b981" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" />
          <circle cx="50" cy="20" r="3.5" fill="#10b981" />
          <text x="32" y="54" textAnchor="middle" fill="#f59e0b" fontSize="11" fontWeight="900" fontFamily="sans-serif" letterSpacing="1.5">
            XAU
          </text>
        </svg>

        <div style={{ minWidth: 0, flex: 1 }}>
          <div style={{ display: "flex", alignItems: "center", gap: "6px", flexWrap: "wrap" }}>
            <strong style={{ fontSize: "14px", color: "#f8fafc" }}>XAU AI PRO · Edicao Institucional</strong>
            <span className="badge" style={{ background: "rgba(245, 158, 11, 0.16)", color: "#f59e0b", border: "1px solid rgba(245, 158, 11, 0.4)" }}>
              v{APP_VERSION}
            </span>
          </div>
          <div style={{ fontSize: "12px", color: "#cbd5e1", marginTop: "2px" }}>
            Desenvolvido por: <strong style={{ color: "#f59e0b" }}>{DEVELOPER_PROFILE.fullName}</strong> ({DEVELOPER_PROFILE.username})
          </div>
          <div style={{ fontSize: "11px", color: "#94a3b8" }}>{DEVELOPER_PROFILE.role}</div>
          <div style={{ fontSize: "11px", color: "#94a3b8", marginTop: "2px" }}>
            Contato: <a href={`mailto:${DEVELOPER_PROFILE.email}`} style={{ color: "#38bdf8", textDecoration: "none" }}>{DEVELOPER_PROFILE.email}</a> · <a href={DEVELOPER_PROFILE.channels.find((c) => c.id === "phone")?.href ?? "tel:+5521983158911"} style={{ color: "#38bdf8", textDecoration: "none" }}>{DEVELOPER_PROFILE.phoneFormatted}</a>
          </div>
        </div>
      </div>

      <div className="kpi-grid" style={{ marginBottom: "10px" }}>
        {seals.map((s) => (
          <div key={s.label} style={{ padding: "8px 10px", borderRadius: "8px", background: "#070b14", border: `1px solid ${s.color}44` }}>
            <div style={{ fontSize: "10.5px", fontWeight: 800, color: s.color, letterSpacing: "0.04em" }}>✓ {s.label}</div>
            <div style={{ fontSize: "11px", color: "#94a3b8", marginTop: "2px" }}>{s.desc}</div>
          </div>
        ))}
      </div>

      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "8px", paddingTop: "8px", borderTop: "1px solid rgba(148, 163, 184, 0.12)", fontSize: "11px", color: "#94a3b8" }}>
        <span>{DEVELOPER_PROFILE.copyright}</span>
        <a href={repositoryUrl} target="_blank" rel="noopener noreferrer" style={{ color: "#38bdf8", fontWeight: 700, textDecoration: "none" }}>
          Repositorio & Releases Oficiais ↗
        </a>
      </div>
    </div>
  );
};

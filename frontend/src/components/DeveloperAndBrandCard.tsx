/**
 * Cartao institucional de autoria e selos de engenharia do XAU AI PRO.
 *
 * Consome DEVELOPER_PROFILE como fonte unica (sem repetir contatos ou URLs) e
 * usa SVG vetorial inline, que permanece nitido em qualquer densidade de tela.
 * Nenhuma marca de terceiros e exibida: os icones sao genericos.
 */
import type { ReactNode } from 'react';
import { DEVELOPER_PROFILE } from '../config/developerProfile';
import { APP_VERSION } from '../version';

interface Selo {
  label: string;
  cor: string;
  desc: string;
}

const SELOS: Selo[] = [
  { label: 'LOCAL-FIRST', cor: '#10b981', desc: 'Execução < 5 ms sem intermediários' },
  { label: 'FAIL-CLOSED', cor: '#f59e0b', desc: 'Bloqueio automático sem token ou risco' },
  { label: 'ZERO-CUSTÓDIA', cor: '#38bdf8', desc: 'Capital 100% na sua corretora' },
  { label: 'MULTI-ATIVO', cor: '#a855f7', desc: 'Agnóstico a pares, metais e índices' },
];

/** Icones vetoriais genericos por canal (sem marcas de terceiros). */
function IconeCanal({ id }: { id: string }): ReactNode {
  const comum = {
    width: 16,
    height: 16,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.8,
    strokeLinecap: 'round' as const,
    strokeLinejoin: 'round' as const,
    'aria-hidden': true,
  };
  switch (id) {
    case 'github_profile':
      return (
        <svg {...comum}>
          <circle cx="12" cy="8" r="4" />
          <path d="M4 21a8 8 0 0 1 16 0" />
        </svg>
      );
    case 'repo_app':
      return (
        <svg {...comum}>
          <path d="M4 5a2 2 0 0 1 2-2h12v18H6a2 2 0 0 1-2-2z" />
          <path d="M8 7h6M8 11h6" />
        </svg>
      );
    case 'releases':
      return (
        <svg {...comum}>
          <path d="M12 3v11" />
          <path d="m7 10 5 5 5-5" />
          <path d="M4 20h16" />
        </svg>
      );
    case 'portal':
      return (
        <svg {...comum}>
          <circle cx="12" cy="12" r="9" />
          <path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18" />
        </svg>
      );
    case 'email':
      return (
        <svg {...comum}>
          <rect x="3" y="5" width="18" height="14" rx="2" />
          <path d="m4 7 8 6 8-6" />
        </svg>
      );
    case 'phone':
      return (
        <svg {...comum}>
          <path d="M5 4h3l2 5-2 1a12 12 0 0 0 6 6l1-2 5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z" />
        </svg>
      );
    default:
      return (
        <svg {...comum}>
          <circle cx="12" cy="12" r="8" />
        </svg>
      );
  }
}

export function DeveloperAndBrandCard() {
  const perfil = DEVELOPER_PROFILE;

  return (
    <section className="dev-brand-card" aria-labelledby="dev-brand-titulo">
      <div className="dev-brand-head">
        <svg
          className="dev-brand-emblem"
          width="44"
          height="44"
          viewBox="0 0 64 64"
          fill="none"
          aria-hidden="true"
        >
          <rect x="2" y="2" width="60" height="60" rx="14" fill="#070b14" stroke="#f59e0b" strokeWidth="2.5" />
          <polyline
            points="14,42 26,31 35,36 50,20"
            stroke="#10b981"
            strokeWidth="3.5"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          <circle cx="50" cy="20" r="3.5" fill="#10b981" />
          <text
            x="32"
            y="54"
            textAnchor="middle"
            fill="#f59e0b"
            fontSize="11"
            fontWeight="900"
            fontFamily="sans-serif"
            letterSpacing="1.5"
          >
            XAU
          </text>
        </svg>

        <div className="dev-brand-ident">
          <div className="dev-brand-title-row">
            <h2 id="dev-brand-titulo">XAU AI PRO · Edição Institucional</h2>
            <span className="dev-brand-versao">v{APP_VERSION}</span>
          </div>
          <p className="dev-brand-role">{perfil.role}</p>
          <p className="dev-brand-author">
            <strong>{perfil.fullName}</strong> <span>@{perfil.username}</span>
          </p>
          <p className="dev-brand-meta">
            {perfil.location} · {perfil.email} · {perfil.phoneFormatted}
          </p>
        </div>
      </div>

      <div className="dev-brand-seals" role="list" aria-label="Selos de engenharia">
        {SELOS.map((selo) => (
          <div
            key={selo.label}
            className="dev-brand-seal"
            role="listitem"
            style={{ borderColor: `${selo.cor}55` }}
          >
            <span className="dev-brand-seal-label" style={{ color: selo.cor }}>
              ✓ {selo.label}
            </span>
            <span className="dev-brand-seal-desc">{selo.desc}</span>
          </div>
        ))}
      </div>

      <div className="dev-brand-channels" aria-label="Canais oficiais">
        {perfil.channels.map((canal) => {
          const externo = canal.href.startsWith('http');
          return (
            <a
              key={canal.id}
              className="dev-brand-channel"
              href={canal.href}
              {...(externo ? { target: '_blank', rel: 'noopener noreferrer' } : {})}
            >
              <span className="dev-brand-channel-icon" aria-hidden="true">
                <IconeCanal id={canal.id} />
              </span>
              <span className="dev-brand-channel-text">
                <span className="dev-brand-channel-label">{canal.label}</span>
                <strong className="dev-brand-channel-value">{canal.value}</strong>
              </span>
            </a>
          );
        })}
      </div>

      <div className="dev-brand-footer">
        <span>Arquitetura Híbrida: MQL5 + Rust + Python IA + Tauri v2</span>
        <span>{perfil.copyright}</span>
      </div>
    </section>
  );
}

export default DeveloperAndBrandCard;

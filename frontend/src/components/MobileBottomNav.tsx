import React from 'react';
import { useAppStore, type TabType } from '../hooks/useAppStore';
import { isMobileRuntime } from '../lib/api';

type Item = { id: TabType; label: string; icon: string };

/*
  MEDIDO 25/11/2026 no emulator-5554 (720px): o sidebar some em <=768px e a
  bottom-nav tinha so 5 itens, sem `settings`. Isso deixava
  Configurações -> Conexões & Corretoras (onde o dono vincula a conta MT5)
  ALCANZAVEL SOMENTE no desktop/celular largo. O comentario do CSS dizia que
  a barra inferior cobria todas as abas — mentira medida. `settings` entra
  aqui para o APK entrar direto no app e ainda permitir vincular a conta.
*/
export const MOBILE_NAV_ITEMS: Item[] = [
  { id: 'robot', label: 'Operar', icon: '📈' },
  { id: 'portfolio', label: 'Carteira', icon: '💼' },
  { id: 'history', label: 'Histórico', icon: '🕘' },
  { id: 'calendar', label: 'Calendário', icon: '📅' },
  { id: 'system', label: 'Sistema', icon: '⚙️' },
  { id: 'settings', label: 'Config', icon: '🔧' },
];

/*
  `1fr` tem min-width:auto. Com 6 itens em 720px o sexto botão transbordava
  para fora da viewport e o uiautomator media bounds [0,0][0,0] — MEDIDO
  25/11/2026 no emulator-5554. minmax(0,1fr) deixa as colunas encolherem e
  o `Config` continua tocável. Exportado para o teste exercitar a MESMA
  constante usada pelo componente, nao uma copia da string.
*/
export const MOBILE_NAV_GRID = `repeat(${MOBILE_NAV_ITEMS.length}, minmax(0, 1fr))`;

export const MobileBottomNav: React.FC = () => {
  const mobile = isMobileRuntime();
  const active = useAppStore((s) => (s.activeTab === 'dashboard' ? 'portfolio' : s.activeTab));
  const setActive = useAppStore((s) => s.setActiveTab);

  if (!mobile) return null;

  return (
    <nav
      aria-label="Navegação inferior móvel"
      style={{
        position: 'fixed',
        left: 0,
        right: 0,
        bottom: 0,
        width: '100%',
        boxSizing: 'border-box',
        zIndex: 60,
        display: 'grid',
        gridTemplateColumns: MOBILE_NAV_GRID,
        alignItems: 'stretch',
        gap: 4,
        height: 'calc(64px + env(safe-area-inset-bottom, 0px))',
        padding: '6px 6px calc(6px + env(safe-area-inset-bottom, 0px))',
        margin: 0,
        background: 'rgba(7, 11, 20, 0.96)',
        borderTop: '1px solid rgba(148, 163, 184, 0.2)',
        backdropFilter: 'blur(10px)',
      }}
      className="mobile-bottom-nav"
    >
      {MOBILE_NAV_ITEMS.map((item) => {
        const isActive = active === item.id;
        return (
          <button
            key={item.id}
            type="button"
            onClick={() => setActive(item.id)}
            aria-current={isActive ? 'page' : undefined}
            style={{
              border: 'none',
              borderRadius: 10,
              margin: 0,
              padding: '6px 2px',
              width: '100%',
              minWidth: 0,
              height: '100%',
              minHeight: 0,
              boxSizing: 'border-box',
              overflow: 'hidden',
              background: isActive ? 'rgba(245, 158, 11, 0.16)' : 'transparent',
              color: isActive ? '#fbbf24' : '#cbd5e1',
              display: 'flex',
              flexDirection: 'column',
              alignItems: 'center',
              justifyContent: 'center',
              gap: 2,
              fontSize: 10,
              fontWeight: 700,
              lineHeight: 1.1,
            }}
          >
            <span aria-hidden="true" className="mobile-bottom-nav-icon" style={{ fontSize: 17, lineHeight: 1 }}>
              {item.icon}
            </span>
            <span
              className="mobile-bottom-nav-label"
              style={{
                display: 'block',
                maxWidth: '100%',
                minWidth: 0,
                whiteSpace: 'nowrap',
                overflow: 'hidden',
                textOverflow: 'ellipsis',
                fontSize: 10,
                lineHeight: 1.1,
                letterSpacing: '-0.2px',
              }}
            >
              {item.label}
            </span>
          </button>
        );
      })}
    </nav>
  );
};

export default MobileBottomNav;

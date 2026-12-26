import React from "react";

export interface SubPageOption {
  id: string;
  label: string;
}

interface MobileSubNavPillsProps {
  options: SubPageOption[];
  activeId: string;
  onSelect: (id: string) => void;
}

export const MobileSubNavPills: React.FC<MobileSubNavPillsProps> = ({ options, activeId, onSelect }) => {
  if (!options.length) return null;
  return (
    <nav
      aria-label="Sub-páginas"
      className="mobile-subnav-bar"
      style={{
        display: "flex",
        alignItems: "center",
        gap: "6px",
        overflowX: "auto",
        WebkitOverflowScrolling: "touch",
        scrollbarWidth: "none",
        padding: "6px 8px",
        background: "#070b14",
        borderBottom: "1px solid rgba(148, 163, 184, 0.16)",
        position: "sticky",
        top: "42px",
        zIndex: 850,
        width: "100%",
        maxWidth: "100vw",
        boxSizing: "border-box",
      }}
    >
      {options.map((opt) => {
        const isActive = opt.id === activeId;
        return (
          <button
            key={opt.id}
            type="button"
            onClick={() => onSelect(opt.id)}
            style={{
              flexShrink: 0,
              whiteSpace: "nowrap",
              height: "28px",
              minHeight: "28px",
              maxHeight: "28px",
              padding: "0 10px",
              borderRadius: "999px",
              fontSize: "11px",
              fontWeight: isActive ? 800 : 600,
              background: isActive ? "rgba(245, 158, 11, 0.2)" : "rgba(15, 23, 42, 0.9)",
              border: `1px solid ${isActive ? "#f59e0b" : "rgba(148, 163, 184, 0.22)"}`,
              color: isActive ? "#f59e0b" : "#cbd5e1",
            }}
          >
            {opt.label}
          </button>
        );
      })}
    </nav>
  );
};

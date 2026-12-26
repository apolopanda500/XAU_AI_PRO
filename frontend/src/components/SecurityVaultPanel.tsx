import React, { useState } from "react";

async function deriveAesKey(password: string, salt: Uint8Array): Promise<CryptoKey> {
  const enc = new TextEncoder();
  const keyMaterial = await window.crypto.subtle.importKey("raw", enc.encode(password), "PBKDF2", false, ["deriveKey"]);
  return window.crypto.subtle.deriveKey(
    { name: "PBKDF2", salt: salt as BufferSource, iterations: 210000, hash: "SHA-256" },
    keyMaterial,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"],
  );
}

export const SecurityVaultPanel: React.FC = () => {
  const [vaultPassword, setVaultPassword] = useState("");
  const [statusMsg, setStatusMsg] = useState<string>("");

  const handleExportEncryptedBackup = async () => {
    if (vaultPassword.length < 10) {
      setStatusMsg("Use uma senha mestre de pelo menos 10 caracteres para proteger o cofre.");
      return;
    }
    try {
      const salt = window.crypto.getRandomValues(new Uint8Array(16));
      const iv = window.crypto.getRandomValues(new Uint8Array(12));
      const key = await deriveAesKey(vaultPassword, salt);
      const snapshot: Record<string, string> = {};
      for (let i = 0; i < window.localStorage.length; i++) {
        const k = window.localStorage.key(i);
        if (k && !k.toLowerCase().includes("token")) {
          snapshot[k] = window.localStorage.getItem(k) || "";
        }
      }
      const plainBytes = new TextEncoder().encode(JSON.stringify({ exported_at: new Date().toISOString(), preferences: snapshot }));
      const cipherBuf = await window.crypto.subtle.encrypt({ name: "AES-GCM", iv: iv as BufferSource }, key, plainBytes);
      const bundle = {
        format: "XAU_VAULT_AES256_GCM",
        iterations: 210000,
        salt_b64: btoa(String.fromCharCode(...salt)),
        iv_b64: btoa(String.fromCharCode(...iv)),
        cipher_b64: btoa(String.fromCharCode(...new Uint8Array(cipherBuf))),
      };
      const blob = new Blob([JSON.stringify(bundle, null, 2)], { type: "application/json" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `xau_ai_pro_backup_${Date.now()}.xauvault`;
      a.click();
      URL.revokeObjectURL(url);
      setStatusMsg("Backup criptografado AES-256/GCM gerado com sucesso (tokens excluídos por segurança).");
    } catch {
      setStatusMsg("Falha ao criptografar backup local.");
    }
  };

  return (
    <div className="panel-box" style={{ marginBottom: "10px" }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "6px" }}>
        <strong className="card-title" style={{ margin: 0 }}>COFRE ZERO-KNOWLEDGE (AES-256/GCM · PBKDF2)</strong>
        <span className="badge" style={{ color: "#10b981", border: "1px solid #10b981" }}>210k ITERAÇÕES</span>
      </div>
      <p style={{ fontSize: "11px", color: "#94a3b8", marginBottom: "8px" }}>
        Exporte suas preferências e layouts em arquivo criptografado localmente sem enviar dados para servidores externos.
      </p>
      <div style={{ display: "flex", gap: "6px", flexWrap: "wrap" }}>
        <input type="password" value={vaultPassword} onChange={(e) => setVaultPassword(e.target.value)} placeholder="Senha mestre do cofre (mín. 10 chars)..." style={{ flex: 1, minWidth: "180px" }} />
        <button type="button" onClick={() => void handleExportEncryptedBackup()} style={{ borderColor: "#f59e0b", color: "#f59e0b" }}>Exportar Cofre</button>
      </div>
      {statusMsg && <div style={{ fontSize: "11px", color: "#38bdf8", marginTop: "6px" }}>{statusMsg}</div>}
    </div>
  );
};

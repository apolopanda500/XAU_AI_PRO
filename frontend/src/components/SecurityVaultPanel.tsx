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
    const snapshot: Record<string, string> = {};
    for (let i = 0; i < window.localStorage.length; i++) {
      const k = window.localStorage.key(i);
      if (k && !k.toLowerCase().includes("token")) {
        snapshot[k] = window.localStorage.getItem(k) || "";
      }
    }
    const payload = { exported_at: new Date().toISOString(), preferences: snapshot };

    // Senha e OPCIONAL: sem senha o usuario so exporta suas preferencias
    // localmente; com 10+ caracteres o arquivo sai criptografado AES-256/GCM.
    // Nunca ha trava de senha para usar o app.
    try {
      let body: string;
      let extensao: string;
      let mime: string;
      if (vaultPassword.length >= 10) {
        const salt = window.crypto.getRandomValues(new Uint8Array(16));
        const iv = window.crypto.getRandomValues(new Uint8Array(12));
        const key = await deriveAesKey(vaultPassword, salt);
        const plainBytes = new TextEncoder().encode(JSON.stringify(payload));
        const cipherBuf = await window.crypto.subtle.encrypt({ name: "AES-GCM", iv: iv as BufferSource }, key, plainBytes);
        body = JSON.stringify({
          format: "XAU_VAULT_AES256_GCM",
          iterations: 210000,
          salt_b64: btoa(String.fromCharCode(...salt)),
          iv_b64: btoa(String.fromCharCode(...iv)),
          cipher_b64: btoa(String.fromCharCode(...new Uint8Array(cipherBuf))),
        }, null, 2);
        extensao = "xauvault";
        mime = "application/json";
      } else {
        body = JSON.stringify(payload, null, 2);
        extensao = "json";
        mime = "application/json";
      }
      const blob = new Blob([body], { type: mime });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `xau_ai_pro_backup_${Date.now()}.${extensao}`;
      a.click();
      URL.revokeObjectURL(url);
      setStatusMsg(
        vaultPassword.length >= 10
          ? "Backup criptografado AES-256/GCM gerado (tokens excluídos)."
          : "Backup de preferências gerado sem senha (tokens excluídos). Para criptografar, digite uma senha de 10+ caracteres.",
      );
    } catch {
      setStatusMsg("Falha ao gerar o backup local.");
    }
  };

  return (
    <div className="panel-box" style={{ marginBottom: "10px" }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "6px", gap: "8px", flexWrap: "wrap" }}>
        <strong className="card-title" style={{ margin: 0 }}>COFRE LOCAL · BACKUP DE PREFERÊNCIAS</strong>
        <span className="badge" style={{ color: "#10b981", border: "1px solid #10b981" }}>OPCIONAL</span>
      </div>
      <p style={{ fontSize: "11px", color: "#94a3b8", marginBottom: "8px" }}>
        Exporte preferências e layouts sem enviar dados a servidores. Nenhuma senha é exigida para usar o app; a senha abaixo é opcional e só criptografa o arquivo exportado (AES-256/GCM, 210k iterações).
      </p>
      <div style={{ display: "flex", gap: "6px", flexWrap: "wrap" }}>
        <input type="password" value={vaultPassword} onChange={(e) => setVaultPassword(e.target.value)} placeholder="Senha opcional (mín. 10 chars para criptografar)..." style={{ flex: 1, minWidth: "180px" }} />
        <button type="button" onClick={() => void handleExportEncryptedBackup()} style={{ borderColor: "#f59e0b", color: "#f59e0b" }}>Exportar Backup</button>
      </div>
      {statusMsg && <div style={{ fontSize: "11px", color: "#38bdf8", marginTop: "6px" }}>{statusMsg}</div>}
    </div>
  );
};

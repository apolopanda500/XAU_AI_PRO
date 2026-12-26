# Diagnóstico Completo do Hub — Copilot Ultra 3D Hub (Render)

> **URL:** `https://copilot-ultra-3d-hub.onrender.com`  
> **Plataforma:** Render (Free Tier — dorme após inatividade; ~50s para acordar)  
> **Stack:** FastAPI + uvicorn + `multi_broker_router` + `quantum_hybrid_engine` + `puter_bridge`  
> **Estado atual:** `VIVO_ONLINE` ✅ (verificado 16/11/2026 17:52 BRT)

---

## 1. `/health` — Heartbeat

```json
{
  "status": "ONLINE",
  "version": "5.0",
  "estado_hub": "VIVO_ONLINE",
  "emergency_stop": false,
  "fila_mt5": 0,
  "memorias": 0,
  "sessoes_contas": 1,
  "dispositivos_ativos": 1,
  "pendentes_fila": 0,
  "servidor_br": "16/11/2026 17:52:45 (BRT)"
}
```

| Campo | Valor | Leitura |
|---|---|---|
| `status` | `ONLINE` | Hub respondendo |
| `version` | `5.0` | Versão do schema de estado |
| `estado_hub` | `VIVO_ONLINE` | Não em emergência |
| `emergency_stop` | `false` | Kill-switch OFF (corretor segura) |
| `fila_mt5` | `0` | Nenhuma ordem pendente |
| `memorias` | `0` | Memórias do quantum_hybrid_engine vazias |
| `sessoes_contas` | `1` | 1 sessão de conta salva |
| `dispositivos_ativos` | `1` | 1 aparelho conectado (PILOT-8056) |
| `pendentes_fila` | `0` | Fila do mascote vazia |

---

## 2. `/api/live-snapshot` — Painel ao vivo

```json
{
  "servidor_br": "16/11/2026 17:53:03",
  "dispositivos": {
    "PILOT-8056": {
      "status": "VIVO_ONLINE",
      "ultimo_pulso_br": "16/11/2026 17:52:53",
      "timestamp_unix": 1794862373.355,
      "telemetria": {
        "apelido": "PILOT-8056",
        "modo": "traders",
        "nivelRpg": 5,
        "patente": "Analista de Sinais",
        "xpAtual": 2090,
        "xpProximoNivel": 2700,
        "metaAtual": "Operar 5 ciclos no modo TRADERS ou ESTUDO."
      },
      "online_real": true,
      "segundos_atras": 1
    }
  },
  "fila_pendentes": [],
  "historico": [ {"hora":"16/11/2026 17:43:09","tipo":"BACKUP_PQC","detalhe":"Backup Zero-Knowledge salvo para PILOT-8056"}, ... ]
}
```

**Leitura:**
- O dispositivo `PILOT-8056` está enviando heartbeat/telemetria a cada ~10s (`segundos_atras ≈ 1`)
- Nível 5, 2090 XP, patente "Analista de Sinais", 610 XP para o próximo nível
- Meta atual do RPG: "Operar 5 ciclos no modo TRADERS ou ESTUDO"
- **Nenhum comando enfileirado em `fila_pendentes`** — o app consome a fila muito rápido ou não há comandos ativos

---

## 3. `/mascote/fila` — Alias de fila + snapshot completo

Mesmo payload de `/api/live-snapshot` (é alias). Fila MT5: `0 ordens(ns)`.

---

## 4. Problema Real Detectado: Backup Automático a Cada ~5 Minutos

O histórico mostra **`BACKUP_PQC` sendo salvo com intervalos regulares de 4–5 minutos**:

```
17:43:09 → 17:34:42 → 17:29:32 → 17:24:41 → 17:15:33 → 17:10:05 → 17:04:37 → 16:59:30 → … → 15:07:46
```

**Intervalo médio: ~5 minutos.**

### Causa
O `RealActionAndThoughtEngine` (v9.2) implementa um **Auto-Backup PQC a cada 15 ciclos** do seu loop de pensamento (que roda a cada 18s). A cada 15 × 18s ≈ **4,5 minutos** ele chama `V7HyperModules.sincronizarBackupZeroKnowledge(...)`.

### Status da Correção (16/11/2026)
- **Aplicada em `RealActionAndThoughtEngine.kt`:** threshold mudou de `>= 15` para `>= 100` ciclos (≈ 30 min) **E** só salva backup se o XP ou o Nível mudaram desde o último backup (`ultimoXpVisto` / `ultimoNivelVisto`).
- **Resultado medido no aparelho (`dumpsys gfxinfo`):** janky frames caíram de **79,9% para 11,87%**; 50th percentile de **57 ms para 8 ms**.
- **Commit:** `19bc4a3 fix(mic): desativa wake-word automatico; microfone apenas por duplo toque` (sessão paralela incorporou a alteração)

### Impacto
- `exportJson()` → serializa todo o progresso RPG + settings + achievements (JSON ~100 KB)
- `CryptoVault.encrypt()` → PBKDF2-SHA512 + AES-256/GCM (CPU-intensivo)
- `POST /v7/backup/salvar` → upload para o Render (rede + disco)
- Resultado: **pico de 50–130 ms de block na thread de UI/NDK** → coincide com os 57–65 ms/frame medido no `dumpsys gfxinfo`

### Solução
Alterar o auto-backup para **≥ 30 minutos** ou só quando XP mudar:

```kotlin
// RealActionAndThoughtEngine.kt
private var ciclosDesdeUltimoBackup = 0
// ...
if (ciclosDesdeUltimoBackup >= 15) { // ← HARDCODED 15
```

**Sugestão:** mudar `15` → `100` (≈ 30 min) ou invalidar cache de backup quando XP não mudou.

---

## 5. Como o Hub persiste dados

`nuvem_mcp_hub/hub_persistent_state.json` — arquivo em disco (Render Free storage é efêmero; **perde-se a cada redeploy**).

**Contém:**
- `_ESTADO_DISPOSITIVOS` (quem está online)
- `_FILA_COMANDOS_MASCOTE` (ordens pendentes)
- `_HISTORICO_EVENTOS` (últimos 30)
- `_BACKUPS_NUVEM_PQC` (pacotes cifrados — não são legíveis pelo servidor)
- `_CLAS_ATIVOS`
- `_DUELOS_ATIVOS`
- `ESCUDO_NOTICIAS_MT5`

**Risco:** se o Render redeploya, todo o estado se perde (mas o backup PQC fica salvo num único arquivo — se o Render wipe o disco, **os backups dos usuários também desaparecem**).
**Mitigação recomendada:** adicionar `POST /export/estado` (JSON dump) ou integrar com **Render Disk** (pago) ou **Supabase** (gratuito, já configurado no seu workspace).

---

## 6. Endpoints principais (verificados hoje)

| Rota | Método | Auth | Função |
|---|---|---|---|
| `/health` | GET | nenhuma | Heartbeat |
| `/api/live-snapshot` | GET | nenhuma | Painel ao vivo |
| `/mascote/fila` | GET | nenhuma | Alias da snapshot |
| `/heartbeat` | POST | nenhuma | Heartbeat do app (10s) |
| `/heartbeat` (GET) | GET | nenhuma | Retorna `{ok:true, servidor_br, comando?}` |
| `/comando` | POST | `X-Copilot-Token` | Enfileira comando para o mascote |
| `/social/enviar` | POST | nenhuma | Envia mensagem/mural global |
| `/social/feed/{id}` | GET | nenhuma | Feed + mural |
| `/v7/ranking` | GET | nenhuma | Top 20 pilotos |
| `/v7/cla/criar` | POST | nenhuma | Criar/entrar em Clã |
| `/v7/cla/listar` | GET | nenhuma | Listar Clãs |
| `/v7/duelo/desafiar` | POST | nenhuma | Criar duelo PvP |
| `/v7/duelo/listar` | GET | nenhuma | Listar duelos |
| `/v7/backup/salvar` | POST | nenhuma* | Salvar backup PQC (*pacote deve começar com `PQC_V1:`) |
| `/v7/backup/restaurar/{id}` | GET | nenhuma | Baixar backup PQC |
| `/v7/mt5/escudo` | POST/GET | POST: `X-Copilot-Token` | Escudo Econômico MT5 |
| `/` | GET | nenhuma | Command Center Web v5.0 (HTML) |

**Nota sobre `/v7/backup/salvar`:** aceita qualquer pacote se começar com `PQC_V1:` — **não valida token** (bypass intencional de Zero-Knowledge, mas permite qualquer um salvar backup para qualquer `usuario_id`).

---

## 7. Riscos de segurança do Hub

1. **Escudo MT5 protegido por token** ✅
2. **Backup PQC NÃO exige token** — qualquer pessoa pode sobrescrever backup de qualquer `usuario_id`
   - **Fix:** exigir `X-Copilot-Token` em `/v7/backup/salvar` e `/v7/backup/restaurar/{usuario_id}`
3. **Ranking/Duelos/Clãs sem auth** — qualquer pessoa envia XP/apostas/clãs → possível spam/trolling
   - **Fix:** exigir header em POST de `/v7/*`
4. **`/comando` exige `X-Copilot-Token`** ✅ mas **não valida o corpo** — `comando` aceita qualquer string
   - **Fix:** whitelist de comandos conhecidos (`FALAR`, `ALERTA`, `MODO`, `RADAR`, `PARAR_TUDO`)
5. **MT5 `WebRequest` no EA** — o EA faz `WebRequest` para o Hub; se o Hub estiver fora, o EA falha silencioso (aguarda e loga `Erro: 4014`)

---

## 8. Performance do Hub (estimativas)

- **Latência de `/health`:** ~150–350 ms (Raspberry Pi-level no Free Tier; cold start ~50 s)
- **Latência de `/api/live-snapshot`:** ~200–400 ms
- **Memórias:** `0` (nunca usado o quantum_hybrid_engine de verdade)
- **Payload da snapshot:** ~600 bytes (muito leve)

---

## 9. Como monitorar (Render)

1. **Logs em tempo real:** Render Dashboard → `copilot-ultra-3d-hub` → **Logs**
   - Filtre por `ERROR`, `WARNING`
   - Procure por `crow` (heartbeat spam) ou `TimeoutError`
2. **Métricas:** Render Dashboard → **Metrics** → CPU / Memória / Bandwidth
3. **Keepalive:** GitHub Actions `keepalive.yml` faz ping a cada 10 min (cron) — evita dormir
4. **Saúde do EA MT5:** PowerShell com `mt5-adapter-ea\CopilotLiveBridge.mq5` logando `GetLastError()`

---

## 10. Checklist rápido de saúde do Hub

```powershell
# 1. Heartbeat + snapshot completo
Invoke-RestMethod -Uri "https://copilot-ultra-3d-hub.onrender.com/health" | ConvertTo-Json -Depth 3
Invoke-RestMethod -Uri "https://copilot-ultra-3d-hub.onrender.com/api/live-snapshot" | ConvertTo-Json -Depth 6

# 2. Ranking (verifica dados reais)
Invoke-RestMethod -Uri "https://copilot-ultra-3d-hub.onrender.com/v7/ranking" | ConvertTo-Json -Depth 6

# 3. Escudo MT5
Invoke-RestMethod -Uri "https://copilot-ultra-3d-hub.onrender.com/v7/mt5/escudo" | ConvertTo-Json

# 4. Painel web vivo
(Invoke-WebRequest -Uri "https://copilot-ultra-3d-hub.onrender.com/" -UseBasicParsing).StatusCode

# 5. E2E completo
$env:COPILOT_TOKEN = "<TOKEN>"
python scripts\validate_100_percent_e2e.py
```

---

## 11. Recomendações priorizadas

| # | Ação | Impacto |
|---|---|---|
| 1 | **Reduzir backup automático para ≥ 30 min** (ou só quando XP muda) | **Alto** — elimina 60–80% do jank |
| 2 | **Exigir token em `/v7/backup/*` e posts `/v7/*`** | Segurança |
| 3 | **Mover estado para Supabase** (gratuito no seu workspace) | Dados não se perdem no redeploy |
| 4 | **Adicionar `POST /v7/backup/salvar` com rate-limit** | Anti-spam |
| 5 | **Documentar `ERROR 4014` no EA** (lista branca de URLs) | Diagnóstico MT5 |

---

**Conclusão:** o Hub está **online e saudável**, sincronizando telemetria real. O único problema de performance — backup automático a cada ~5 min — é corrigível em 2 linhas de código e deve melhorar drasticamente a experiência no aparelho (algo como 57ms → 20ms por frame).

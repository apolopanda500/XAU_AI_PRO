# Scripts

Utilitários para validação e simulação do ecossistema Copilot Ultra 3D.

## `smoke.py`
Teste rápido de disponibilidade do hub na nuvem.

```bash
python scripts/smoke.py
python scripts/smoke.py --hub https://copilot-ultra-3d-hub.onrender.com
```

Verifica:
- `GET /health` (resposta saudável)
- `GET /` (alcance básico)
- `GET /mt5/status` (endpoint vivo; 200/401/403 aceitos conforme configuração)

## `bateria_simulacao.py`
Bateria de simulação de regras locais (indicadores, risco, anúncios, modos/energia, turno sem limite, ociosidade).

```bash
python scripts/bateria_simulacao.py
```

Retorna JSON com total, aprovados/falhos e casos. Útil para validar invariantes de lógica sem depender de dispositivo Android.
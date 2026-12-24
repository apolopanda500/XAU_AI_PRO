# Auditoria 10/10 completa - XAU AI PRO (24/12/2026)

Fechamento da auditoria das camadas restantes sobre o estado do worktree em
`apolopanda500/XAU_AI_PRO` (branch `main`, HEAD `9e075533`). Nenhum commit,
push ou rebuild foi executado; todas as alteracoes desta rodada continuam no
worktree. O `.ex5` de producao, os `.pkl`/`.meta.json`, `Data/*.csv`, `.env`,
tokens e parametros de risco nao foram alterados. `MQL5/Experts/XAU_AI_PRO/`
nao recebeu edicao.

## Resultado medido

| Camada | Comando | Resultado | Exit |
|---|---|---|---|
| Frontend (tipos) | `npx tsc --noEmit` | 0 erros | 0 |
| Frontend (testes) | `npx vitest run` | 101 arquivos / 1112 testes passaram | 0 |
| Rust Core | `cargo test --locked` (em `core/`) | 38 passed, 0 failed | 0 |
| Rust Tauri | `cargo check --locked` (em `frontend/src-tauri/`) | compilou sem erro | 0 |
| Python | `python -m pytest -q tests` | 1693 passed, 6 skipped, 6 failed | 1 |
| Auditoria MQL5 | `python Tools/audit_project.py "MQL5\\Experts\\XAU_AI_PRO"` | `ERROS=0 AVISOS=0 INFO=8`, `NOTA=10.0/10` | 0 |
| Auditoria MQL5 selftest | `python Tools/audit_project.py --selftest` | 10/10 OK | 0 |
| Higiene do diff | `git diff --check` | sem erro de whitespace | 0 |

O worktree tem 77 arquivos rastreados modificados (inclusive alteracoes
anteriores preservadas, como os PNGs de launcher Android e os Blocos 0-4).

## Correcoes desta rodada

### 1. C003 da auditoria MQL5 (falso positivo do snapshot congelado)

`Tools/audit_project.py::audit_binary` comparava o mtime de todo `.ex5` contra
o `.mq5` irmao, inclusive dentro de `Release/`. O checkout do git reescreve o
mtime de todos os arquivos no mesmo instante; a diferenca de 3 ms entre o
`.ex5` de `Release/v1.2.0/EA` e o `.mq5` irmao nao prova binario velho.

- `Release/` passou a ser tratado como snapshot congelado (`C005`, INFO),
  mesma regra de `backend/ea_map.py`, e nao como codigo vivo.
- O `.ex5` de producao da raiz continua auditado (`C004 ok`, mais recente que
  o fonte). A prova negativa foi mantida: o selftest segue ok e a auditoria
  passou de `1 ERRO / 9.0` para `0 ERRO / 10.0`.

### 2. Porta padrao unificada em 9027

Residual fora de backend/app/scripts/MCP ainda usava `9001` por omissao (porta
do `terminal64`/MCP embutido do MT5, o que causava o app bater no servidor
errado quando `XAU_GATEWAY_PORT` nao estava definido):

- `frontend/src/lib/portas.ts`: `PORTA_PADRAO = 9027` (e comentarios de default).
- `frontend/src/lib/api.ts`: comentario do fallback atualizado para 9027.
- `frontend/src-tauri/src/main.rs`: `porta_gateway()` usa `unwrap_or(9027)`.
- `core/src/bridge/mod.rs`: `default_gateway_url()` usa `unwrap_or(9027)`.
- `backend/server-desktop.cjs`: `GATEWAY_URL` padrao `http://127.0.0.1:9027`.
- Comentarios de porta em `app/mt5_gateway.py` e `app/core.py` atualizados.
- Testes atualizados para o novo padrao (`api.test.ts`, `auth.test.ts`,
  `portas.test.ts`, `RobotTabs.test.tsx`), mantendo casos explicitos de 9001
  como porta legada/nao-gateway (token nao e injetado na 9001). Nenhum teste
  foi enfraquecido.

### 3. Diffs dos Blocos 0-4 preservados

As correcoes ja revisadas nesta serie continuam no worktree (governanca de
modelo com SHA-256, Bearer fail-closed no FastAPI, `allow_zero_sl=False` com
guarda em `mt5_robot`/`RobotTab`, migracao de endpoint legado 9001 para a porta
corrente, versao dinamica em settings, zoom/menu do strategy tester, ATR% em
`robot_vision`, entre outras). Nao foram feitos commits nesta rodada.

## Falhas Python diagnosticadas (ambiente, nao regressao de codigo)

### 5 falhas em `tests/test_ai_inference.py`

Sao os testes que dependem de carregar artefatos `.pkl` publicaveis:

- `test_periodo_sem_modelo_do_ativo_e_coberto_pela_classe`
- `TestNenhumAtivoPresumido::test_simbolo_e_preservado_ao_carregar`
- `TestQuoteDaCorretora::test_usdt_carrega_modelo_usd`
- `TestGrafiaDoGatewayNaoCegaAInferencia::test_inferencia_publica_com_as_chaves_do_gateway`
- `TestGrafiaDoGatewayNaoCegaAInferencia::test_h1_do_gateway_tambem_publica`

Causa medida: o runtime `C:\Users\Micro\xau-runtime\venv` tem
`scikit-learn==1.10.0`, enquanto `requirements-lock.txt` fixa
`scikit-learn==1.9.1` e os artefatos foram gravados com 1.9.0/1.9.1. Os 8
`.pkl` do catalogo (`Python/models`) falham no `joblib.load` com
`TypeError: __cinit__() takes exactly 4 positional arguments (3 given)`
(`sklearn.tree._tree.Tree`). O `conferir()` de integridade retorna `(True, '')`
para os arquivos; a falha e compatibilidade de versao da biblioteca no
runtime, nao caminho nem codigo de inferencia. Nao alterar modelos/dados sem
decisao do dono: corrigir exige instalar `scikit-learn==1.9.1` no runtime ou
retreinar os modelos com a versao atual.

### 1 falha em `tests/test_bundle_gateway_artefato.py`

`test_todo_modulo_do_backend_esta_no_executavel`: o runtime Python nao possui
`PyInstaller` (`ModuleNotFoundError`), falha ambiental pre-existente.

## Estado de runtime observado

- `9027`: `mt5-gateway` ouvindo (health responde 401 sem token, esperado).
  Apos a sessao de pytest, o watchdog restaurou o gateway.
- `9001`: `terminal64` (MCP embutido do MT5) - separado do gateway.
- `9002`/`9003`: `xau-ai-pro-core`; `9333`: `msedgewebview2`.
- Emulador Android `XAU_PRO_34` segue sem autorizacao para reinicio; sem APK
  recompilado. Build MSI via WiX permanece com falha ambiental ja registrada.

## Pendencias para autorizacao explicita

1. Instalar `scikit-learn==1.9.1` no runtime (ou autorizar retreino) para
   eliminar as 5 falhas de inferencia por artefato.
2. Autorizar instalacao/provisionamento do `PyInstaller` no runtime de build
   para o teste de bundle.
3. Autorizar commit/push das alteracoes do worktree e eventual rebuild do
   executavel/instalador.

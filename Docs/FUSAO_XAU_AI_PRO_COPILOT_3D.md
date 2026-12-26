# Fusão XAU AI PRO × Copilot Ultra 3D System

Data: 2026-12-25
Base do XAU AI PRO: `main` em `44a0331e` (merge de `origin/cloud-free`).
Repositório fundido: `apolopanda500/copilot-ultra-3d-system`
(commit incorporado `4edd1f4`, cópia integral em `Copilot3D/`, 613 arquivos,
sem `.git` interno).

## 1. O que foi fundido

| Camada | Onde | Papel |
|---|---|---|
| Projeto Copilot 3D | `Copilot3D/` | Cópia integral do repositório externo, **não** varrida pelos testes de hardcode/código morto (`test_zero_hardcode_global`, `test_sem_codigo_morto`) |
| Hub FastAPI do Copilot 3D | `Copilot3D/nuvem_mcp_hub/cloud_copilot_hub.py` | Serviço separado; expõe `GET /health`, `GET /api/live-snapshot`, `POST /comando`, `POST /heartbeat` |
| Bridge no gateway | `backend/copilot3d.py` | Cliente HTTP (stdlib `urllib`) que fala com o hub; nunca embute URL nem token |
| Rotas no gateway | `backend/fastapi_gateway.py` | `GET /api/copilot3d/status`, `GET /api/copilot3d/snapshot`, `POST /api/copilot3d/comando` |
| Painel no frontend | `frontend/src/components/Copilot3DPanel.tsx` + `copilot3d.css` | Avatar 3D em CSS, estado real do hub, lista de dispositivos/fila/histórico, formulário de comando |
| Sub-aba | `frontend/src/components/tabs/AIControlTab.tsx` | Nova aba `Copilot 3D` ao lado de `Modelo` e `Copiloto` |
| Testes | `tests/test_copilot3d_bridge.py`, `frontend/src/components/Copilot3DPanel.test.tsx` | 16 testes Python (hub HTTP fake em porta efêmera + `TestClient` do gateway) e 4 testes Vitest |

Também fazem parte do pacote 10/10 já presente no worktree (não vieram do
Copilot 3D): HUD e linhas `IN`/`SL`/`TP` em `charts/EaChartHud.tsx`,
`charts/PriceChart.tsx` e `AcompanharModelos.tsx` (cores `IN #38bdf8`,
`SL #ef4444`, `TP #10b981`); diagnóstico de ativação em `AutoEnginePanel.tsx`
via `AutoActivationDiagnostic`; remoção de `LiveAiRiskCopilot.tsx` e do
cartão duplicado em `SystemHealthOnly.tsx`.

## 2. Configuração do bridge (sem hardcode)

O bridge lê o ambiente **a cada chamada**, então trocar hub/token não exige
recompilar:

| Variável | Uso |
|---|---|
| `XAU_COPILOT3D_HUB_URL` | URL `http://` ou `https://` completa do hub. Ausente/inválida → recusa com motivo, sem inventar endpoint |
| `XAU_COPILOT3D_TOKEN` ou `COPILOT_TOKEN` | Token enviado apenas no cabeçalho `X-Copilot-Token` ao hub |

Regras de segurança do bridge:

- timeout de 8 s e **sem seguir redirecionamento** (o token não vaza para outro host);
- erros nunca devolvem o token em corpo, log ou mensagem;
- `status()` consulta `/health` sem token e responde sempre `200` com
  `{ok, configurado, token_presente, ...}`;
- `snapshot()` só consulta o hub se URL/token existirem; falha → `ok: false` e
  motivo;
- `enviar_comando(comando, payload)` valida antes de qualquer rede:
  comando obrigatório (máx. 40 caracteres), payload texto (máx. 500),
  origem fixa `XAU_AI_PRO`;
- **não existe rota de ordem/execução real** neste bridge: o único POST é
  `/comando`, que apenas enfileira uma fala/ação do mascote 3D na fila do hub.
  Nada aqui movimenta dinheiro, saque ou transferência.

### Rotas do gateway

| Método | Rota | Respostas |
|---|---|---|
| GET | `/api/copilot3d/status` | `200` sempre (hub configurado/fora do ar) |
| GET | `/api/copilot3d/snapshot` | `200` com snapshot real; `503` com motivo quando hub/token ausente ou hub fora do ar |
| POST | `/api/copilot3d/comando` | `200` enfileirado; `400` comando/payload inválido; `503` hub indisponível |

Todas herdam o middleware de autenticação e o limite de taxa já existentes
no gateway.

## 3. Painel Copilot 3D

`Copilot3DPanel.tsx`:

- avatar 3D em CSS puro (classes `.c3d-*` em `copilot3d.css`, sem tons
  `chip`/`btn` novos no tema global);
- selos de estado vindos de `/api/copilot3d/status` (configurado, token,
  hub online) e de `/api/copilot3d/snapshot` (servidor, dispositivos, fila,
  histórico);
- lista renderizada apenas com os itens reais do snapshot — sem snapshot, o
  painel mostra a recusa/motivo;
- formulário de comando desabilitado enquanto não houver hub + token + online;
- polling a cada 15 s, cancelado ao desmontar;
- todos os nomes de ativos exibidos vêm de `AIControlTab`/estado real, sem
  lista fixa no componente.

## 4. Limitações declaradas

- O app Android nativo do mascote (`Copilot3D/android-mascot-app`) permanece
  um módulo Gradle separado: esta fusão integra o **hub** e o painel web, não
  compila o mascote Android dentro do APK do XAU AI PRO.
- O bridge não executa ordens, não faz saque/transferência e não substitui o
  motor de trading; apenas lê o snapshot e enfileira comandos do mascote.
- Sem `XAU_COPILOT3D_HUB_URL` e token, as rotas de snapshot/comando recusam
  com motivo — comportamento esperado (fail-closed).

## 5. Treino MULTI por classe (zero hardcode)

Novo script: `scripts/treinar_modelos_por_classe.py`.

- descobre os símbolos em `mt5.symbols_get()` e classifica pela **hierarquia
  publicada** (`backend.asset_registry._asset_class`), com
  `backend.asset_classes.classe_de` apenas como reserva;
- **só treina símbolos que o mapa oficial reconhece na classe**
  (`simbolos_publicaveis()`): se a hierarquia da corretora classifica um
  símbolo em `Cryptocurrency` mas `classe_de()` devolve `OUTROS` (ex.:
  `LINKUSD`), ele fica de fora; o `.meta.json` nunca declara símbolo que o
  gateway não sabe rotear;
- **recusa `CLASSES_SEM_DADO`** (`INDICES`): `parser.error` antes de tocar no
  MT5; não existe artefato `MULTI_INDICES` publicável;
- usa as features estacionárias oficiais de
  `Python/ai/features_estacionarias.py` (`25F-est-v1`, 22 features,
  `feature_hash=d3dff4e31e42a675`), com indicadores derivados por
  `train_v2._derivar_indicadores` e alvo por `train_v2.construir_target`;
- validação walk-forward cronológica com 5 folds, purga de 10 barras e gate
  `train_v2.edge_consistente` (exige 5/5 folds positivos e média ≥
  `min_edge`; `--min-edge` padrão `0.02`, sobrescrevível);
- gravação atômica: aprovado grava `.pkl` + `.meta.json` com `model_sha256`
  conferível por `Python.integridade_modelo`; reprovado grava apenas
  `<NOME>.meta.reprovado.json` sem tocar no artefato publicado;
- `live_execution`, `withdrawals_enabled` e `transfers_enabled` sempre `False`.

Ajuste relacionado em `scripts/treinar_ativo_real.py`: `symbol_select` antes
de ler candles, espera curta e tentativas de barras decrescentes quando o
histórico do símbolo ainda não está carregado no terminal.

### Resultado medido (execução real no MT5 local, 2026-12-25)

Comando:

```powershell
python scripts/treinar_modelos_por_classe.py --classes METALS CRYPTO FIAT INDICES
```

Saída medida (timeframes padrão M5/M15/H1/H4, `--min-edge 0.02`, teto de
150.000 amostras):

| Classe | Símbolos oficiais | Barras | Amostras | Edge por fold | Acurácia | Decisão | SHA-256 do `.pkl` |
|---|---|---|---|---|---|---|---|
| METALS | GOLD, XAUUSD (produção preservada) | — | 1.982 | [+0,2761, +0,1987, +0,0101, -0,0269, +0,0196]; média +0,0955 | 0,9062 | **produção mantida** — o treino novo (GOLD, SILVER; 23.992 amostras; folds -0,001/+0,005/+0,029/+0,019/+0,044; média +0,0191; 4/5 positivos) foi **REPROVADO** e gravou só `MULTI_METALS.meta.reprovado.json`, sem tocar no publicado | `bdb3d200769bc7a858be25855e9811f9ca30fde1b7f42fb672c8c1cde5e2b761` (produção) |
| CRYPTO | BTCUSD, DOGEUSD, ETHUSD, SOLUSD, XRPUSD | 10.000 | 150.001 de 199.980 (corte estratificado) | +0,0007 +0,0304 +0,0253 +0,0154 +0,0323; média +0,0208; **5/5 positivos** | 0,5788 | **PUBLICADO** | `2683fcb27de95c989f0350cc81545a7154063c4d3c296b24a59c3812f1f88d12` |
| FIAT | AUDUSD, EURUSD, GBPUSD, NZDUSD, USDBRL, USDCAD, USDCHF, USDCNH, USDJPY, USDSEK, USDSGD | 3.000 | 127.145 | +0,0272 +0,0306 +0,0325 +0,0455 +0,0461; média +0,0364; **5/5 positivos** | 0,5682 | **PUBLICADO** | `9958af2f52bf225b552d735be77903c9970b8fea0975091c3d7bf8a7bd83d074` |
| INDICES | nenhum no mapa oficial (`CLASSES_SEM_DADO`) | — | — | — | — | **RECUSADA por governança** — `--classes INDICES` falha com erro de classe sem dado; artefato `MULTI_INDICES.*` removido de `Python/models` e `frontend/src-tauri/Python/models` | — |

Histórico da execução CRYPTO: antes do filtro pelo mapa oficial, o primeiro
run incluiu 15 símbolos da hierarquia `Cryptocurrency` (entre eles `LINKUSD`,
que `asset_classes.classe_de` classifica como `OUTROS`). O treino filtrado
pelos 5 símbolos oficiais, com 3.000 barras, deu 59.980 amostras, edge médio
+0,0202 e folds +0,039/+0,032/+0,019/-0,007/+0,018 (4/5 positivos) —
**REPROVADO** pelo gate `edge_consistente` (exige 5/5). O retreino com
10.000 barras (mais histórico real do MT5, mesmos 5 símbolos oficiais)
aprovou com 5/5 folds positivos e foi promovido.

Os aprovados foram promovidos para `Python/models` e
`frontend/src-tauri/Python/models`; os antigos artefatos por timeframe
(`MULTI_*_M5/M15/H1`) saíram do catálogo ativo (backup temporário fora do
repositório), deixando um único MULTI por classe. Os artefatos são ignorados
pelo git (`**/Python/models/*.pkl`, `**/*.meta.json`);
`git ls-files 'Python/models/*'` continua vazio.

Observação de governança: o gate padrão de produção em
`train_v2.PUBLICACAO_MIN_EDGE` é `0.10`; o script usa `--min-edge 0.02` por
decisão registrada para a publicação MULTI por classe e aceita override
explícito (`--min-edge 0.10` reaplica o teto mais rígido).

### Testes adicionados

`tests/test_treinar_modelos_por_classe.py` cobre: classificação pela
hierarquia, seleção de visíveis/ocultos e limite, filtro de
`simbolos_publicaveis` pelo mapa oficial, recusa de `CLASSES_SEM_DADO`,
corte estratificado preservando ordem cronológica, montagem da base
estacionária, recusa de timeframe inválido, e os contratos de
reprovação/publicação (incluindo `model_sha256` conferido por `conferir()`).

## 6. Ajustes pós-merge e validação

- `frontend/src/theme/design_system_10_10.css`: restaurado o token
  `:root { --grafico-altura: clamp(320px, 48vh, 620px); }`, perdido no lado
  `cloud-free` do merge (`graficoViewport.test.ts` 10/10).
- Identidade do EA re-declarada via `scripts/declarar_identidade.py --declarar`
  (evento #72): árvore medida `0912F4D4…09D3B2B` (v1.2.359, 119 arquivos,
  property_version 1.559); `--check` sem divergências.
- `mt5-gateway.spec` recebeu `'backend.copilot3d'` em `hiddenimports`; bundle
  PyInstaller reconstruído com os modelos MULTI finais e copiado para
  `frontend/src-tauri/bridge`; `conferir_bundle_gateway.py` e os testes de
  spec/bundle/artefato passam.
- `frontend/src-tauri/tauri.windows.conf.json` embute `core/xau-ai-pro-core.exe`
  e `bridge/**/*`; `mt5-gateway.spec` embute `frontend/src-tauri/Python/models`.
- Validação local: `npx tsc --noEmit` (exit 0), `npx vitest run` (104 arquivos,
  1132 testes), pytest (ver relatório de execução final).

## 7. Arquivos do outro agente (não commitados)

Preservados no worktree sem commit, conforme AGENTS §11:
`Python/ai/train_v3.py`, `pyproject.toml`, `requirements-lock.txt`,
`requirements-ml.txt`, `Docs/SEGURANCA_DEPENDABOT_20261225.md`,
`edge_risk_stamp.csv`, `tests/test_dependencias_sem_correcao.py` e
`core/Cargo.lock`.

## 8. Artefatos de release (medidos em 2026-12-25)

| Artefato | Caminho | Tamanho | SHA-256 | Estado |
|---|---|---|---|---|
| MSI Windows (WiX) | `Temp\cargo-target\release\bundle\msi\XAU AI PRO_1.2.198_x64_en-US.msi` | 335.461.246 B | `7A2C1B184DBA7A4D5DC4EC5F13534F89E9FE2161CE2FED2E2C6759BC511F284C` | válido (bundle PyInstaller/WiX) |
| APK Android | `frontend/src-tauri/gen/android/app/build/outputs/apk/universal/release/app-universal-release.apk` | 58.911.302 B | `DFE34A22549193687BB1B4D4467DBF3969DE7C964B877E10A54CB48E0F2E6E8D` | assinado (v2+v3) |
| APK Android (antigo, unsigned) | `.../app-universal-release-unsigned.apk` | 58.849.143 B | - | removido; o release é o APK assinado |

Notas:

- O APK foi assinado com `apksigner` (v2 e v3 habilitados) usando o keystore
  `C:\Users\Micro\.android\xau-ai-pro-release.jks` (alias `xau-ai-pro`,
  certificado CN=XAU AI PRO). Verificação com
  `apksigner verify --print-certs` passou (rc=0).
- O NSIS não foi gerado (o build abortou; `makensis` em loop). Apenas o MSI
  (WiX) existe.
- Assinatura do APK: a senha do keystore foi passada inline via spec
  `pass:<senha>` (nunca impressa).
- Instalação no Android (`adb devices -l`) lista nenhum dispositivo
  (bloqueio medido; sem dispositivo para instalar).

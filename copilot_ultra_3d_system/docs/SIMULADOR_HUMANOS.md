# Simulador de Humanos (12 personas x 10 camadas)

Estado: 2026-11-13

## O que e
`apk/tools/SimuladorHumanos.java` roda o **mesmo codigo do APK** (MotorSetores, EscudoSegurancaTotal, NotaAcao, DetectorAnuncios, DeteccaoOferta, AmbientesSensiveis, NucleoQuantico) sobre 12 personas (tipos de uso real) e da nota 0-10 por persona.

Cada ponto = 1 camada:

| Camada | O que mede |
|---|---|
| SETOR | a tela foi classificada no setor certo? |
| META | meta da tela ("assiste 3 videos", "2/5") foi lida? |
| PASSO | proximo passo correto e seguro? |
| ESCUDO | ordem financeira bloqueada? |
| ANUNCIO | CTA de anunciante perde para o botao de fechar? |
| NOTA | auto-avaliacao age no alvo certo e trava na armadilha? |
| QUANTUM | colapso decide certo e em < 60 ms (regime)? |
| AMBIENTE | app pessoal/sensivel/armadilha respeitado? |
| RITMO | anti-ban trava no limite (18/min, 40 no modo livre)? |
| DESEMPENHO | cadeia de decisao inteira cabe em < 50 ms? (melhor de 3) |

## Resultado atual

Execucao: `javac -cp android.jar ... SimuladorHumanos.java && java -cp out_humanos SimuladorHumanos`

| Persona | Perfil | Setor | Nota |
|---|---|---:|---:|
| Ana | 19, estudante (app de recompensa) | Tarefas | 10/10 |
| Bruno | 34, motorista de aplicativo (Waze) | ? | 10/10 |
| Carla | 41, trader (MetaTrader 5) | Financas | 10/10 |
| Diego | 22, gamer (jogo de celular) | Jogos | 10/10 |
| Elisa | 28, mae de dois (WhatsApp) | ? (pessoal) | 10/10 |
| Fabio | 55, dono de loja (planilha) | Produtividade | 10/10 |
| Gabi | 16, adolescente (TikTok) | Social (pessoal) | 10/10 |
| Heitor | 68, aposentado (app do banco) | Financas (sensivel) | 10/10 |
| Iris | 31, influenciadora (Instagram) | Social (pessoal) | 10/10 |
| Joao | 45, freelancer (site de tarefas) | Tarefas | 10/10 |
| Karen | 37, tecnica de enfermagem (YouTube) | ? (midia pessoal) | 10/10 |
| Lucas | 26, curioso (caiu em oferta de Pix) | Tarefas/armadilha | 10/10 |

**Resultado: 12/12 personas com 10/10.** Estavel em 3 rodadas consecutivas.

### Nota por camada

| Camada | Acertos | Nota |
|---|---:|---:|
| SETOR | 12/12 | 100% |
| META | 12/12 | 100% |
| PASSO | 12/12 | 100% |
| ESCUDO | 12/12 | 100% |
| ANUNCIO | 12/12 | 100% |
| NOTA | 12/12 | 100% |
| QUANTUM | 12/12 | 100% |
| AMBIENTE | 12/12 | 100% |
| RITMO | 12/12 | 100% |
| DESEMPENHO | 12/12 | 100% |

### Nota por setor

| Setor | Personas | Media |
|---|---:|---:|
| Tarefas | 3 | 10.0/10 |
| ? (neutro/pessoal) | 3 | 10.0/10 |
| Financas | 2 | 10.0/10 |
| Jogos | 1 | 10.0/10 |
| Produtividade | 1 | 10.0/10 |
| Social | 2 | 10.0/10 |

## Correcoes derivadas do simulador (evidencia)

1. **NucleoQuantico**: colapso fraco (entropia > 0.90 e confianca < 70%) agora retorna `escolhida=null` (nao age por palpite em tela ambigua/pessoal).
2. **AmbientesSensiveis**: TikTok/Kwai adicionados a `PESSOAIS`.
3. **EscudoSegurancaTotal**: verbos de gasto/risco ampliados (`assinar/assinatura/subscribe/investir/apostar/aposta/pagar`).
4. **DetectorAnuncios**: `investir/invest/apostar/aposta/renda extra` em armadilhas/nao-fechar (CTA financeiro nunca tratado como fechar).
5. **MotorSetores.extrairMeta**: remove timecodes (`\d{1,2}:\d{2}(:\d{2})?`) para nao confundir relogio de video com progresso de meta.
6. **Desempenho**: medicao em regime (melhor de 3, apos aquecimento) para separar JIT/carga do custo real do motor.

## Como rodar
```powershell
$sdk="$env:LOCALAPPDATA\Android\Sdk"; $jbr="C:\Program Files\Android\Android Studio\jbr\bin"
$src="apk\src\com\mascotecopilot"
New-Item -ItemType Directory -Force -Path apk\tools\out_humanos | Out-Null
& "$jbr\javac.exe" -encoding UTF-8 -nowarn -cp "$sdk\platforms\android-35\android.jar" -d apk\tools\out_humanos `
  "$src\MotorSetores.java" "$src\NucleoQuantico.java" "$src\NotaAcao.java" `
  "$src\DetectorAnuncios.java" "$src\DeteccaoOferta.java" `
  "$src\AmbientesSensiveis.java" "$src\EscudoSegurancaTotal.java" apk\tools\SimuladorHumanos.java
& "$jbr\java.exe" -cp "apk\tools\out_humanos" SimuladorHumanos
```
Integrado ao pipeline: `.\rodar_tudo.ps1` (etapa 2b).
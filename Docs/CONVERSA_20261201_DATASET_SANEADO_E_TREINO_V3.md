# Conversa 01/12/2026 — dataset saneado, trinco provado e o primeiro modelo com dinheiro

> Ciclo que fecha o P1.3683 com a medida que faltava e treina os modelos novos
> sobre dado limpo. Tudo aqui é medido; o que não foi feito está declarado.
> Ciclo anterior: [`CONVERSA_20261023_CATALOGO_CLASSIFICADO_GRAFICO_MT5_E_128.md`](CONVERSA_20261023_CATALOGO_CLASSIFICADO_GRAFICO_MT5_E_128.md).

---

## 1. O que se fez, em uma linha cada

1. Provei o trinco do P1.3683 **sob contenda real** (199 linhas novas, 0 malformadas).
2. Medi o passado corrompido com um gate de **layout**, não de tolerância: 2.556 linhas.
3. Separei essas 2.556 para quarentena com motivo e linha, sem tocar no `dataset.csv` vivo.
4. Exportei 25.308 linhas limpas num arquivo novo que o `treinar_ia.py` já varre sozinho.
5. Treinei os 13 símbolos da frota em M5, feature-set v3. **1 de 13** passou na porta.

---

## 2. O trinco funciona — a medida que faltava

O `dataset_checkpoint.txt` estava em **39.182** linhas no momento do patch. Medido agora:

| Medida | Valor |
|---|---|
| linhas totais | 39.381 |
| linhas novas desde o checkpoint | **199** |
| malformadas entre as novas | **0 (0,00%)** |
| primeira malformada nova | nenhuma |
| `[DATA] TRINCO OCUPADO` no journal | **0** |
| `dataset.lock` no disco | existe |

**Antes:** 8,5% de malformadas nas últimas 3.000 linhas do build v1.2.258.
**Depois:** 0,00% em 199 linhas consecutivas com as 13 instâncias a escrever.

A correção não mudou o volume de escrita nem o formato; mudou a integridade.

---

## 3. Os dois números de corrupção, reconciliados

Havia duas contagens diferentes e as duas estavam certas:

| Contagem | Como mede | Valor |
|---|---|---|
| Por contagem de vírgulas (`!= 14`) | só detecta layout partido | 2.115 |
| Por gate de layout completo | layout + forma do tempo + coerência OHLC | **2.556** |
| Linhas em branco (vírgulas = 0) | contadas como ruins pela 1ª, ignoradas pela 2ª | 135 |
| **Fecho** | 2.115 − 135 = 1.980 de layout + **574 de `Time` + 2 de OHLC** | **2.556** |

A diferença de **576 linhas** é a parte que importa: são linhas com **15 campos certos
e `Time` truncado** (`9.16 04:25:00,USDSEK,...`). O `on_bad_lines="skip"` do pandas
**não apanha** estas — o campo divide bem, o parse é que devia falhar. O `pd.to_datetime`
do `DataEngineXAU` aceita-as e devolve o ano 0000, e a linha ordenada cai antes de toda a
série real. Foi por isso que o `DataEngineXAU` ganhou o gate de ano a 01/12/2026:
ele recusou **573** no `dataset.csv` vivo, contra **574** do meu gate. Duas medições
independentes, o mesmo defeito, 1 linha de diferença por leitura em instantes distintos.

### A assinatura, na quarentena

```
dataset.csv:376|campos=17|2026.09.16 04:20:00,USDCHF,0.82026.09.16 04:25:00,XAUUSD,4290.43,...
dataset.csv:379|campos=20|2026.09.16 04:25:00,USDJPY,155.39,155.443,155.365,1552026.09.16 04:25:00,...
```

`0.82026.09.16` é o preço do USDCHF **colado** no início do registo seguinte, no meio de
uma linha. É sobreposição de escrita, não truncagem — exatamente o que o trinco fecha.

---

## 4. Por que um script novo e por que não reescrever o `dataset.csv`

O `scripts/limpar_dataset.py` existe e não serve para isto: aceita `len(partes) >= 7`.
Uma linha truncada em 9 campos **passa** por ele, porque `partes[1]` ainda é o símbolo
e `partes[5]` ainda é um preço. Tolerar não é limpar.

E o `dataset.csv` **não pode ser reescrito**: as 13 instâncias do EA mantêm-no aberto
e só fazem append. Reescrever por fora corromperia a escrita em curso e perderia dados.
Por isso o resultado vai para um arquivo novo, e o velho fica como registo histórico:

| Arquivo | Papel |
|---|---|
| `Files/Data/dataset.csv` | log append-only vivo, **intocado** |
| `Files/Data/dataset_mt5_20261201_frota.csv` | 25.308 linhas limpas, UTF-8, 15 campos |
| `Files/Backup/dataset_quarentena_20261201.txt` | 2.556 recusadas com arquivo:linha e motivo |
| `Files/XAU_AI_PRO/scripts/sanear_dataset.py` | o saneador (novo, reutilizável, com `--simular`) |

O nome `dataset_mt5_*.csv` não é decorativo: o `treinar_ia.py` já o varre pelo glob,
portanto o treino passa a usar o dado limpo **sem alterar uma linha de código** do
treinador. O contrato de 15 colunas e a ausência de cabeçalho são os mesmos.

### Verificação da saída (medida independente)

```
linhas=25.308   distribuicao_campos={15: 25308}   duplicadas=0   bom=NAO (UTF-8 puro)
DataEngineXAU:  linhas=25.308  colunas=15        <- retenção 100%
nulos_core=0   preco_nao_positivo=0   high_menor_low=0
Time_min=2026-09-15 22:50:00   Time_max=2026-12-02 00:35:00
```

O consumidor real carregou **25.308 de 25.308**. Se houvesse uma linha inválida, ele a
teria descartado em silêncio e o número seria menor — a retenção é a prova.

---

## 5. Treino dos modelos novos (v3, M5, 13 símbolos)

Corpus: **2.233.482 linhas únicas** (dedup por Time+Symbol removeu 2.464.111).

```
dataset.csv                    36.803
dataset_mt5_20261125_frota    300.000
dataset_mt5_20261201_frota     25.308   <- o limpo de hoje
dataset_legacy_*.csv.gz       645.671
dataset_mt5_20261022.csv.gz   700.000
dataset_mt5_20261101.csv.gz 1.494.248
dataset_mt5_20261111.csv.gz 1.495.563
```

| símbolo | acc | edge | expectancy (ATR) | sinais | disposição |
|---|---|---|---|---|---|
| XAUUSD | 0,3813 | −0,0152 | **+0,2686** | 511 | **PUBLICADO** |
| USDBRL | 0,4579 | −0,0594 | +0,2358 | 742 | reprovado |
| USDSEK | 0,4570 | −0,1049 | +0,2177 | 303 | reprovado |
| USDSGD | 0,3804 | −0,1243 | +0,0898 | 737 | reprovado |
| GBPUSD | 0,4304 | −0,0516 | +0,0614 | 30 | reprovado |
| USDCHF | 0,4432 | −0,0828 | −0,0280 | 625 | reprovado |
| USDCAD | 0,4474 | −0,0462 | −0,0496 | 97 | reprovado |
| USDCNH | 0,4964 | −0,1287 | −0,0940 | 1213 | reprovado |
| NZDUSD | 0,4322 | −0,0987 | −0,1038 | 453 | reprovado |
| USDJPY | 0,4154 | −0,0477 | −0,1083 | 67 | reprovado |
| AUDUSD | 0,4460 | −0,0342 | −0,1371 | 821 | reprovado |
| EURUSD | 0,3913 | −0,0645 | −0,4568 | 116 | reprovado |
| USDCZK | 0,2838 | −0,5118 | −0,6549 | 7724 | reprovado |

**A porta reprovou 12 de 13 — e isso é o resultado correto.** Melhor sem sinal do que
com sinal ruim. O motivo em todas é o mesmo e é específico: *sem dinheiro consistente
entre dobras* (exige ≥ 4/5 dobras com expectancy > 0 **e** ≥ 300 sinais).

### Por que o XAUUSD passou

```
folds(exp ATR): +0,052  +0,153  +0,008  +0,044  +0,287   sinais: 781 424 817 583 449
```

**5 de 5 dobras positivas**, todas com ≥ 300 sinais. É o único caso do ciclo.

E é preciso dizer o que ele **não** é: o `edge` de accuracy é **−0,0152**, negativo.
O modelo não acerta mais que a classe maioritária — ele escolhe *quando* entrar e,
nessas entradas, o retorno em ATR paga o spread. Um modelo de seletividade, não de
acerto. Julgá-lo por accuracy seria medi-lo pela régua errada, e é o erro que a porta
por expectancy existe para evitar.

---

## 6. O que NÃO foi feito, e por quê

- **Nada foi publicado de verdade.** O treino correu com `--dry-run`: mede, não grava.
  Não escrevi `.pkl`, não mexi em `prediction.json`, não toquei em modelo de produção.
  Publicar um modelo muda o que uma conta REAL decide — é decisão do dono, não do ciclo.
- **M15, H1 e H4 não foram treinados.** Só M5, que é o timeframe em que o produto roda.
  Um ciclo por vez, com o número na mão antes de gastar 45 minutos.
- **O backtest completo (2026-10-01 → 2026-11-30) não foi re-executado.** Continua aberto.
- **As 2.556 linhas não foram apagadas.** Estão em quarentena. Quarentena é reversível;
  apagar não é.
- **A base de tempo mistura dois relógios**: o EA grava hora do servidor, os exports
  `dataset_mt5_*` gravam UTC. A dedup é por string exata, portanto não há colisão — mas
  a mesma barra pode entrar duas vezes com 5 h de diferença. Defeito **pré-existente**,
  não introduzido aqui.

---

## 7. Perguntas ao dono

1. **Publico o XAUUSD M5 v3?** Ele passa a porta (5/5 dobras positivas, 511 sinais,
   +0,269 ATR por sinal). Se sim, autorizo-me a rodar sem `--dry-run` e a escrever
   `prediction.json` só com ele. Se não, fica medido e guardado como está.
2. **Treino M15/H1/H4 a seguir?** Custa ~35 min e a mesma porta decide.
3. **O USDBRL continua na frota?** Ele é cotação morta declarada e, no treino de hoje,
   o saneamento por banda de 25% descartou 16 barras com fecho 89.657,89 num par que
   vale ~5,62. O EA já as descarta ao vivo; o treino agora também.

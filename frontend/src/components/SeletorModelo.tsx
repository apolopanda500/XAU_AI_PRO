// ===========================================================================
//  MODELO/PERIODO — qual modelo o motor automático vai usar.
//
//  POR QUE ESTE PAINEL EXISTE (e por que mudou de casa em 05/10/2026)
//  ==================================================================
//  Ele era um bloco separado chamado "Ativo e Período". O dono pediu para
//  remover, e o motivo se sustenta:
//
//  - o PAR não é escolhido aqui. É escolhido na barra inferior, que é onde o
//    MT5 e a XM colocam, e escolher nos dois é o caminho para os dois
//    discordarem — quando discordam, o operador acredita no lugar errado;
//  - o que sobra e a escolha do MODELO, e ela pertence à operação automática:
//    sem modelo não existe "operação automática completa com modelos".
//
//  ENTÃO ESTE PAINEL ENTROU DENTRO DA OPERAÇÃO AUTOMÁTICA, e o que sobrou
//  é só o que o motor precisa: modelo e período.
//
//  O QUE ESTE PAINEL FAZ: ESCOLHER E CONFIGURAR
//  =============================================
//  Escolher o MODELO/PERIODO configura o motor (`/api/auto/config` com par +
//  periodo), igual ao clique no card da lista. Antes nao chamava o gateway — e
//  a captura do dono (13/10/2026, 12:21) mostrava o porquê disso ser defeito:
//  modelo H1 escolhido, grafico em M1, e a frase "escolha o timeframe antes
//  de ligar". O periodo escolhido num campo e ignorado no outro e o AGENTS.md
//  5: dois lados do mesmo dado discordando.
//
//  A recusa do motor aparece abaixo do campo (ver `recusaModelo`), com o que
//  foi gravado e o que falta — igual ao card.
//
//  Edge e acerto aparecem no rótulo porque o operador escolhe entre modelos com
//  números diferentes. Vem do TREINO (`.meta.json`), e medido: não é previsão.
// ===========================================================================
import { useCallback, useEffect, useMemo, useState } from 'react';
import { apiBase } from '../lib/api';
import { useAppStore } from '../hooks/useAppStore';
import { parseAssetCatalog, type AssetRow } from '../lib/brokerCatalog';
import { useCatalogoAtivos } from '../hooks/useCatalogoAtivos';
import { escopoAtivo } from '../lib/escopoAtivo';
import { useAutoState } from '../hooks/queries';
import { ehClasseDeModelo } from '../lib/parNaTela';
import type { Broker } from '../lib/connections';

// Base resolvida por chamada (13/10/2026), nunca congelada no topo do modulo.

type Modelo = {
  id: string;
  symbol: string;
  timeframe: string;
  accuracy: number | null;
  edge: number | null;
  pkl_present: boolean;
  publicable: boolean;
};

function pct(v: number | null | undefined, casas = 1): string {
  return v === null || v === undefined || !Number.isFinite(v)
    ? '--'
    : `${(v * 100).toFixed(casas)}%`;
}

/**
 * O PAR VEM DO CATÁLOGO DA CORRETORA, e nao da lista de modelos.
 *
 * MEDIDO (05/10/2026): a conta 391773676 devolve 1639 ativos em
 * `/api/universal/assets`. Antes, a lista de pares aqui vinha de
 * `modelos.map(m => m.symbol)` — ou seja, SÓ dos pares que têm modelo treinado.
 *
 * Consequência medida: com nenhum modelo carregado, a lista vinha vazia, o
 * campo não tinha uma única opção, e o Robô virava um beco sem saída — o
 * operador não tinha como escolher par, o gráfico não tinha o que desenhar e
 * a operação automática recusava com "escolha o ativo em outra aba".
 *
 * O catálogo é a fonte certa, e é o que a regra do projeto exige: a lista de
 * ativos vem da CORRETORA, não de uma lista fixa no app. Os pares sem modelo
 * aparecem, e o operador escolhe; o seletor de modelo ao lado avisa que
 * aquele par não tem modelo — em vez de esconder o par inteiro.
 */

export default function SeletorModelo() {
  const selectedSymbol = useAppStore((s) => s.selectedSymbol);
  const setSelectedSymbol = useAppStore((s) => s.setSelectedSymbol);
  /*
    O TIMEFRAME DO MOTOR, e por que o modelo precisa dele (06/10/2026)
    ===================================================================
    MEDIDO no app instalado: com `BTCUSD` e `H4` escolhidos na barra inferior,
    o campo "Modelo / periodo" continuava em `H1 · edge 12,2% · acerto 45,6%`, e
    a frase abaixo dizia "O motor vai operar BTCUSD no periodo H1". A lista
    TINHA o `BTCUSD_H4` — marcado "no motor".

    A causa: a escolha de modelo era `visiveis[0]`, o PRIMEIRO da resposta da
    API. A ordem da resposta e do backend, e nao do operador: BTCUSD tem H1 e
    H4, e o H1 vinha primeiro. O timeframe escolhido na barra nunca entrou na
    conta.

    E sao DOIS controles que os dois dizem "escolher o periodo": a barra
    inferior (que escreve o timeframe do MOTOR, via `/api/auto/config`) e este
    campo. Nenhum dos dois escrevia no outro, entao o operador trocava o
    periodo na barra e a tela confirmava o antigo — e o painel dizia o periodo
    errado com toda a certeza. E o AGENTS.md 5: o defeito e do lado que LE o
    nome diferente, e o sintoma (operar no periodo errado) cairia na corretora.

    Aqui o timeframe e do MOTOR, que e quem decide. O modelo segue o periodo,
    e nao a ordem da resposta.
  */
  /*
    O TIMEFRAME DO MOTOR, e por que o modelo precisa dele (06/10/2026)
    ===================================================================
    MEDIDO no app instalado: com `BTCUSD` e `H4` escolhidos na barra inferior,
    o campo "Modelo / periodo" continuava em `H1 · edge 12,2% · acerto 45,6%`, e
    a frase abaixo dizia "O motor vai operar BTCUSD no periodo H1". A lista
    TINHA o `BTCUSD_H4` — marcado "no motor".

    A causa: a escolha de modelo era `visiveis[0]`, o PRIMEIRO da resposta da
    API. A ordem da resposta e do backend, e nao do operador: BTCUSD tem H1 e
    H4, e o H1 vinha primeiro. O timeframe escolhido na barra nunca entrou na
    conta.

    E sao DOIS controles que os dois dizem "escolher o periodo": a barra
    inferior (que escreve o timeframe do MOTOR, via `/api/auto/config`) e este
    campo. Nenhum dos dois escrevia no outro, entao o operador trocava o
    periodo na barra e a tela confirmava o antigo — e o painel dizia o periodo
    errado com toda a certeza. E o AGENTS.md 5: o defeito e do lado que LE o
    nome diferente, e o sintoma (operar no periodo errado) cairia na corretora.

    Aqui o timeframe e do MOTOR, que e quem decide. O modelo segue o periodo,
    e nao a ordem da resposta.
  */
  const autoQ = useAutoState();
  const timeframeDoMotor = String(autoQ.data?.timeframe ?? '').toUpperCase();
  const [modelos, setModelos] = useState<Modelo[]>([]);
  const [modeloId, setModeloId] = useState('');
  const [erroLista, setErroLista] = useState('');

  /*
    O ESCOPO VEM DE `escopoAtivo()`, o MESMO do gráfico e do terminal.
    ===========================================================
    Ler o escopo de outro lugar é o defeito que `escopoAtivo.ts` existe para
    impedir: gráfico, terminal e este painel leriam mercados diferentes do
    mesmo `localStorage`, e o par escolhido aqui apareceria em outro mercado no
    gráfico.
  */
  const { broker: brokerEscopo, market: mercadoEscopo } = escopoAtivo();
  // SEM CORRETORA MEDIDA, SEM CORRETORA AQUI (11/10/2026, decisao do dono:
  // nada de MT5 fixo). Era `|| 'mt5'` — e o seletor listava o catalogo de uma
  // corretora que ninguem escolheu. Com vazio, o catalogo vem vazio (ver
  // `useCatalogoAtivos`) e os campos pedem a escolha em vez de listar MT5.
  const broker = String(brokerEscopo || '') as Broker;

  useEffect(() => {
    const controller = new AbortController();
    void fetch(`${apiBase()}/api/ai/trained`, { signal: controller.signal })
      .then((r) => r.json())
      .then((d: { models?: Modelo[] }) => {
        if (controller.signal.aborted) return;
        // `pkl_present` e o filtro: um modelo listado sem artefato no disco
        // falha ao carregar, e o operador escolheria um par quebrado.
        const lista = (d.models ?? []).filter((m) => m.pkl_present);
        setModelos(lista);
        setErroLista('');
      })
      .catch(() => {
        if (!controller.signal.aborted) setErroLista('Nao foi possivel ler os modelos.');
      });
    return () => controller.abort();
  }, []);

  const catalogo = useCatalogoAtivos(broker, mercadoEscopo);

  // Os pares que o operador pode escolher são os do CATÁLOGO, e não os que têm
  // modelo. Filtrar por `temModelo` esconderia o par inteiro da corretora.
  const simbolos = useMemo(() => catalogo.map((a) => a.symbol), [catalogo]);
  /*
    GOLD CONTA COMO "COM MODELO" (13/10/2026). O par da corretora herda os
    modelos do apelido: sem isso GOLD aparecia sem marca e sumia da lista
    curta, embora o XAUUSD tenha modelo.
  */
  const comModelo = useMemo(() => {
    const base = new Set(modelos.map((m) => String(m.symbol || '').toUpperCase()));
    for (const a of catalogo) {
      const nome = String(a.symbol || '').toUpperCase();
      const modelo = String(a.modelSymbol || '').toUpperCase();
      // Declarado pela corretora vale por si: `has_model: true` na linha.
      if (a.hasModel) base.add(nome);
      if (!modelo) continue;
      if (base.has(modelo)) base.add(nome);
      if (base.has(nome)) base.add(modelo);
    }
    return base;
  }, [modelos, catalogo]);
  /*
    SEM CATALOGO, OS MODELOS SAO A LISTA (12/10/2026).
    ==================================================
    MEDIDO no app instalado: sem corretora escolhida, o catalogo vem vazio e
    os dois `<select>` nasciam DESABILITADOS e vazios — "nao tem como clicar
    em nada". A lista de MODELOS (`/api/ai/trained`) nao precisa de corretora,
    e cada modelo tem par: sem catalogo, os pares dos modelos treinados sao
    opcoes reais (tem artefato, tem periodo), marcadas como tal. Nada e
    presumido: continua sem escolha ate o operador clicar.
  */
  const simbolosDosModelos = useMemo(
    () => [...new Set(modelos.map((m) => String(m.symbol || '').toUpperCase()).filter((s) => s && !ehClasseDeModelo(s)))],
    [modelos],
  );
  const paresElegiveis = useMemo(() => {
    const vistos = new Set(simbolos);
    return [...simbolos, ...simbolosDosModelos.filter((s) => !vistos.has(s))];
  }, [simbolos, simbolosDosModelos]);

  /*
    A LISTA DE PARES: CATALOGO INTEIRO POR DEFAULT (revisado 25/11/2026)
    ====================================================================
    O texto abaixo descreve o comportamento de 09/10, quando a lista abria
    com 1639 opcoes e so 28 tinham modelo. Ele explica o MOTIVO da busca e
    do filtro por classe, mas NAO e mais o default:

      - em 25/11 o dono mediu que so conseguia escolher forex. A causa era
        `mostrarTodos=false`: a lista era a intersecao com os 5 pares com
        modelo treinado, todos forex. Metal, indice, acao e cripto existiam
        no catalogo (1644 ativos, 7 classes), mas ficavam a um botaozinho.
      - agora a lista ABRE com o catalogo inteiro (limite de 300 opcoes),
        com busca e chips de classe; `mostrarTodos=false` e o modo OPT-IN
        "so com modelo", para quem quer so o que o motor aceita.
      - o par JA escolhido continua na lista mesmo sem modelo, para o campo
        nao mentir sobre o proprio valor depois de recarregar.
  */
  /*
    SELECAO DE ATIVO FORA DE FOREX (25/11/2026)
    ===========================================
    MEDIDO no aparelho: o dono nao conseguia escolher metal, indice, acao nem
    cripto — só forex. A cadeia:

      `/api/ai/trained` devolve 17 modelos, dos quais 5 pares forex
      (os outros sao classes MULTI_*); o catalogo devolve 1644 ativos com
      7 classes (cfd, crypto, equity, forex, future, index, metal).
      `mostrarTodos` nascia `false`, entao a lista era o INTERSECAO com
      `comModelo` — os 5 pares forex. O resto da corretora existia, mas
      so aparecia depois de um botaozinho "Ver os 1639 sem modelo".

    O filtro por modelo continua disponivel (o motor recusa sem modelo), mas
    NAO e mais o default: o par e do CORRETORA, e a escolha vem primeiro.
    Busca + classe substituem rolar 1644 opcoes num `<select>` de celular.
  */
  const [mostrarTodos, setMostrarTodos] = useState(true);
  const [buscaPar, setBuscaPar] = useState('');
  const [classePar, setClassePar] = useState('TODAS');
  const [recusaModelo, setRecusaModelo] = useState('');

  const classePorSimbolo = useMemo(() => {
    const mapa = new Map<string, string>();
    for (const a of catalogo) {
      const classe = String(a.assetClass ?? '').trim().toLowerCase();
      if (classe) mapa.set(String(a.symbol).toUpperCase(), classe);
    }
    return mapa;
  }, [catalogo]);

  const classesDosPares = useMemo(
    () => Array.from(new Set(Array.from(classePorSimbolo.values()))).sort(),
    [classePorSimbolo],
  );

  const descricaoPorSimbolo = useMemo(() => {
    const mapa = new Map<string, string>();
    for (const a of catalogo) {
      const descricao = String(a.displayName ?? '').trim();
      if (descricao) mapa.set(String(a.symbol).toUpperCase(), descricao);
    }
    return mapa;
  }, [catalogo]);

  const paresFiltrados = useMemo(() => {
    const termo = buscaPar.trim().toLowerCase();
    const filtrados = paresElegiveis.filter((s) => {
      const chave = String(s).toUpperCase();
      const classe = classePorSimbolo.get(chave);
      if (classePar !== 'TODAS' && classe !== classePar) return false;
      if (!termo) return true;
      const descricao = descricaoPorSimbolo.get(chave) ?? '';
      return String(s).toLowerCase().includes(termo) || descricao.toLowerCase().includes(termo);
    });
    return filtrados.slice(0, 300);
  }, [paresElegiveis, classePorSimbolo, descricaoPorSimbolo, classePar, buscaPar]);
  const simbolosComModelo = useMemo(() => {
    if (mostrarTodos) return paresFiltrados;
    return paresFiltrados.filter((s) => comModelo.has(String(s).toUpperCase()));
  }, [paresFiltrados, comModelo, mostrarTodos]);
  const totalSemModelo = useMemo(
    () => simbolos.length - simbolos.filter((s) => comModelo.has(String(s).toUpperCase())).length,
    [simbolos, comModelo],
  );

  const simbolo = useMemo(() => {
    // O estado persistido pode ter ficado com o nome do modelo de CLASSE
    // (ex.: MULTI_METALS) - nao e um par (MEDIDO 13/11/2026: MULTI_METALS no
    // seletor, grafico indisponivel). Vale '', nunca o nome da classe.
    const atualBruto = (selectedSymbol || '').toUpperCase().trim();
    const atual = ehClasseDeModelo(atualBruto) ? '' : atualBruto;
    // O par já escolhido vence, desde que ainda exista nas opcoes (catalogo
    // ou modelos — ver `paresElegiveis`).
    if (atual && paresElegiveis.includes(atual)) return atual;

    /*
      SEM ESCOLHA, SEM PAR (11/10/2026, decisao do dono: nada de BTCUSD fixo).

      MEDIDO: sem par escolhido, esta linha caia no primeiro modelo publicavel
      da resposta da API — na pratica, BTCUSD — e o efeito abaixo GRAVAVA esse
      par no store. A aba ROBO inteira nascia operando BTCUSD sem ninguem ter
      escolhido: par, grafico, preco e modelo, tudo do primeiro item da lista.

      E o AGENTS.md §3 na forma mais direta: simbolo vazio e RECUSA COM MOTIVO,
      nunca um ativo padrao. Sem escolha o campo mostra o placeholder e o resto
      da tela recusa nomeando este seletor.
    */
    return '';
  }, [selectedSymbol, paresElegiveis]);

  const visiveis = useMemo(() => {
    /*
      APELIDOS DO PAR (13/10/2026, "não tem GOLD como ativo").
      =========================================================
      MEDIDO: a XM publica `GOLD` (com `modelSymbol: XAUUSD`) e os modelos
      treinados chamam `XAUUSD`. Escolher GOLD filtrava `m.symbol === 'GOLD'`
      — zero modelos — e a tela dizia "nenhum modelo carregável", embora o
      modelo do MESMO metal existisse como XAUUSD.

      O apelido vem do CATALOGO (`modelSymbol`), nunca de regra de nome, nos
      dois sentidos (GOLD acha XAUUSD, XAUUSD acha GOLD). Configurar manda o
      simbolo DO MODELO (o que o motor resolve); o par da tela continua o que
      o operador escolheu (o que a corretora cota).
    */
    const par = String(simbolo || '').toUpperCase();
    const apelidos = new Set<string>();
    for (const a of catalogo) {
      const nome = String(a.symbol || '').toUpperCase();
      const modelo = String(a.modelSymbol || '').toUpperCase();
      if (!modelo) continue;
      if (nome === par) apelidos.add(modelo);
      if (modelo === par) apelidos.add(nome);
    }
    return modelos.filter(
      (m) => String(m.symbol || '').toUpperCase() === par || apelidos.has(String(m.symbol || '').toUpperCase()),
    );
  }, [modelos, simbolo, catalogo]);

  /*
    O MODELO ESCOLHIDO SEGUE O PERIODO DO MOTOR.

    MEDIDO (06/10/2026): era `visiveis[0]`, o primeiro da resposta da API. Com
    BTCUSD (que tem H1 e H4) e H4 escolhido na barra, a tela mostrava o modelo
    H1 — e a frase abaixo confirmava "o motor vai operar no periodo H1".

    A ordem da resposta e do BACKEND, e nao do operador. Um campo que depende
    da ordem de um array remoto e um campo que muda sozinho quando o backend
    reordena.

    `candidatoDoPeriodo` procura o modelo do periodo escolhido. Sem ele no
    periodo, `null` — e a frase passa a DIZER que nao ha modelo para o periodo,
    em vez de exibir o de outro periodo com toda a certeza. Um modelo de H1
    apresentado num painel em H4 e o operador operar no periodo errado achando
    que trocou.
  */
  const candidatoDoPeriodo = useMemo(() => {
    const doPeriodo = timeframeDoMotor
      ? visiveis.find((m) => m.timeframe.toUpperCase() === timeframeDoMotor)
      : undefined;
    // SEM MODELO DO PERIODO, NADA (11/10/2026): era `?? visiveis[0]` — o
    // primeiro da resposta da API, que na pratica exibia um modelo de outro
    // periodo com toda a certeza. A frase abaixo passa a dizer que nao ha
    // modelo para o periodo (ver o `<select>`: placeholder em vez de valor).
    return doPeriodo ?? null;
  }, [visiveis, timeframeDoMotor]);

  /*
    SEM CANDIDATO, SEM MODELO (11/10/2026). Era "primeiro publicavel, senao o
    primeiro da lista" — e com o par vindo do primeiro modelo publicavel, a
    combinacao escolhia SOZINHA o par e o modelo da tela inicial (na pratica,
    BTCUSD). O operador escolhia o modelo; a tela mostra o placeholder ate la.
  */
  const modeloReservado = useMemo(() => candidatoDoPeriodo, [candidatoDoPeriodo]);

  useEffect(() => {
    const alvo = modeloReservado?.id ?? '';
    // Só troca quando o alvo MUDA. Sem esta guarda o efeito reescrevia o
    // estado a cada render e o `<select>` perdia a seleção do operador.
    if (alvo && alvo !== modeloId) setModeloId(alvo);
  }, [modeloReservado, modeloId]);

  /*
    Trocar de par ZERA o modelo escolhido.

    Sem isso, o par novo ficava com o período do par anterior, e o operador
    achava que tinha trocado o par quando só tinha trocado o nome — o mesmo
    defeito que a troca de corretora já tinha, corrigido em 05/10/2026.
  */
  const escolherAtivo = useCallback(
    (novo: string) => {
      setSelectedSymbol(novo.toUpperCase());
      setModeloId('');
    },
    [setSelectedSymbol],
  );

  /*
    A GRAVACAO AUTOMATICA SAIU (11/10/2026, decisao do dono: nada de BTCUSD
    fixo). Este efeito gravava no store o par que o `simbolo` derivava — e o
    `simbolo` caia no primeiro modelo publicavel, ou seja, gravava BTCUSD sem
    ninguem escolher. Agora `simbolo` so repete o `selectedSymbol` ja gravado
    (ou `''`), e quem grava e o `onChange` do operador (`escolherAtivo`).
  */

  const escolhido = useMemo(
    () => visiveis.find((m) => m.id === modeloId) ?? null,
    [visiveis, modeloId],
  );

  /*
    ESCOLHER O MODELO CONFIGURA O MOTOR (13/10/2026).
    ==================================================
    O mesmo gesto do card da lista: par + periodo vao para `/api/auto/config`.
    Sem isso, o modelo escolhido no campo e o periodo do grafico/motor
    discordavam, e a frase mandava "escolher o timeframe" que o operador ja
    tinha escolhido — no campo ao lado.
  */
  const escolherModelo = useCallback(
    async (id: string) => {
      setModeloId(id);
      setRecusaModelo('');
      const m = modelos.find((x) => x.id === id) ?? null;
      if (!m) return;
      try {
        const r = await fetch(`${apiBase()}/api/auto/config`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ simbolo: m.symbol, timeframe: m.timeframe }),
          signal: AbortSignal.timeout(10_000),
        });
        const d = (await r.json().catch(() => ({}))) as {
          ok?: boolean;
          error?: string;
          aplicado?: boolean;
        };
        if (d.ok === false && d.aplicado !== true) {
          setRecusaModelo(d.error ?? `HTTP ${r.status}`);
        } else if (d.ok === false) {
          setRecusaModelo(
            `Modelo aplicado ao motor (${m.symbol} · ${m.timeframe}), mas o automático não liga ainda: ${d.error ?? ''}`,
          );
        }
      } catch {
        setRecusaModelo('Gateway indisponível: o período não pôde ser trocado.');
      }
    },
    [modelos],
  );

  return (
    <div className="robo-par" aria-labelledby="robo-par-title">
      <div className="robo-par-linha">
        {/*
          O PAR É ESCOLHIDO AQUI, e é o ÚNICO lugar da página onde isso acontece.

          MEDIDO (05/10/2026): sem par escolhido, o Robô é um beco sem saída.
          Sem par, o gráfico não tem o que desenhar; sem par, a operação
          automática recusa; e o painel mandava o operador escolher o ativo em
          OUTRA ABA — enquanto o bloco que fazia essa escolha tinha sido
          removido a pedido dele.

          A lista vem do CATÁLOGO DA CORRETORA (`/api/universal/assets`), e não
          de uma lista fixa no app nem só dos pares com modelo treinado: são
          1639 ativos na conta real, e esconder os que não têm modelo seria
          esconder a corretora.

          Fica dentro da operação automática, e não como bloco separado: o
          dono pediu para remover o bloco "Ativo e Período", e a escolha do par
          pertence ao lugar onde o motor é ligado.
        */}
        <div className="field robo-par-ativo">
          <span>Par para operar</span>
          {/*
            BUSCA + CLASSE (25/11/2026): o seletor nativo de 1644 opcoes era
            inutil no celular — o operador nao achava GOLD, nem indice, nem
            cripto, e concluia que "so existe forex". A classe vem do
            `asset_class` que a CORRETORA publicou; nenhuma e adivinhada pelo
            nome do simbolo (AGENTS.md 3).
          */}
          <input
            type="search"
            className="robo-par-busca"
            aria-label="Buscar par no catalogo"
            value={buscaPar}
            onChange={(e) => setBuscaPar(e.target.value)}
            placeholder="Buscar no catalogo..."
          />
          {classesDosPares.length > 0 && (
            <div className="robo-par-classes" role="group" aria-label="Classes de ativo">
              <button
                type="button"
                className={`robo-par-classe ${classePar === 'TODAS' ? 'ativa' : ''}`}
                aria-pressed={classePar === 'TODAS'}
                onClick={() => setClassePar('TODAS')}
              >
                TODAS
              </button>
              {classesDosPares.map((c) => (
                <button
                  key={c}
                  type="button"
                  className={`robo-par-classe ${classePar === c ? 'ativa' : ''}`}
                  aria-pressed={classePar === c}
                  onClick={() => setClassePar(c)}
                >
                  {c.toUpperCase()}
                </button>
              ))}
            </div>
          )}
          <select
            aria-label="Par para operar"
            value={simbolo}
            disabled={!simbolosComModelo.length}
            onChange={(e) => escolherAtivo(e.target.value)}
          >
            {/*
              SEM PAR, PLACEHOLDER — nunca o primeiro da lista (11/10/2026).
              Um `<select>` sem opcao para o valor `''` mostra o primeiro item
              como se fosse escolha, e era assim que o BTCUSD nascia "fixo".
            */}
            {!simbolo && <option value="">Escolha o par…</option>}
            {!simbolosComModelo.length && (
              <option value={simbolo}>{simbolo || '—'}</option>
            )}
            {/*
              O par JA ESCOLHIDO sempre aparece, mesmo sem modelo. Sem esta
              linha, quem escolheu um par sem modelo veria o campo vazio ao
              recarregar — e o campo estaria mentindo sobre o proprio valor.
            */}
            {simbolo &&
              !simbolosComModelo.includes(simbolo) && (
                <option value={simbolo}>{simbolo} (sem modelo)</option>
              )}
            {simbolosComModelo.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
          {paresFiltrados.length === 300 && (
            <span className="robo-par-recusa">Lista longa: use a busca ou a classe para ver os demais ativos.</span>
          )}
          {totalSemModelo > 0 && (
            <button
              type="button"
              className="btn xs ghost robo-par-ver-todos"
              aria-pressed={mostrarTodos}
              onClick={() => setMostrarTodos((v) => !v)}
              title={
                mostrarTodos
                  ? `Mostrar só os ${simbolos.length - totalSemModelo} pares com modelo treinado`
                  : `Mostrar os ${simbolos.length} ativos da corretora, incluindo os ${totalSemModelo} sem modelo`
              }
            >
              {mostrarTodos
                ? `Só com modelo (${simbolos.length - totalSemModelo})`
                : `Ver todos os ativos (${simbolos.length})`}
            </button>
          )}
        </div>

        <label className="field robo-par-modelo">
          <span>Modelo / período</span>
          <select
            aria-label="Modelo do robo"
            value={modeloId}
            disabled={!visiveis.length}
            onChange={(e) => void escolherModelo(e.target.value)}
          >
            {!modeloId && visiveis.length > 0 && (
              <option value="">Escolha o modelo…</option>
            )}
            {!visiveis.length && (
              <option value="">
                {simbolo
                  ? `Nenhum modelo carregável para ${simbolo}`
                  : 'Escolha o par na lista da operação automática'}
              </option>
            )}
            {visiveis.map((m) => (
              <option key={m.id} value={m.id}>
                {m.timeframe} · edge {pct(m.edge)} · acerto {pct(m.accuracy)}
              </option>
            ))}
          </select>
        </label>
      </div>
      {erroLista ? (
        <p className="hint" role="status">
          {erroLista}
        </p>
      ) : null}
      {recusaModelo ? (
        <p className="hint robo-par-recusa" role="status">
          {recusaModelo}
        </p>
      ) : null}
      {escolhido && (
        <p className="robo-par-nota">
          O motor opera neste modelo quando o automático estiver ligado.
        </p>
      )}
    </div>
  );
}

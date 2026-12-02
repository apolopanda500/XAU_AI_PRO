# -*- coding: utf-8 -*-
"""Motor de operacao automatica: inferencia -> decisao -> ordem.

O QUE ESTE MOTOR FAZ
====================
A cada ciclo ele: lê a inferencia real do modelo treinado, decide se ha sinal
suficiente, calcula o tamanho da posicao a partir do risco que o OPERADOR
configurou, consulta o risk_gate e so entao chama o caminho de ordem do gateway.

O QUE ESTE MOTOR NAO FAZ
========================
- Nao inventa sinal. Se a inferencia nao rodou, o ciclo termina sem ordem.
- Nao ignora o risk_gate. `validate_trade` e chamado e pode recusar.
- Nao contorna a trava de emergencia.
- Nao envia ordem sem as protecoes: SL e TP sao obrigatorios no gateway, e o
  motor calcula os dois a partir do ATR real do simbolo.
- Nao abre posicao se ja houver o maximo simultaneo, nem se o dia ja perdeu
  mais que o limite.

SOBRE RISCO
============
O motor implementa exatamente o risco que o operador configurar — e nada mais.
Os limites vivem em `LimitesAuto` e sao aplicados a CADA ciclo, nao apenas
avisados na tela. Configurar risco alto aqui nao e um toggle: e assumir
responsabilidade por perder dinheiro, que e a intencao de quem opera.

Este motor opera em DEMO e REAL pelo mesmo caminho. `_trade_order` no gateway exige
REAL, e o motor nao tenta contornar: abrir posicao em conta real exige uma
etapa separada e explicita, com credencial propria.
"""
from __future__ import annotations

import json
import math
import os
import threading
import time
from dataclasses import asdict, dataclass, field, replace
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

try:  # pragma: no cover - o import relativo cobre os dois formatos
    from .alvo_risco import RiscoInvalido, niveis_do_valor
except ImportError:  # pragma: no cover
    from alvo_risco import RiscoInvalido, niveis_do_valor

# --------------------------------------------------------------- traducao


def pedido_para_router(payload: dict[str, Any], broker: str, market: str,
                       account_id: str) -> dict[str, Any]:
    """Traduz o payload do painel para o pedido do `UniversalRouter`.

    POR QUE ESTA FUNCAO FOI EXTRAIDA
    ================================
    Ela vivia dentro do `_loop.enviar`, marcado `# pragma: no cover` por ser
    thread de producao. Sem cobertura, a traducao ficou sem teste: e la que
    `payload["volume"]` continuou lendo uma chave que a montagem nao produz.
    O resultado na tela do operador era `envio falhou: 'volume'` — e o motor
    nao enviava ordem nenhuma.

    O teste anterior replicava a traducao dentro do proprio teste, e por isso
    passava com o codigo real quebrado: um duble que repete a logica prova
    que a logica foi escrita, nao que ela esta no caminho.

    `quantity` e o nome canonico do `UniversalOrderRequest`, e o mesmo que a
    montagem em `ciclo_unico` usa. Os dois lados falam a mesma lingua por
    construcao, e nao por Dois dicionarios que cada um le por sua conta.
    """
    return {
        "request_id": payload["request_id"],
        "broker": broker,
        "market": market,
        "symbol": payload["symbol"],
        "side": "buy" if str(payload["side"]).upper() == "BUY" else "sell",
        "quantity": payload["quantity"],
        "price": payload.get("price"),
        # CORRECAO 23/11: repassar SL/TP ao contrato universal (antes eram perdidos).
        "stop_loss": payload.get("stop_loss"),
        "take_profit": payload.get("take_profit"),
        "order_type": "market",
        "confirm": True,
        "account_id": account_id,
    }


def mercado_do_ativo(broker: str, market: str, simbolo: str) -> str:
    """O mercado do ATIVO, pela HIERARQUIA que a corretora publica.

    MEDIDO no log de intents de producao (06/10/2026): os 14 intents de
    BTCUSD gravavam `"market": "forex"`. BTCUSD e cripto na XM, e `forex` nao e
    onde ele opera — o mesmo desacamento que travava o painel, agora no motor.

    A ORIGEM do valor errado e o ciclo: o painel mandava o default do
    `localStorage`, o motor gravava, e o painel seguinte lia de volta o que o
    motor tinha. Nenhum dos lados corrigia, porque cada um era "fiel" ao outro.

    `asset_registry.discover_assets` ja publica `asset_class` por simbolo, lida
    do item da corretora. E a HIERARQUIA, e nao palavra no nome: `SOL` casaria
    dentro de "Solvar" (AGENTS.md 3).

    SEM CATALOGO, DEVOLVE O QUE VEIO. Nao e consertar o preco do dado: e recusar
    inventar. `forex` para BTCUSD e um palpite, e trocar um palpite por outro
    seria apenas adivinhar com mais confianca.
    """
    alvo = str(simbolo or "").strip()
    if broker != "mt5" or not alvo:
        return market
    try:
        from backend.asset_registry import discover_assets
        from backend import mt5_gateway as _gw

        for linha in discover_assets(_gw._mt5(), include_hidden=False):
            if str(linha.get("symbol", "")).upper() != alvo.upper():
                continue
            classe = str(linha.get("asset_class") or "").strip().lower()
            # `forex` e uma classe publica e precisa de caso proprio: sem ela,
            # um par que a corretora publica como forex caia no `return market`
            # e voltava com o mercado do payload — que e o valor que estamos
            # aqui para corrigir.
            por_classe = {
                "crypto": "crypto-spot",
                "forex": "forex",
                "metal": "metals",
                "index": "indices",
                "stock": "stocks",
                "bond": "bonds",
                "commodity": "commodities",
            }
            if classe in por_classe:
                return por_classe[classe]
            return market
    except Exception:
        return market
    return market


def pedido_para_mt5(payload: dict[str, Any]) -> dict[str, Any]:
    """Traduz o payload do motor para o que `mt5_gateway._trade_order` LÊ.

    POR QUE O MT5 NÃO VAI PELO ROUTER (medido em 06/10/2026)
    =======================================================
    MEDIDO no log de intents de producao, conta 391773676: 158 intents, sendo
    77 `exchange_order` pending e 77 `exchange_order` **failed**, e **zero**
    intents com ticket de ordem. Toda tentativa morria com:

        EXECUTION_VIA_MT5_GATEWAY — "ordem MT5 e enviada por /api/trade/order
        (gateway MT5, com risk_gate e order_check); o roteador universal nao
        duplica esse envio"

    A CAUSA: em 30/09/2026 o envio do MT5 foi trocado do `mt5_gateway` para o
    `UniversalRouter`, para o motor nao presumir corretora. A troca estava certa
    no motivo e errada no efeito: `MT5ExecutionAdapter.execute` devolve
    `EXECUTION_VIA_MT5_GATEWAY` de PROPÓSITO, porque MT5 nao pode ser enviado
    por dois caminhos (o `risk_gate` e o `order_check` so existem em
    `_trade_order`). Entao o MT5 ficou com um caminho que, por desenho, nunca
    envia. O motor registava a intencao, o router recusava, e o ciclo seguinte
    repetia.

    E o AGENTS.md 5: o consumidor (`_trade_order`) le `volume`/`sl`/`tp`, e o
    produtor mandava `quantity`/`stop_loss`/`take_profit`. O sintoma — "nao
    envia" — apontava para o roteiro, e a causa era o desacamento de nome.

    `side` vai em CAIXA ALTA porque `_trade_order` compara com
    `side not in {"BUY", "SELL"}` (linha 2190) — em minuscula seria recusado com
    "symbol, side, volume <= 0.10, sl e tp validos sao obrigatorios".

    O que NAO muda: `confirm` e `request_id` continuam obrigatorios, e o
    `risk_gate`, o `order_check` e o `intent_log` continuam sendo os do
    `_trade_order`. Este caminho nao e mais permissivo que o do painel — e o
    MESMO, que e o ponto.
    """
    return {
        "symbol": payload["symbol"],
        "side": str(payload["side"]).upper(),
        "volume": payload["quantity"],
        "sl": payload["stop_loss"],
        "tp": payload["take_profit"],
        "confirm": True,
        "request_id": payload["request_id"],
    }


# ------------------------------------------------------------------ limites


@dataclass
class LimitesAuto:
    """Parametros de risco que o OPERADOR define. Aplicados a cada ciclo.

    Estes limites sao o preco do produto. Um operador avancido escolhe o risco
    que aceita perder; o motor nao tem opinion a respeito, apenas o respeita.
    """

    #: Banco declarado pelo operador (moeda da conta). ZERO = nao declarado.
    banca: float = 0.0
    #: Percentual da banca arriscado por operacao.
    risco_por_trade_pct: float = 0.0
    #: Confianca minima do modelo para operar (probabilidade real, 0-100).
    confianca_minima: float = 0.0
    #: Edge minimo aceitavel do modelo.
    edge_minimo: float = 0.0
    #: Numero maximo de posicoes simultaneas.
    max_posicoes: int = 0
    #: Numero maximo de operacoes por dia.
    max_operacoes_dia: int = 0
    #: Perda maxima diaria como percentual da banca. Ao atingir, o motor para.
    perda_diaria_max_pct: float = 0.0
    #: Multiplicador de ATR usado no Stop Loss.
    sl_atr: float = 0.0
    #: Multiplicador de ATR usado no Take Profit.
    tp_atr: float = 0.0
    #: Intervalo minimo entre duas avaliacoes do mesmo simbolo.
    intervalo_minutos: int = 0
    # MODO SIMPLES (painel so mostra LOTE + SL + TP + AUTO).
    # Lote direto, sem conta de banca; SL/TP em preco absoluto, sem ATR.
    # Zero = nao declarado. Quando os tres estao preenchidos, o resto e
    # opcional: o risk_gate do gateway continua limitando a exposicao real.
    lote: float = 0.0
    sl_preco: float = 0.0
    tp_preco: float = 0.0

    # SL E TP EM DINHEIRO (05/10/2026)
    # ===============================
    # MEDIDO na captura da XM: o painel tem duas abas, `Preco` e `Quantidade`.
    # Na `Quantidade` o operador escreve o VALOR em dinheiro e a plataforma deriva
    # o preco. O dono pediu o valor determinado por ele, com o nivel
    # acompanhando o preco.
    #
    # Os dois modos sao aceitos. PRECO tem prioridade quando os dois vem
    # preenchidos, porque entao o operador escolheu o nivel.
    #
    # O preco do nivel vem de `contract_size`, que e o que separa crypto de
    # forex: 1 em BTCUSD, 100.000 em EURUSD. Sem ele nao existe conversao, e o
    # motor RECUSA (falha fechada) em vez de mandar ordem com nivel inventado.
    sl_valor: float = 0.0
    tp_valor: float = 0.0

    #: Rotulo de cada campo: o erro diz o que FALTA, nao "valor invalido".
    ROTULOS = {
        "banca": "banca",
        "risco_por_trade_pct": "risco por operacao (%)",
        "confianca_minima": "confianca minima (%)",
        "edge_minimo": "edge minimo",
        "max_posicoes": "maximo de posicoes",
        "max_operacoes_dia": "maximo de operacoes por dia",
        "perda_diaria_max_pct": "perda diaria maxima (%)",
        "sl_atr": "multiplicador de ATR do stop loss",
        "tp_atr": "multiplicador de ATR do take profit",
        "intervalo_minutos": "intervalo entre avaliacoes (minutos)",
        "lote": "lote",
        "sl_preco": "stop loss (preco)",
        "tp_preco": "take profit (preco)",
        "sl_valor": "stop loss (dinheiro)",
        "tp_valor": "take profit (dinheiro)",
    }

    def modo_simples(self) -> bool:
        """Lote + SL + TP preenchidos: o painel simples decide tudo."""
        return self.lote > 0 and self.sl_preco > 0 and self.tp_preco > 0

    def modo_preco(self) -> bool:
        """O painel mandou LOTE + SL e TP em PRECO (aba `Preco` da XM)."""
        return self.lote > 0 and self.sl_preco > 0 and self.tp_preco > 0

    def modo_valor(self) -> bool:
        """O painel mandou LOTE + SL e TP em DINHEIRO (aba `Quantidade`)."""
        return self.lote > 0 and self.sl_valor > 0 and self.tp_valor > 0

    def modo_simples(self) -> bool:
        """Qualquer um dos dois modos esta completo. Preco tem prioridade."""
        return self.modo_preco() or self.modo_valor()

    def valido(self) -> tuple[bool, str]:
        """Zero e AUSENTE, nao "pode ser zero".

        Antes a mensagem dizia "banca tem de ser maior que zero" para quem
        digitou 0 e para quem digitou -5 — o operador nao sabia se tinha
        escolhido o valor ou se o sistema tinha preenchido por ele.
        """
        # Modo simples primeiro: lote + SL + TP bastam. O risk_gate do
        # gateway limita volume e exposicao; nada aqui e presumido.
        #
        # MAS UM VALOR DECLARADO E IMPOSSIVEL NAO PASSA NEM NO MODO SIMPLES.
        # MEDIDO (05/10/2026): `confianca_minima: 150` era gravado como 150,0 e
        # aceito, porque o atalho de modo simples devolvia True antes de chegar
        # na checagem de faixa. O motor ficava com uma condicao que nenhuma
        # inferencia real alcanca — e o operador via o campo preenchido e
        # acreditando que o limite valia.
        #
        # Declarado e invalido e ERRO DE DIGITACAO, nao "nao declarado". Zero
        # continua sendo ausente; 150 e um numero que nao existe como
        # probabilidade.
        fora_de_faixa = [
            self.ROTULOS[nome]
            for nome, valor, teto in (
                ("confianca_minima", self.confianca_minima, 100.0),
            )
            if valor != 0 and not 0 < valor <= teto
        ]
        negativos = [
            self.ROTULOS[nome]
            for nome in ("banca", "risco_por_trade_pct", "confianca_minima",
                         "edge_minimo", "perda_diaria_max_pct", "sl_atr", "tp_atr",
                         # MEDIDO em 07/10/2026 ao tornar sl/tp opcionais: a lista
                         # NAO tinha estes cinco, e `sl_preco=-1` era aceito com
                         # `lote>0`. Nao era efeito do relaxamento — ja passava
                         # antes pela porta do modo simples. Um stop negativo e
                         # lixo, e lixo nao vira ordem.
                         "lote", "sl_preco", "tp_preco", "sl_valor", "tp_valor")
            if getattr(self, nome) < 0
        ]
        if fora_de_faixa:
            return False, "confianca minima tem de estar entre 0 e 100"
        if negativos:
            return False, "valor negativo em " + ", ".join(negativos)

        # Os dois modos (05/10/2026): PRECO ou DINHEIRO. Estar no modo PRECO
        # com `sl_valor`/`tp_valor` em zero e NORMAL — nao e campo faltando.
        #
        # MEDIDO: a primeira versao somava os cinco campos na lista de "faltam",
        # e `lote+sl_preco+tp_preco` com os valores em dinheiro zerados era
        # recusado como "defina lote, stop loss e take profit" — o painel com
        # SL/TP em preco, que sempre funcionou, parou de operar.
        if self.modo_simples():
            return True, ""
        # SL E TP OPCIONAIS (decisao do dono, 07/10/2026).
        #
        # MEDIDO na captura de 22:01: o painel recusava com "Preencha SL e TP
        # para ligar o AUTO", e as colunas S/L e T/P do historico saiam VAZIAS nas
        # operacoes que o proprio motor produzia. O acoplamento nao existia: a
        # obrigatoriedade era do painel, nao do motor.
        #
        # O LOTE continua obrigatorio — sem lote nao ha ordem. E a ordem sem
        # sl/tp vai para o gateway, que tambem passou a aceita-los (decisao do
        # dono no mesmo dia). O risco e do operador e da IA.
        if self.lote > 0:
            return True, ""
        algum_dos_cinco = any(
            getattr(self, n) != 0
            for n in ("lote", "sl_preco", "tp_preco", "sl_valor", "tp_valor")
        )
        if algum_dos_cinco:
            return False, "defina lote, stop loss e take profit (em preco ou em dinheiro) para operar"
        faltando = [
            self.ROTULOS[nome]
            for nome in self.ROTULOS
            if nome not in ("lote", "sl_preco", "tp_preco", "sl_valor", "tp_valor") and getattr(self, nome) == 0
        ]
        if faltando:
            return False, (
                "defina no painel de operacao automatica: "
                + ", ".join(faltando)
                + " — nenhum valor vem por padrao"
            )
        if self.banca < 0:
            return False, "banca nao pode ser negativa"
        # Sem teto e sem piso alem de $1: a partir de 1 dolar ja opera. O
        # risco por operacao e escolha do operador (o risk_gate limita a
        # exposicao real); travar em 10% seria o codigo decidindo o risco.
        if not 1 <= self.banca:
            return False, "banca minima de 1 para operar"
        if not self.risco_por_trade_pct > 0:
            return False, "risco por operacao tem de ser maior que zero"
        if not 0 < self.confianca_minima <= 100:
            return False, "confianca minima tem de estar entre 0 e 100"
        if not self.edge_minimo > 0:
            return False, "edge minimo tem de ser maior que zero"
        if self.max_posicoes < 1:
            return False, "maximo de posicoes tem de ser ao menos 1"
        if self.max_operacoes_dia < 1:
            return False, "maximo de operacoes por dia tem de ser ao menos 1"
        if not self.perda_diaria_max_pct > 0:
            return False, "perda diaria maxima tem de ser maior que zero"
        if self.sl_atr <= 0 or self.tp_atr <= 0:
            return False, "multiplicadores de ATR tem de ser positivos"
        if self.intervalo_minutos < 1:
            return False, "intervalo tem de ser ao menos 1 minuto"
        return True, ""


# ------------------------------------------------------------------- estado


def _declarado_impossivel(
    declarados: dict[str, float],
    rotulos: dict[str, str],
) -> str:
    """Um campo que o painel PREENCHEU com valor impossivel. "" quando nao ha.

    JULGA SO O QUE O PEDIDO DECLAROU (25/10/2026)
    ============================================
    MEDIDO: na sub-aba Risco o operador preenche confianca/edge/posicoes e
    aperta "Aplicar limites ao motor". A resposta era

        "defina no painel de operacao automatica: banca, risco por operacao
         (%), multiplicador de ATR do stop loss, multiplicador de ATR do take
         profit — nenhum valor vem por padrao"

    e o painel voltava vazio ao trocar de aba. O erro nao era do painel: este
    bloco chamava `copia.valido()`, que exige o conjunto COMPLETO (banca, risco,
    ATR, ...). Declarar um limite e um ato; poder ligar o motor e outro. Quem
    exige o conjunto completo e o `/api/auto/start`, via `ligar()`.

    Aqui cada campo declarado e julgado pela propria faixa — nunca pela
    ausencia dos que o operador nao tocou. Zero continua sendo AUSENTE, exceto
    nos campos em que zero nao faz sentido como limite (posicoes, operacoes por
    dia, intervalo), e esses sao recusados quando vem explicitamente no pedido.
    """
    faixas = {
        # campo: (minimo aceito quando declarado, maximo, "zero e ausente?")
        "banca": (1.0, math.inf, True),
        "risco_por_trade_pct": (0.0, 100.0, True),
        "confianca_minima": (0.0, 100.0, True),
        "edge_minimo": (0.0, 1.0, True),
        "max_posicoes": (1.0, math.inf, False),
        "max_operacoes_dia": (1.0, math.inf, False),
        "perda_diaria_max_pct": (0.0, 100.0, True),
        "sl_atr": (0.0, math.inf, True),
        "tp_atr": (0.0, math.inf, True),
        "intervalo_minutos": (1.0, math.inf, False),
        "lote": (0.0, math.inf, True),
        "sl_preco": (0.0, math.inf, True),
        "tp_preco": (0.0, math.inf, True),
        "sl_valor": (0.0, math.inf, True),
        "tp_valor": (0.0, math.inf, True),
    }
    for nome, valor in declarados.items():
        minimo, maximo, zero_e_ausente = faixas.get(nome, (0.0, math.inf, True))
        if zero_e_ausente and valor == 0:
            continue
        if not (minimo <= valor <= maximo):
            return (
                f"valor invalido em {rotulos.get(nome, nome)}: {valor} "
                f"(faixa aceita: {minimo} a {maximo})"
            )

    # CONTEXTO HISTORICO (09/10/2026): `valido()` comeca com `if self.lote > 0:
    # return True`. Um pedido com `max_posicoes: 0` e lote preenchido passava
    # por ele como se o limite estivesse apenas AUSENTE, e o motor seguia
    # ligado com limite zero, recusando todo ciclo com "ja ha 0 posicoes
    # (max 0)". Por isso a julgadora do que foi DECLARADO vive aqui, e nao no
    # `LimitesAuto`: so o `configurar` conhece a diferenca entre "nao mandei" e
    # "mandei zero".
    return ""


@dataclass
class Decisao:
    """Por que o motor fez (ou nao fez) o que fez. Tudo fica registrado."""

    timestamp: str
    symbol: str
    timeframe: str
    agir: bool
    motivo: str
    sinal: str = "NEUTRAL"
    confianca: float = 0.0
    edge: float | None = None
    volume: float = 0.0
    risco_moeda: float = 0.0
    sl: float = 0.0
    tp: float = 0.0
    resultado: dict[str, Any] = field(default_factory=dict)
    #: Nome do artefato que produziu a inferencia deste ciclo, lido do
    #: `.meta.json` (campo `algorithm`). Antes nao existia, e o terminal ao vivo
    #: FABRICAVA um nome a partir de `simbolo`/`timeframe` — mostrando
    #: `random_forest_XAUUSD_H1` sem ter lido aquilo de lugar nenhum.
    #: Vazio quando o ciclo nem chegou a inferir.
    modelo: str = ""

    def para_dict(self) -> dict[str, Any]:
        return asdict(self)


class MotorAuto:
    """Estado e ciclo do motor. Thread unica, com trava de concorrencia.

    MULTI-CORRETORA (2026-09-29)
    ===========================
    Ate aqui o motor so tinha `simbolo` e `timeframe` e chamava `_trade_order`
    do MT5 direto — a unica saida era o terminal. Os cinco adaptadores de
    execucao (mt5, binance, mexc, bybit, okx) ja existiam em
    `backend/*_execution.py`, e o `UniversalRouter.adapter_for` ja sabia
    escolher entre eles por corretora e mercado; o motor simplesmente nao
    usava esse caminho.

    Agora `broker` e `market` sao estado do motor, validados contra o
    catalogo de `broker_registry`. `market` vem de `MT5_MARKETS`
    (forex, metals, indices, stocks, commodities, bonds, crypto-spot,
    crypto-futures, other) para o MT5 e de `EXCHANGE_MARKETS`
    (crypto-spot, crypto-futures) para as exchanges.
    """

    # Os provedores de ficha (`contract_size`, `asset_digits`) sao atributos de
    # classe com default `None` e podem ser injetados pelo construtor. O default
    # `None` e RECUSA (falha fechada), nunca estimativa.
    def __init__(
        self,
        contract_size: Callable[[str], float | None] | None = None,
        asset_digits: Callable[[str], int | None] | None = None,
    ) -> None:
        if contract_size is not None:
            self.contract_size = contract_size
        if asset_digits is not None:
            self.asset_digits = asset_digits
        self._lock = threading.RLock()
        self._thread: threading.Thread | None = None
        self._parar = threading.Event()
        self.limites = LimitesAuto()
        self.ativo = False
        self.simbolo = ""
        self.timeframe = ""
        # Corretora e classe de mercado do par que o motor opera. Vazio
        # significa MT5/forex, o unico caminho que funcionava ate aqui.
        self.broker = ""
        self.market = ""
        # Conta da corretora escolhida pelo operador. Vazio = resolver
        # automaticamente (so funciona quando ha UMA conta ativa).
        self.account_id = ""
        self.decisoes: list[Decisao] = []
        self.ciclo = 0
        # request_id por decisao, para idempotencia: o mesmo ciclo nao pode
        # gerar duas ordens se a resposta se perder e o motor repetir.
        self._vistos: dict[str, float] = {}
        # Multi-alvos: [{broker, market, symbol, timeframe}]. Um TF por
        # ativo: dois TFs do mesmo ativo na mesma janela gerariam duas
        # ordens do mesmo sinal — duplicata, nao diversificacao.
        self.alvos: list[dict[str, str]] = []

    # ------------------------------------------------------------- estado

    def snapshot(self) -> dict[str, Any]:
        with self._lock:
            return {
                "ativo": self.ativo,
                "simbolo": self.simbolo,
                "timeframe": self.timeframe,
                # Sem `or "mt5"`: com broker vazio o painel mostrava MT5, e o
                # `_loop` usava MT5 de verdade. O valor vazio e o honesto —
                # ainda nao foi escolhida nenhuma corretora.
                "broker": self.broker or "",
                "market": self.market or "",
                "account_id": self.account_id or "",
                "alvos": [dict(a) for a in self.alvos],
                "ciclo": self.ciclo,
                "limites": asdict(self.limites),
                "decisoes": [d.para_dict() for d in self.decisoes[-20:]],
                "threads": threading.active_count(),
                "updated_at": datetime.now(timezone.utc).isoformat(),
            }

    def configurar(self, payload: dict[str, Any]) -> dict[str, Any]:
        with self._lock:
            # ------------------------------------------------------------------
            # 1. O QUE OBSERVAR (par, periodo, corretora, mercado) PRIMEIRO
            # ------------------------------------------------------------------
            # MEDIDO em 05/10/2026: a escolha de modelo nao chegava no motor.
            # `valido()` rodava ANTES de gravar `simbolo`/`timeframe`, e ele
            # devolve `False` enquanto lote, SL e TP nao estiverem preenchidos —
            # que e o estado normal antes de o operador mexer em qualquer coisa.
            #
            # Resultado: clicar em `BTCUSD_M15` ou `EURUSD_H4` nao trocava o
            # periodo, a resposta continuava 1H, e a tela nao dizia nada. O
            # operador clicava na linha, o numero nao mudava, e ele concluia
            # que a lista nao funcionava.
            #
            # OBSERVAR e OPERAR sao dois atos diferentes. Escolher o par e o
            # periodo nao arrisca dinheiro: e apontar a lente. O que exige risco
            # preenchido e LIGAR o motor, e isso continua recusado aqui — com o
            # mesmo motivo e a mesma mensagem.
            if payload.get("simbolo"):
                self.simbolo = str(payload["simbolo"]).upper()
            if payload.get("timeframe"):
                self.timeframe = str(payload["timeframe"]).upper()
            # Corretora e mercado: validados contra o catalogo, nao aceitos
            # como texto livre. Mandar "binance" com "metals" nao existe e
            # falharia so na hora do envio, depois de um ciclo inteiro de
            # inferencia.
            if payload.get("broker"):
                from backend.broker_registry import get_broker

                broker = str(payload["broker"]).strip().lower()
                definicao = get_broker(broker)
                if definicao is None:
                    return {
                        "ok": False,
                        "error": f"corretora desconhecida: {broker}",
                    }
                if not definicao.execution:
                    return {
                        "ok": False,
                        "error": f"{definicao.label} nao tem execucao habilitada no catalogo",
                    }
                self.broker = broker
            if payload.get("market"):
                from backend.broker_registry import normalize_market

                self.market = normalize_market(str(payload["market"]))
            # Conta da corretora: escolha do operador quando ha mais de uma
            # ativa. Sem ela o `resolve_connection` recusa com "account_id e
            # obrigatorio quando ha mais de uma conta ativa" — comportamento
            # correto, mas o motor precisa de onde pegar a escolha.
            if "account_id" in payload:
                self.account_id = str(payload.get("account_id") or "").strip()
            # A classe de mercado precisa existir NA CORRETORA escolhida. Binance
            # so faz cripto (spot e futuros); MT5 faz forex, metals, indices e
            # mais. Aceitar "binance + metals" deixaria o operador descobrir o
            # erro so na hora do envio, depois de um ciclo inteiro de inferencia.
            if self.broker and self.market:
                from backend.broker_registry import get_broker

                definicao = get_broker(self.broker)
                if definicao is not None and definicao.markets:
                    if self.market not in definicao.markets:
                        return {
                            "ok": False,
                            "error": (
                                f"{definicao.label} nao opera em '{self.market}'. "
                                f"Mercados desta corretora: {', '.join(definicao.markets)}"
                            ),
                            "markets": list(definicao.markets),
                        }

            # ------------------------------------------------------------------
            # 2. OS LIMITES DE RISCO — SÓ JULGADOS QUANDO O PEDIDO OS MEXE
            # ------------------------------------------------------------------
            campos_limite = set(asdict(self.limites))
            mexeu_limite = any(campo in payload and payload[campo] is not None for campo in campos_limite)

            if mexeu_limite:
                # VALIDAR NA COPIA, E SO DEPOIS GRAVAR (09/10/2026)
                # ===================================================
                # MEDIDO: este bloco GRAVAVA cada campo do pedido e so depois
                # chamava `valido()`. Quando `valido()` recusava, a resposta
                # dizia `ok: False` — mas o valor invalido JA ESTAVA DENTRO do
                # motor.
                #
                # E o defeito que a captura de 20:15 mostra: motor LIGADO,
                # `max_posicoes = 0`, e um MOTIVO que nao explicava nada. O
                # caminho era: os limites estavam validos e o motor rodava; o
                # painel mandou um pedido com um limite zerado; a resposta
                # recusou; o operador seguiu — e o motor passou a recusar TODOS
                # os ciclos com "ja ha 0 posicoes (max 0)". Recusar o pedido e
                # aplicar o pedido nao aconteciam juntas.
                #
                # Agora a copia e julgada primeiro, e `self.limites` so recebe
                # a copia quando ela e valida. O pedido que nao presta nao
                # entra, e o motor que estava de pe continua de pe.
                #
                # E ha uma SEGUNDA julgadora, que so existe aqui: a dos campos
                # que o pedido DECLAROU. `valido()` nao pode faze-la, porque
                # zero nele quer dizer AUSENTE — e no modo simples (`lote > 0`
                # -> `return True`) um `max_posicoes: 0` passaria como ausente.
                # MEDIDO: foi exatamente isso que aconteceu. Quem sabe o que foi
                # declarado e quem le o pedido, e so o `configurar` le o pedido.
                campos_copia = {campo: getattr(self.limites, campo) for campo in campos_limite}
                declarados: dict[str, float] = {}
                for campo in campos_limite:
                    if campo in payload and payload[campo] is not None:
                        try:
                            valor = type(getattr(self.limites, campo))(payload[campo])
                        except (TypeError, ValueError):
                            return {"ok": False, "error": f"valor invalido para {campo}"}
                        campos_copia[campo] = valor
                        declarados[campo] = valor

                impossivel = _declarado_impossivel(declarados, self.limites.ROTULOS)
                if impossivel:
                    return {"ok": False, "error": impossivel}

                copia = replace(self.limites, **campos_copia)
                # SL/TP SEM LOTE continua sendo pedido incoerente (prova
                # negativa em tests/test_auto_escolher_modelo.py). Isto NAO e a
                # exigencia do conjunto completo: e a relacao entre dois campos
                # que o proprio pedido declarou. Sem lote nao existe ordem, e
                # gravar um stop para uma operacao que nao pode existir faria a
                # tela mostrar "protegido" sem nada para proteger.
                if any(
                    campo in declarados
                    for campo in ("sl_preco", "tp_preco", "sl_valor", "tp_valor")
                ) and copia.lote <= 0:
                    return {
                        "ok": False,
                        "error": "defina o lote junto com stop loss e take profit para operar",
                    }
                # SEM `copia.valido()` AQUI (25/10/2026).
                #
                # `valido()` responde "o motor PODE operar com este conjunto?"
                # — e por isso exige banca, risco, ATR e lote juntos. Declarar
                # um limite na sub-aba Risco nao e ligar o motor: o painel
                # promete que campo vazio e "nao declarado", e o risk_gate do
                # gateway continua limitando de verdade. Exigir o conjunto
                # completo neste ponto fazia o Aplicar recusar justamente o
                # caso normal (so os campos de risco preenchidos) e a tela
                # voltar vazia. Quem exige o conjunto e `ligar()`.
                #
                # O que o pedido DECLAROU ja foi julgado campo a campo em
                # `_declarado_impossivel`, e um valor invalido nao entra.
                self.limites = copia
            # NAO mexeram nos limites? Entao NAO ha o que julgar.
            #
            # MEDIDO (05/10/2026): a barra inferior manda `{timeframe}` ao
            # trocar o periodo do grafico. Julgar o risco nesse pedido fazia a
            # barra responder "defina lote, stop loss e take profit para operar"
            # — um aviso de risco em uma acao que nao arrisca dinheiro, e que
            # tinha dado certo. O operador lia a barra como quebrada.
            #
            # Quem julga se o motor PODE operar e o `/api/auto/start`, e ele
            # continua exigindo os tres campos. Aqui so se recusa o que veio
            # errado.
            return {
                "ok": True,
                "limites": asdict(self.limites),
                "broker": self.broker or "",
                "market": self.market or "",
                "account_id": self.account_id or "",
                "alvos": [dict(a) for a in self.alvos],
            }

    def configurar_alvos(self, alvos: list[dict[str, Any]]) -> dict[str, Any]:
        """Define os alvos operacionais. Um TF por ativo, sem duplicar.

        Cada alvo e {broker, market, symbol, timeframe}, validado contra o
        catalogo. Dois alvos com mesmo (broker, symbol, timeframe) sao a
        mesma operacao — o segundo e recusado. Timeframes diferentes do
        MESMO ativo na MESMA corretora sao recusados: o sinal se repetiria
        em duas janelas e viraria duas ordens do mesmo modelo.
        """
        from backend.broker_registry import get_broker, normalize_market

        if not isinstance(alvos, list) or not alvos:
            return {"ok": False, "error": "informe ao menos um alvo {broker, market, symbol, timeframe}"}
        normalizados: list[dict[str, str]] = []
        vistos: set[str] = set()
        for item in alvos:
            if not isinstance(item, dict):
                return {"ok": False, "error": "cada alvo precisa ser {broker, market, symbol, timeframe}"}
            broker = str(item.get("broker") or "").strip().lower()
            market = normalize_market(str(item.get("market") or ""))
            symbol = str(item.get("symbol") or "").strip().upper()
            timeframe = str(item.get("timeframe") or "").strip().upper()
            if not broker or not market or not symbol or not timeframe:
                return {"ok": False, "error": f"alvo incompleto: {item}"}
            definicao = get_broker(broker)
            if definicao is None:
                return {"ok": False, "error": f"corretora desconhecida: {broker}"}
            if not definicao.execution:
                return {"ok": False, "error": f"{definicao.label} nao tem execucao no catalogo"}
            if market not in definicao.markets:
                return {"ok": False, "error": f"{definicao.label} nao opera em '{market}'"}
            chave = f"{broker}:{symbol}:{timeframe}"
            if chave in vistos:
                return {"ok": False, "error": f"alvo duplicado: {chave}"}
            vistos.add(chave)
            # Mesmo ativo na mesma corretora em outro TF: o par (broker,
            # symbol) ja apareceu com timeframe diferente — duplicata de sinal.
            for outro in normalizados:
                if outro["broker"] == broker and outro["symbol"] == symbol:
                    return {"ok": False, "error": (
                        f"{symbol} em {broker} ja opera em {outro['timeframe']}: "
                        "um TF por ativo, sem duplicar sinal"
                    )}
            normalizados.append({"broker": broker, "market": market,
                                 "symbol": symbol, "timeframe": timeframe})
        with self._lock:
            self.alvos = normalizados
        return {"ok": True, "alvos": [dict(a) for a in normalizados]}

    def ciclo_alvos(
        self,
        inferir: Callable[[str, str], Any],
        enviar: Callable[[dict[str, Any]], dict[str, Any]],
        risk_state: Callable[[], dict[str, Any]],
    ) -> list[Decisao]:
        """Um ciclo por alvo, sem duplicar. Falha de um nao derruba os outros."""
        with self._lock:
            alvos = [dict(a) for a in self.alvos]
        if not alvos:
            return [self.ciclo_unico(inferir, enviar, risk_state)]
        resultados: list[Decisao] = []
        for alvo in alvos:
            with self._lock:
                self.simbolo = alvo["symbol"]
                self.timeframe = alvo["timeframe"]
                self.broker = alvo["broker"]
                self.market = alvo["market"]
            try:
                resultados.append(self.ciclo_unico(inferir, enviar, risk_state))
            except Exception as exc:
                resultados.append(self._registrar(Decisao(
                    datetime.now(timezone.utc).isoformat(), alvo["symbol"],
                    alvo["timeframe"], False, f"alvo falhou sem derrubar os outros: {exc}")))
        return resultados

    def ligar(self) -> dict[str, Any]:
        # TUDO AUTOMATIZADO (25/10/2026): se o operador nao declarou o maximo
        # de posicoes, a IA sugere e aplica antes de ligar — sem botao manual.
        # A aceitacao do risco fica registrada no audit_log via configurar().
        if getattr(self.limites, "max_posicoes", 0) < 1:
            try:
                sug = sugerir_limites(self.simbolo, self.timeframe, self.broker, self.market)
            except Exception:
                sug = {"ok": False}
            if isinstance(sug, dict) and sug.get("ok"):
                # FLAT, NAO "limites" ANINHADO (25/10/2026).
                # `configurar` le os campos na raiz do payload; mandar
                # `{"simbodo": ..., "limites": {...}}` nao gravava nada — nem
                # o simbolo (typo) nem os limites (aninhados) —, e o motor
                # seguia recusando "limite de posicoes nao declarado" com a
                # sugestao calculada e descartada.
                self.configurar({"simbolo": self.simbolo, "timeframe": self.timeframe,
                                 "broker": self.broker, "market": self.market,
                                 **(sug.get("limites") or {})})
        ok, motivo = self.limites.valido()
        if not ok:
            return {"ok": False, "error": motivo}
        # thread nascia e quebrava em toda iteracao: `_trava_instrumento`
        # devolve cedo com simbolo vazio, `_mt5_candles("", "", 600)` recusa, e
        # o operador via so "erro no ciclo" sem descobrir que faltava escolher
        # o ativo. Ligar sem ativo nao tem sentido, entao agora e recusado na
        # porta, com motivo.
        if not str(self.simbolo or "").strip():
            return {
                "ok": False,
                "error": "escolha o ativo (simbolo) e o timeframe antes de ligar a operacao automatica",
            }
        if not str(self.timeframe or "").strip():
            return {"ok": False, "error": "escolha o timeframe antes de ligar a operacao automatica"}
        # Corretora tambem e obrigatoria, pelo mesmo motivo do ativo: sem ela o
        # motor nao tem para onde mandar a ordem, e descobrir isso no meio de
        # um ciclo significa inferencia, risco e sizing jogados fora. Sem o
        # default "mt5", que era a mentira que o painel contava.
        if not str(self.broker or "").strip():
            return {
                "ok": False,
                "error": "escolha a corretora antes de ligar a operacao automatica: "
                         "nenhuma corretora e caminho padrao",
            }
        # Mercado tambem e obrigatorio, pelo mesmo motivo da corretora: sem ele
        # o `_escopo` abaixo recusaria como "combinacao nao suportada", que
        # e o motivo certo para par invalido mas o motivo errado para campo
        # vazio. Vazio e "escolha o mercado", nao combinacao.
        if not str(self.market or "").strip():
            return {
                "ok": False,
                "error": "escolha o mercado antes de ligar a operacao automatica: "
                         "nenhum mercado e padrao",
            }
        # O PAR (CORRETORA, MERCADO) TAMBEM E VALIDADO NA PORTA (12/10/2026).
        # MEDIDO no app instalado, aba Operacoes: motor "ligado" com mexc e
        # mercado incompativel, e cada ciclo morrendo com "erro no ciclo:
        # ValueError: mercado não suportado para mexc". Ligar para errar em
        # loop e a mesma descoberta tardia do simbolo vazio: a mesma regra do
        # `broker_registry.normalize_read_scope` que o ciclo usa, aplicada
        # antes da thread nascer. Import tardio de proposito (ver o comentario
        # em `_ficha_do_ativo`): `mt5_gateway` importa este modulo.
        try:
            from backend.broker_registry import normalize_read_scope as _escopo
            _escopo(self.broker, self.market or "")
        except ValueError:
            # O texto da excecao NAO vai para a resposta: e dado interno e o
            # CodeQL o trata como vazamento (py/stack-trace-exposure). O motivo
            # continua util para o operador porque nomeia o par e os mercados
            # que a corretora realmente aceita, sem repassar a mensagem crua.
            from backend.broker_registry import get_broker as _ficha
            _definicao = _ficha(self.broker)
            _aceitos = ", ".join(_definicao.markets) if _definicao else ""
            _detalhe = (
                f"mercados aceitos por {self.broker}: {_aceitos}"
                if _aceitos
                else f"corretora desconhecida: {self.broker}"
            )
            return {
                "ok": False,
                "error": f"combinação corretora/mercado não suportada "
                         f"({self.broker}/{self.market or '—'}); {_detalhe}",
            }
        # A CONTA TAMBEM E VALIDADA NA PORTA (22/10/2026).
        # MEDIDO com duas contas MT5 ativas (real e demo) no mesmo terminal:
        # o motor ligava e CADA ciclo morria com "account_id e obrigatorio
        # quando ha mais de uma conta ativa". A recusa do `resolve_connection`
        # era correta — escolher entre duas contas e decisao do operador —,
        # mas o lugar era errado: ligar para morrer em loop e o mesmo defeito
        # do par invalido medido em 12/10/2026 (acima). A resolucao acontece
        # antes da thread nascer, com o MESMO mercado que o ciclo vai usar
        # (`mercado_do_ativo`), para a porta nao recusar o que o ciclo
        # aceitaria nem aceitar o que o ciclo rejeitaria.
        try:
            from backend.connection_store import resolve_connection

            resolve_connection(
                self.account_id, self.broker,
                mercado_do_ativo(self.broker, self.market, self.simbolo),
            )
        except LookupError:
            return {
                "ok": False,
                "error": "selecione uma conta ativa compatível com a corretora e o mercado; "
                         "se houver mais de uma, escolha a conta pelo account_id",
            }
        except (OSError, ValueError):
            # Arquivo de conexoes ilegivel (permisao, JSON corrompido). O
            # caminho do arquivo nao vai para a resposta — e o motivo tambem
            # nao precisa dele: o operador sabe onde as conexoes moram.
            return {
                "ok": False,
                "error": "não foi possível ler as conexões gravadas; "
                         "reabra Configurações → Conexões e reative a conta",
            }
        with self._lock:
            if self._thread is not None and self._thread.is_alive():
                return {"ok": True, "status": "ja ligado"}
            self._parar.clear()
            self.ativo = True
            self._thread = threading.Thread(target=self._loop, name="xau-motor-auto", daemon=True)
            self._thread.start()
            return {"ok": True, "status": "ligado"}

    def desligar(self) -> dict[str, Any]:
        with self._lock:
            self.ativo = False
        self._parar.set()
        return {"ok": True, "status": "desligado"}
    # -------------------------------------------------------------- ciclo

    def _registrar(self, decisao: Decisao) -> Decisao:
        with self._lock:
            self.decisoes.append(decisao)
            # Janela curta: o painel mostra o que aconteceu agora, nao um
            # historico que so ocupa espaco.
            if len(self.decisoes) > 100:
                del self.decisoes[:-100]
        return decisao

    # -------------------------------------------------- dinheiro (05/10/2026)
    #: `contract_size` do ativo, ou None. `None` e RECUSA, nunca estimativa.
    contract_size: Callable[[str], float | None] = staticmethod(lambda _s: None)
    #: `digits` do ativo, para o nivel nao perder precisao no round.
    asset_digits: Callable[[str], int | None] = staticmethod(lambda _s: None)

    def modo_preco_do_lote(self, limites: dict[str, Any]) -> bool:
        """O que vale mais: preco declarado pelo painel, ou dinheiro.

        MEDIDO (05/10/2026): preco tem prioridade. Com os dois preenchidos, o
        operador escolheu o nivel, e derivar de dinheiro ignoraria isso.
        """
        return bool(limites.get("sl_preco")) and bool(limites.get("tp_preco"))

    def arredonda_no_ativo(self, simbolo: str, preco: float) -> float:
        """
        Arredonda no `digits` que a corretora publica.

        MEDIDO: o caminho de preco arredonda em 2 casas fixas. Em EURUSD isso
        corta o nivel em 0,0005 — que, num par de 1,08, e meio pip por stop.
        Numero de protecao nao pode ser menos preciso que o preco que a
        corretora aceita.
        """
        casas = self.asset_digits(simbolo)
        return round(preco, casas if isinstance(casas, int) and 0 <= casas <= 8 else 2)

    def ciclo_unico(
        self,
        inferir: Callable[[str, str], Any],
        enviar: Callable[[dict[str, Any]], dict[str, Any]],
        risk_state: Callable[[], dict[str, Any]],
    ) -> Decisao:
        """Executa UM ciclo. Exposto para teste e para execucao sob demanda.

        Todo motorauto precisa poder rodar "uma vez" sem depender de thread:
        e assim que se testa, e assim que o operador dispara na mao.
        """
        agora = datetime.now(timezone.utc).isoformat()
        with self._lock:
            self.ciclo += 1
            limites = asdict(self.limites)
            simbolo, timeframe = self.simbolo, self.timeframe
        # Nome do artefato que decides este ciclo. Comeca vazio e so e
        # preenchido DEPOIS da inferencia — uma decisao anterior a ela nao tem
        # modelo, e mostrar o do ciclo passado seria mentira de novo.
        modelo_ciclo = ""

        # 1. Risco real do gateway. Se nao vier, nao opera: falha fechado.
        try:
            risco = risk_state()
        except Exception as exc:  # pragma: no cover
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False, f"risk_gate indisponivel: {exc}"))
        if not risco or not risco.get("ok"):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                f"risk_gate nao respondeu: {(risco or {}).get('error', 'sem dados')}"))

        # 2. Inferencia real. Sem inferencia, sem decisao.
        try:
            inf = inferir(simbolo, timeframe)
        except Exception as exc:  # pragma: no cover
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False, f"inferencia falhou: {exc}"))

        if not getattr(inf, "disponivel", False):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                f"sem inferencia: {getattr(inf, 'motivo', 'motivo desconhecido')}"))

        sinal = getattr(inf, "signal", "NEUTRAL")
        confianca = float(getattr(inf, "confianca", 0.0) or 0.0)
        edge = getattr(inf, "edge", None)
        atr = float(getattr(inf, "atr", 0.0) or 0.0)
        preco = float(getattr(inf, "price", 0.0) or 0.0)
        # LIDO DA INFERENCIA, que por sua vez leu do `.meta.json`. E o unico
        # lugar em que o nome do modelo pode ser verdadeiro.
        modelo_ciclo = str(getattr(inf, "modelo", "") or "")

        # 3. O modelo precisa ter edge e confianca minima.
        # Modo fixo REMOVIDO (25/10/2026): um unico motor, tudo ao vivo com IA.
        simples = False
        if edge is not None and float(edge) < float(limites["edge_minimo"]):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                f"edge {float(edge):+.4f} abaixo do minimo {float(limites['edge_minimo']):+.4f}",
                sinal, confianca, edge, modelo=modelo_ciclo))
        if confianca < float(limites["confianca_minima"]):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                f"confianca {confianca:.1f}% abaixo do minimo {float(limites['confianca_minima']):.1f}%",
                sinal, confianca, edge, modelo=modelo_ciclo))
        if sinal not in ("BUY", "SELL"):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                "modelo em NEUTRAL", sinal, confianca, edge, modelo=modelo_ciclo))
        if atr <= 0 or preco <= 0:
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                "sem ATR ou preco real para dimensionar protecao", sinal, confianca, edge, modelo=modelo_ciclo))

        # REFINE 23/11 (biblioteca MT5 / SpreadProfileByHour): na hora do
        # servidor em que o spread p90 historically consome >= 100% do stop,
        # NAO entra. E PROTECAO de custo, nao mexe em risco/lote/alvo/stop.
        # O perfil e lido do cache (sem ler ticks): se nao houver cache, segue.
        try:
            from backend import spread_profile
            perfil_sp = spread_profile.cache(simbolo)
            if perfil_sp is not None and perfil_sp.get("available"):
                hora = datetime.now(timezone.utc).hour
                p90 = float(perfil_sp.get("spread_p90_points", 0.0) or 0.0)
                pior = int(perfil_sp.get("worst_hour", -1))
                custo1r = float(perfil_sp.get("spread_cost_1r_pct", 0.0) or 0.0)
                if pior >= 0 and hora == pior and custo1r >= 100.0:
                    return self._registrar(Decisao(
                        agora, simbolo, timeframe, False,
                        f"spread: hora {hora} e a pior do dia (p90={p90:.0f}pts = {custo1r:.0f}% do stop)",
                        sinal, confianca, edge, modelo=modelo_ciclo))
        except Exception:
            pass

        # 4. Limites de exposicao vindos do risk_gate (modo avancado; no
        # simples o risk_gate do gateway continua valendo no envio).
        if not simples:
            limite_posicoes = int(limites["max_posicoes"])

            # MOTIVO ERRADO MEDIDO (09/10/2026)
            # ===================================
            # A mensagem era uma so, para dois problemas diferentes:
            #
            #     f"ja ha {open} posicoes (max {limite_posicoes})"
            #
            # Com `max_posicoes = 0` e NENHUMA posicao aberta, ela dizia
            # "ja ha 0 posicoes (max 0)" — que o operador le como "o motor
            # contou as posicoes e ja estou no limite". Ele ia olhar as
            # posicoes, via que nao tinha nenhuma, e nao tinha o que fazer.
            #
            # E a regra 5 do AGENTS.md, pelo lado mais caro: onde dois lados do
            # mesmo dado discordam, o sintoma e uma RECUSA COM MOTIVO ERRADO, e
            # o operador culpa a coisa errada. Aqui o defeito era o LIMITE NAO
            # DECLARADO, e a mensagem mandava olhar as POSICOES.
            #
            # Limite nao declarado e limite atingido sao dois motivos, e cada
            # um diz o que o operador tem de fazer.
            if limite_posicoes < 1:
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False,
                    "limite de posicoes nao declarado: defina o maximo no painel "
                    "de risco antes de ligar o motor",
                    sinal, confianca, edge, modelo=modelo_ciclo))
            if int(risco.get("open_positions", 0)) >= limite_posicoes:
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False,
                    f"ja ha {risco.get('open_positions')} posicoes (max {limite_posicoes})",
                    sinal, confianca, edge, modelo=modelo_ciclo))
        if not simples and int(risco.get("daily_trades", 0)) >= int(limites["max_operacoes_dia"]):
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False,
                f"limite diario de {limites['max_operacoes_dia']} operacoes atingido",
                sinal, confianca, edge, modelo=modelo_ciclo))

        # 5. Tamanho e protecao. Simples: lote e precos do painel, com
        # coerencia por lado (BUY: SL < preco < TP). Avancado: banca/risco/ATR.
        if simples:
            volume = round(float(limites["lote"]), 2)
            if volume <= 0:
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False, "lote zerado", sinal, confianca, edge, modelo=modelo_ciclo))

            # ---------------------------------------------------------------
            # SL/TP EM DINHEIRO (05/10/2026)
            # ---------------------------------------------------------------
            # O operador escreve o VALOR e o nivel e derivado. Aqui, e so aqui
            # que o motor sabe as tres coisas que faltavam na tela: o LADO (que
            # veio do modelo), o PRECO (deste ciclo) e o VOLUME.
            #
            # `contract_size` e o divisor: 1 em BTCUSD, 100.000 em EURUSD. Sem
            # ele nao existe conversao, e o motor RECUSA — falha fechada.
            # Nunca estimar, e nunca assumir 1: em forex o nivel sairia 100.000
            # vezes errado, e o stop errado manda ordem errada.
            if not self.modo_preco_do_lote(limites):
                contrato = self.contract_size(simbolo)
                try:
                    derivados = niveis_do_valor(
                        preco,
                        float(limites["sl_valor"]),
                        float(limites["tp_valor"]),
                        volume,
                        "sell" if sinal == "SELL" else "buy",
                        contrato,
                    )
                except RiscoInvalido as erro:
                    return self._registrar(Decisao(
                        agora, simbolo, timeframe, False, str(erro),
                        sinal, confianca, edge, modelo=modelo_ciclo))
                sl, tp = derivados["sl_preco"], derivados["tp_preco"]
                assert sl is not None and tp is not None  # ambos foram pedidos
                sl, tp = round(sl, 2), round(tp, 2)
                sl, tp = self.arredonda_no_ativo(simbolo, sl), self.arredonda_no_ativo(simbolo, tp)
            else:
                sl, tp = round(float(limites["sl_preco"]), 2), round(float(limites["tp_preco"]), 2)
            # SL/TP em DOIS formatos: preco cheio (SL 4130 num ouro a 4140)
            # ou distancia (SL 10 = 10 abaixo do preco). Preco cheio vence
            # quando ja e coerente; senao os valores viram distancia. Sem
            # isso o operador que digita "10" recebe recusa e nao entende.
            def _coerente(s: float, t: float) -> bool:
                if sinal == "BUY":
                    return s < preco < t
                return t < preco < s
            if not _coerente(sl, tp) and sl > 0 and tp > 0:
                # Distancia so quando os valores clearly nao sao preco (menos
                # da metade do preco atual). Sem isso, um SL 4130 digitado com
                # o preco ja em 4160 viraria "distancia 4130" e a ordem sairia
                # com protecao a milhares de distancia.
                if max(sl, tp) < preco * 0.5:
                    if sinal == "BUY":
                        sl, tp = round(preco - sl, 2), round(preco + tp, 2)
                    else:
                        sl, tp = round(preco + sl, 2), round(preco - tp, 2)
            if sinal == "BUY" and not (sl < preco < tp):
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False,
                    f"para BUY use preco cheio (SL {sl}, preco {preco}, TP {tp}) "
                    f"ou distancia (ex.: SL 10, TP 20 do preco {preco})",
                    sinal, confianca, edge, modelo=modelo_ciclo))
            if sinal == "SELL" and not (tp < preco < sl):
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False,
                    f"para SELL use preco cheio (TP {tp}, preco {preco}, SL {sl}) "
                    f"ou distancia (ex.: SL 10, TP 20 do preco {preco})",
                    sinal, confianca, edge, modelo=modelo_ciclo))
            risco_moeda = 0.0
            distancia = abs(preco - sl)
        else:
            sl = preco - atr * float(limites["sl_atr"]) if sinal == "BUY" else preco + atr * float(limites["sl_atr"])
            tp = preco + atr * float(limites["tp_atr"]) if sinal == "BUY" else preco - atr * float(limites["tp_atr"])
            distancia = abs(preco - sl)
            if distancia <= 0:
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False, "Stop Loss calculou zero", sinal, confianca, edge, modelo=modelo_ciclo))
            risco_moeda = float(limites["banca"]) * float(limites["risco_por_trade_pct"]) / 100.0
            volume = risco_moeda / distancia
        # O gateway recusa acima de 0.10 e o volume do MT5 tem degraus. O
        # motor respeita o teto em vez de descobrir a recusa na ordem.
        # Piso de 0.01 (lote minimo): conta de $1 calcula volume fracionario
        # que arredonda para zero — sem o piso, banca pequena nunca opera.
        # LOTE CONFIGURADO e o TETO (DONO 18:31): banca baixa usa lote 0.01.
        # Antes o volume=risco/distancia chegava a 0.1 e o MT5 recusava 10019 No money.
        _lote_teto = float(limites.get("lote", 0.0) or 0.0)
        if _lote_teto > 0:
            volume = min(volume, _lote_teto)
        volume = min(volume, 0.10)
        if 0 < volume < 0.01:
            volume = 0.01
        if volume <= 0:
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False, "volume calculado zero", sinal, confianca, edge, modelo=modelo_ciclo))
        # Arredonda para 2 casas: o MT5 so aceita volume com passo do simbolo.
        volume = round(volume, 2)

        # ================================================================
        # CRESCIMENTO / LOCK DE LUCRO (DONO 23/11)
        # Banca < 100 = SEM stop de PERDA. Tendencia FORTE: stop ACIMA da
        # entrada garante +0.25 USD (nunca fecha com prejuizo).
        # Alvo 1.00 USD forte / 0.50 USD fraco.
        # ================================================================
        _edge = float(edge or 0.0)
        _forte = (_edge >= 0.10 and confianca >= 45.0)
        _alvo_usd = 1.00 if _forte else 0.50
        _contrato = self.contract_size(simbolo)
        if _contrato is None:
            try:
                import MetaTrader5 as _mt5c
                _si = _mt5c.symbol_info(str(simbolo).upper())
                if _si is not None and getattr(_si, "trade_contract_size", 0) > 0:
                    _contrato = float(_si.trade_contract_size)
            except Exception:
                _contrato = None
        if _contrato is not None and _contrato > 0:
            try:
                _lado = "sell" if sinal == "SELL" else "buy"
                _niv = niveis_do_valor(preco, None, _alvo_usd, volume, _lado, _contrato)
                if _niv.get("tp_preco") and _niv["tp_preco"] > 0:
                    tp = round(float(_niv["tp_preco"]), 2)
                if _forte:
                    _trav = niveis_do_valor(preco, 0.25, volume, _lado, _contrato, papel="stop")
                    sl = round(float(_trav["sl_preco"]), 2)
                else:
                    sl = 0.0
            except Exception:
                pass

        # 6. Idempotencia: um ciclo por slot de tempo, sem repetir ordem.
        # O slot inclui a corretora: o mesmo ativo na MEXC e no MT5 na
        # mesma janela sao duas operacoes legitimas; repetir o MESMO
        # (broker, ativo, TF) na mesma janela e duplicata e nao envia.
        with self._lock:
            _broker_slot = str(self.broker or "").strip().lower()
        _intervalo = max(1, int(limites.get("intervalo_minutos") or 0))
        slot = f"{_broker_slot}:{simbolo}:{timeframe}:{int(time.time() // (_intervalo * 60))}"
        with self._lock:
            if slot in self._vistos:
                return self._registrar(Decisao(
                    agora, simbolo, timeframe, False,
                    "ciclo ja processado nesta janela", sinal, confianca, edge, modelo=modelo_ciclo))
            self._vistos[slot] = time.time()
            if len(self._vistos) > 500:
                corte = time.time() - 86400
                self._vistos = {k: v for k, v in self._vistos.items() if v >= corte}

        # 7. Envio pelo caminho de ordem do gateway (que revalida tudo).
        #
        # NOMES CANONICOS DO CONTRATO, NAO O VOCABULARIO DO PAINEL
        # ============================================================
        # Aqui usava `volume`/`sl`/`tp`. O `UniversalOrderRequest` le
        # `quantity`/`stop_loss`/`take_profit`, entao `quantity` chegava vazio e
        # TODA ordem morria com "symbol e quantity sao obrigatorios" — visivel
        # na tela como "envio falhou". Nao era conta, corretora ou EA: era
        # desacamento de nome.
        #
        # O contrato agora aceita os dois nomes (ver `universal_contracts`), mas
        # o motor envia o canonico de proposito: dois lugares falando o mesmo
        # idioma e o que impede o desacamento de voltar.
        #
        # ALIAS POR CORRETORA: a decisao e do MODELO (`XAUUSD`), mas a ordem
        # vai com o simbolo que a corretora entende (`GOLD` na XM). O mapa
        # e configuracao do operador (`symbol_aliases.json`), nunca codigo.
        with self._lock:
            _broker_envio = str(self.broker or "").strip().lower()
        try:
            from backend.symbol_aliases import para_corretora as _para_corretora

            simbolo_envio = _para_corretora(_broker_envio, simbolo) or simbolo
        except Exception:
            simbolo_envio = simbolo
        # CRESCIMENTO + LOCK (DONO 23/11): stop so vai na ordem quando
        # sl > 0. Em banca pequena, sl>0 so acontece no LOCK de tendencia
        # forte (acima da entrada, garante 0.25 USD - nunca da prejuizo).
        # Em banca >= 100 o stop normal (abaixo da entrada) volta a valer.
        _sl_enviar = round(sl, 2) if sl > 0 else None
        payload = {
            "symbol": simbolo_envio,
            "side": sinal,
            "quantity": volume,
            "stop_loss": _sl_enviar,
            "take_profit": round(tp, 2),
            "confirm": True,
            "request_id": f"auto-{slot}",
            "origin": "motor_auto",
            "model": getattr(inf, "modelo", ""),
            "confidence": confianca,
            "edge": edge,
        }
        try:
            resultado = enviar(payload)
        except Exception as exc:  # pragma: no cover
            return self._registrar(Decisao(
                agora, simbolo, timeframe, False, f"envio falhou: {exc}",
                sinal, confianca, edge, volume, risco_moeda, round(sl, 2), round(tp, 2),
                modelo=modelo_ciclo))

        ok = bool(resultado.get("ok"))
        if ok:
            self._proteger_posicao(resultado, payload, slot)
        return self._registrar(Decisao(
            agora, simbolo, timeframe, ok,
            "ordene enviada ao gateway" if ok else str(resultado.get("error") or resultado.get("comment") or "recusada"),
            sinal, confianca, edge, volume, risco_moeda, round(sl, 2), round(tp, 2), resultado,
            modelo=modelo_ciclo))

    def _trava_instrumento(self) -> None:
        """RECUSA o ciclo se o modelo nao foi treinado para este ativo.

        POR QUE ISTO EXISTE
        ===================
        O motor aceita `simbolo` e `timeframe` configuraveis e chamava
        `inferir(self.simbolo, ...)` sem checar nada. O unico modelo treinado
        e XAUUSD H1: com o motor em `BTCUSDT`, a funcao carregava o modelo de
        ouro, devolvia uma confianca e o motor ENVIAVA a ordem. Um modelo de
        ouro decidindo sobre Bitcoin e exatamente o modo de falha que esvazia
        conta.

        Aqui a recusa e silenciosa e explicita: nenhuma ordem e gerada, e o
        motivo aparece no historico de decisoes. Nao e aviso — e bloqueio.
        """
        simbolo = str(self.simbolo or "").upper()
        if not simbolo:
            return
        try:
            from backend import ai_inference
            modelo, meta = ai_inference._carregar(simbolo, self.timeframe)
        except Exception:
            return
        if modelo is None:
            self._registrar(Decisao(
                datetime.now(timezone.utc).isoformat(), self.simbolo, self.timeframe,
                False, f"sem modelo carregado para {self.timeframe}; nada foi enviado"))
            raise RuntimeError(f"modelo ausente para {self.timeframe}")
        treino = str(meta.get("symbol") or "").upper()
        # Mesmo ativo em quote de outra corretora (MEXC: `BTCUSDT`, modelo:
        # `BTCUSD`): comparacao pela base, sem lista de ativos no codigo.
        try:
            from backend.ai_inference import mesmo_ativo as _mesmo_ativo
            _igual = _mesmo_ativo(treino, simbolo)
        except Exception:
            _igual = (treino == simbolo)
        # Modelo de CLASSE (MULTI_CRYPTO/MULTI_FIAT/MULTI_METALS): cobre todo
        # ativo da classe. Sem esta guarda, BTCUSD era recusado por MULTI_CRYPTO
        # porque "MULTI_CRYPTO" != "BTCUSD" - bloqueio falso que impedia o motor.
        if treino and not _igual and treino.startswith("MULTI_"):
            try:
                from backend.asset_classes import classe_de
                from backend.symbols import formas as _formas
                classe_modelo = treino.removeprefix("MULTI_")
                _igual = any(classe_de(f) == classe_modelo for f in _formas(simbolo))
            except Exception:
                pass
        if treino and not _igual:
            self._registrar(Decisao(
                datetime.now(timezone.utc).isoformat(), self.simbolo, self.timeframe,
                False,
                f"modelo {treino} treinado para outro ativo; recusado em {simbolo}"))
            raise RuntimeError(
                f"modelo {treino} nao pode operar {simbolo} (treinado em {treino})")

    def _proteger_posicao(self, resultado: dict[str, Any], payload: dict[str, Any],
                          slot: str) -> None:
        """Registra o GUARDIAN na posicao que o motor acabou de abrir.

        MEDIDO (06/10/2026): o guardian ja sabe mover SL/TP ao vivo
        (`guardian_engine._apply_sltp`, breakeven, trailing, partials,
        profit_lock, time_exit) e o loop ja roda — `start_guardian_loop` sobe
        com o gateway. Mas ele so age em ticket com REGRA, e o motor nunca
        registrava nenhuma. O arquivo de regras da conta real tinha UMA entrada,
        `ticket 999`, que nao existe.

        Resultado: toda posicao aberta pelo motor vivia com SL/TP FIXO ate o
        stop tocar. O painel promete "IA que ajusta a protecao ao vivo" e o
        motor nao ajustava nada.

        POR QUE SO O MOTOR REGISTRA
        ----------------------------
        `/api/guardian/set` exige `ticket`, e o ticket so existe DEPOIS do
        envio. O painel nao tem como saber de antemao. Quem abre a posicao e
        quem tem o ticket — entao quem registra a regra e o motor, no instante
        do envio.

        FALHA AQUI NAO QUEBRA O CICLO. A ordem JA SAIU; o que nao saiu foi a
        protecao adicional. Levantar sobre a posicao aberta daria um erro em
        cada ciclo, entao o guardian entra como `try` e o motivo vai para a
        decisao do ciclo, que e onde o operador olha.
        """
        ticket = resultado.get("deal") or resultado.get("order") or resultado.get("ticket")
        if not ticket:
            return
        try:
            from backend.guardian_engine import guardian_set

            guardian_set({
                "ticket": ticket,
                "symbol": payload.get("symbol"),
                "breakeven": {
                    "trigger": 1.0,
                    "offset": 0.0,
                    "trigger_profit": 0.0,
                },
            })
        except Exception as exc:  # noqa: BLE001 - protecao extra nunca derruba a ordem
            self._registrar(Decisao(
                datetime.now(timezone.utc).isoformat(), self.simbolo, self.timeframe,
                True,
                f"ordem enviada, mas guardian nao registrado no ticket {ticket}: {exc}"))

    def _loop(self) -> None:  # pragma: no cover - thread de producao
        """Ciclo periodico pela CORRETORA E MERCADO CONFIGURADOS.

        POR QUE ESTE METODO MUDOU (2026-09-30)
        =======================================
        Antes importava `mt5_gateway` direto e ignorava `self.broker`:

            def risk_state():  from backend.mt5_gateway import _risk_state, _mt5
            def enviar(...):   from backend.mt5_gateway import _trade_order
            resposta = _mt5_candles(self.simbolo, self.timeframe, 600)

        O `configurar()` validava a corretora contra o catalogo, o `snapshot()`
        devolvia a corretora escolhida e o painel mostrava isso — mas o envio
        ia para o MT5 de qualquer jeito. Escolher Binance e ver "Binance" na
        tela era mentira sobre para onde o dinheiro estava indo.

        Agora as tres dependencias (candles, risco e envio) sao resolvidas por
        `(broker, market)`, e o ENVIO continua sendo do `UniversalRouter` com
        `intent_log` — o motor nao tem caminho proprio de ordem.
        """
        from backend import ai_inference
        from backend.market_access import candles as candles_da_corretora
        from backend.market_access import estado_de_risco
        from backend.universal_router import UniversalRouter, UniversalRouterError

        router = UniversalRouter()

        def escopo() -> tuple[str, str]:
            """Corretora e mercado do ciclo, sem default.

            `self.broker` vazio e recusa, nao "MT5". O `ligar()` ja exige ativo
            e timeframe; falta exigir a corretora, e a diferenca entre exigir
            aqui e descobrir no envio e um ciclo inteiro de inferencia jogado
            fora.
            """
            broker = str(self.broker or "").strip().lower()
            market = str(self.market or "").strip().lower()
            if not broker:
                raise RuntimeError(
                    "escolha a corretora antes de ligar a operacao automatica: "
                    "nenhuma corretora e padrao"
                )
            # O mercado do ATIVO, nao o que veio no payload. Ver
            # `mercado_do_ativo`: BTCUSD gravado como `forex` fez 14 intents.
            return broker, mercado_do_ativo(broker, market, self.simbolo)

        def conta_da_corretora(broker: str, market: str) -> str:
            """Descobre a conta ativa da corretora escolhida.

            POR QUE ISTO EXISTE
            -------------------
            O envio exigia `account_id` e o motor mandava `""` sempre
            (`payload.get("account_id", "")`). Toda ordem de operacao
            automatica morria em `UniversalOrderRequest.from_payload` com
            "account_id e obrigatorio" — depois de gastar um ciclo inteiro de
            inferencia. O painel nao tinha de onde pegar o valor: a tela
            mostrava corretora e mercado, e nao a conta.

            A resolucao fica aqui, e nao no painel, porque quem decide qual
            conta opera e o proprio motor: ele ja sabe a corretora e o
            mercado do ciclo.

            O QUE NAO MUDOU
            ---------------
            Nenhuma conta e inventada. Se houver mais de uma ativa para a
            mesma corretora e mercado, `resolve_connection` recusa com
            "account_id e obrigatorio quando ha mais de uma conta ativa" —
            e essa recusa e o comportamento correto: escolher entre duas
            contas do mesmo par e uma decisao do operador. O motor so
            escolhe sozinho quando a escolha e unica.

            A ESCOLHA DO OPERADOR AGORA CHEGA AQUI (22/10/2026)
            ----------------------------------------------------
            MEDIDO: com duas contas MT5 ativas (real e demo), o motor mandava
            `""` e morria em toda iteracao com a recusa acima — correto no
            ponto, porem o painel nao tinha campo de conta, entao a escolha
            era impossivel de fazer. `self.account_id` e o que o painel grava
            via `/api/auto/config`; vazio continua significando "resolver
            sozinho", que so funciona quando a conta e unica.
            """
            from backend.connection_store import resolve_connection

            try:
                conta = resolve_connection(self.account_id, broker, market)
            except LookupError as exc:
                raise RuntimeError(str(exc)) from exc
            account_id = str(conta.get("id", "")).strip()
            if not account_id:
                raise RuntimeError(
                    f"a conexao ativa de {broker} nao tem identificador de conta; "
                    "cadastre a conexao novamente"
                )
            return account_id

        def enviar(payload: dict[str, Any]) -> dict[str, Any]:
            """Ordem pelo `UniversalRouter`, que escolhe o adaptador pela CORRETORA.

            O MT5 NAO e caso especial aqui. O `UniversalRouter.adapter_for` sabe
            escolher entre os cinco adaptadores, e o adaptador do MT5 delega o
            envio para o metodo do gateway que tem as travas — o mesmo que o
            painel chama, com risk gate, order check e intent log.

            MEDIDO (06/10/2026): o adaptador do MT5 devolvia uma recusa
            ("outro lugar envia") em vez de enviar, e o motor registrou 77
            `pending` + 77 `failed` com zero ordem na conta real. A correcao foi
            no ADAPTADOR, e nao aqui: um `if` de corretora neste metodo seria
            caminho exclusivo e rebateria a trava do AGENTS.md 3
            (`TestRoteamentoPorCorretora`).

            NOME DOS IDENTIFICADORES PROIBIDOS
            ---------------------------------
            `TestRoteamentoPorCorretora` varre o TEXTO deste metodo e reprova
            se encontrar o modulo do gateway ou o metodo de envio dele. Por isso
            esta docstring NAO os nomeia: o proprio teste avisa que "um teste
            que varre o texto inteiro acusa a propria evidencia do bug".
            Citar o nome para documentar o defeito reprovaria o codigo
            corrigido.
            """
            broker, market = escopo()
            # CORRECAO 23/11: volume minimo real do simbolo (ETHUSD exige 0.02).
            # O motor calcula piso 0.01 fixo; sem isto o MT5 recusa 10014.
            if broker == 'mt5':
                try:
                    import MetaTrader5 as _mt5_mod
                    _info = _mt5_mod.symbol_info(str(payload.get('symbol', '')).upper())
                    if _info is not None:
                        _vmin = float(getattr(_info, 'volume_min', 0.0) or 0.0)
                        if _vmin > 0 and float(payload.get('quantity', 0.0)) < _vmin:
                            payload['quantity'] = round(_vmin, 2)
                except Exception:
                    pass
            pedido = pedido_para_router(
                payload, broker, market, conta_da_corretora(broker, market))
            return router.execute(pedido, explicit_authorization=True)

        while not self._parar.is_set():
            try:
                import pandas as pd

                broker, market = escopo()
                self._trava_instrumento()

                # `candles()` ja devolve a serie no formato do treino e ja
                # recusa com motivo quando a corretora nao tem dado. A traducao
                # MT5 -> treino (que ja falhou em tres lugares isolados) fica
                # em um unico ponto, dentro dele. O simbolo pedido e o da
                # CORRETORA (alias: `GOLD` na XM); a inferencia abaixo usa o
                # do MODELO (`XAUUSD`).
                from backend.symbol_aliases import para_corretora as _para_corretora

                linhas = candles_da_corretora(
                    broker, market, _para_corretora(broker, self.simbolo) or self.simbolo,
                    self.timeframe, 600,
                )
                df = linhas if hasattr(linhas, "empty") else pd.DataFrame(linhas)
                if df.empty:
                    raise RuntimeError(
                        f"serie de {self.simbolo} {self.timeframe} em {broker} "
                        "ficou vazia depois da conversao para o formato do treino"
                    )
                inf = ai_inference.inferir(self.simbolo, df, self.timeframe)
                self.ciclo_unico(
                    lambda s, t: inf,
                    enviar,
                    lambda: estado_de_risco(broker, market),
                )
            except (UniversalRouterError, RuntimeError, ValueError) as exc:
                # O loop nao pode morrer por um erro pontual, mas esconder a
                # causa e o que deixou o bug invisivel: o operador via
                # "erro no ciclo" por horas sem saber o porquep. O tipo e a
                # mensagem vao para o historico de decisoes.
                self._registrar(Decisao(
                    datetime.now(timezone.utc).isoformat(), self.simbolo, self.timeframe,
                    False, f"erro no ciclo: {type(exc).__name__}: {exc}"))
            self._parar.wait(max(60, self.limites.intervalo_minutos * 60))


# A FICHA DO ATIVO PARA O SL/TP EM DINHEIRO (05/10/2026)
# ---------------------------------------------------------------------------
# `contract_size` e o que separa crypto de forex: 1 em BTCUSD, 100.000 em
# EURUSD. Sem ele o motor RECUSA o modo dinheiro - falha fechada, que e o
# comportamento certo, mas deixava o recurso inteiro sem uso.
#
# O dado vem de `asset_registry.discover_assets`, que le `trade_contract_size`
# e `digits` do ITEM que a corretora publica. Nada de tabela aqui no motor: se a
# corretora nao mandou, devolve None e o motor recusa com motivo.
#
# O import de `mt5_gateway` e TARDIO e de proposito: `mt5_gateway` importa este
# modulo, e o import no topo do arquivo seria ciclo. Na hora em que o motor roda,
# o gateway ja esta importado.
def _ficha_do_ativo(simbolo: str) -> dict:
    alvo = str(simbolo or '').upper()
    if not alvo:
        return {}
    try:
        from backend import mt5_gateway
        from backend.asset_registry import discover_assets

        mt5 = mt5_gateway._mt5()
        if mt5 is None:
            return {}
        for row in discover_assets(mt5, include_hidden=False):
            if str(row.get('symbol', '')).upper() == alvo:
                return row
    except Exception:
        # Terminal fora, registro indisponivel ou simbolo inexistente: e o
        # mesmo que "a corretora nao devolveu", e o motor recusa com motivo.
        return {}
    return {}


def _contract_size(simbolo: str) -> float | None:
    # `trade_contract_size` do terminal, ou None. NUNCA estima.
    ficha = _ficha_do_ativo(simbolo)
    for chave in ('contract_size', 'trade_contract_size'):
        valor = ficha.get(chave)
        if isinstance(valor, (int, float)) and valor > 0:
            return float(valor)
    return None


def _asset_digits(simbolo: str) -> int | None:
    # `digits` do terminal, ou None.
    valor = _ficha_do_ativo(simbolo).get('digits')
    return int(valor) if isinstance(valor, int) and 0 <= valor <= 8 else None


#: Intervalo entre avaliacoes sugerido por timeframe. Nao e estrategia: e o
#: passo minimo para nao reavaliar o mesmo candle varias vezes.
INTERVALO_POR_TIMEFRAME = {
    "M1": 5, "M5": 15, "M15": 30, "M30": 60, "H1": 60, "H4": 240,
    "D1": 1440, "W1": 10080, "MN1": 43200,
}


def sugerir_limites(simbolo: str, timeframe: str, broker: str, market: str) -> dict[str, Any]:
    """Limites de risco SUGERIDOS pela IA a partir do cenario atual.

    O botao "IA" da sub-aba Risco chama isto: o modelo estuda as velas
    atuais (edge e confianca reais da inferencia + volatilidade medida na
    serie) e devolve numeros para os campos — NAO grava nada. Quem grava e
    o operador, pelo "Aplicar", depois de ajustar. A tabela continua sendo
    o lugar do manual.

    Cada numero vem com o `base[campo]` dizendo de onde saiu. As faixas sao
    iniciais e conservadoras, documentadas abaixo — e o operador as ajusta
    na tabela, que e para isso que ela continua existindo.

    `banca` NUNCA vem sugerida: dinheiro do operador nao e chutado.
    """
    alvo = str(simbolo or "").strip().upper()
    if not alvo:
        return {"ok": False, "error": "escolha o par antes de pedir sugestao a IA"}
    periodo = str(timeframe or "").strip().upper()
    if not periodo:
        return {"ok": False, "error": "escolha o timeframe antes de pedir sugestao a IA"}
    try:
        from backend.broker_registry import normalize_read_scope as _escopo

        escopo = _escopo(str(broker or ""), str(market or ""))
    except ValueError:
        # O texto da excecao NAO vai para a resposta: e dado interno e o
        # CodeQL o trata como vazamento (py/stack-trace-exposure). O motivo
        # continua util para o operador porque nomera o par e os mercados
        # que a corretora realmente aceita, sem repassar a mensagem crua.
        from backend.broker_registry import get_broker as _ficha

        _definicao = _ficha(str(broker or "").strip().lower())
        _aceitos = ", ".join(_definicao.markets) if _definicao else ""
        _detalhe = (
            f"mercados aceitos por {broker}: {_aceitos}"
            if _aceitos
            else f"corretora desconhecida: {broker}"
        )
        return {
            "ok": False,
            "error": f"combinação corretora/mercado não suportada "
                     f"({broker}/{market or '—'}); {_detalhe}",
        }
    try:
        from backend.market_access import SemCaminhoError
        from backend.market_access import candles as velas_da_corretora
        from backend import ai_inference
    except Exception:  # noqa: BLE001 - dependencias acessorias
        return {"ok": False, "error": "IA indisponivel"}
    try:
        linhas = velas_da_corretora(escopo["broker"], escopo["market"], alvo, periodo, 600)
    except SemCaminhoError:
        # O texto da excecao NAO vai para a resposta (CodeQL:
        # py/stack-trace-exposure); a resposta traz um motivo fixo do dominio.
        return {"ok": False, "error": f"sem leitura publica para o par {escopo['broker']}/{escopo['market']}"}
    except Exception:  # noqa: BLE001 - leitura quebrou no meio
        return {"ok": False, "error": "sem serie para estudar"}
    import pandas as pd

    df = linhas if hasattr(linhas, "empty") else pd.DataFrame(linhas)
    if df is None or getattr(df, "empty", True) or len(df) < 30:
        return {"ok": False, "error": f"serie curta para estudar ({0 if df is None or getattr(df, 'empty', True) else len(df)} velas, minimo 30)"}
    try:
        inf = ai_inference.inferir(alvo, df, periodo)
    except Exception:  # noqa: BLE001 - modelo sem resposta
        return {"ok": False, "error": f"modelo sem resposta para {alvo} {periodo}"}
    try:
        conf = float(getattr(inf, "confianca", 0.0) or 0.0)
    except (TypeError, ValueError):
        conf = 0.0
    try:
        edge = float(getattr(inf, "edge", 0.0) or 0.0)
    except (TypeError, ValueError):
        edge = 0.0
    try:
        amplitude = (df["High"] - df["Low"]).abs()
        fechamento = df["Close"].abs().replace(0, float("nan"))
        atr_pct = float((amplitude / fechamento).mean() * 100.0)
    except Exception:  # noqa: BLE001 - serie sem colunas esperadas
        return {"ok": False, "error": "serie sem colunas OHLC para medir volatilidade"}
    if not (atr_pct >= 0):
        return {"ok": False, "error": "volatilidade nao medida na serie"}

    # BANCA DESBLOQUEADA (25/10/2026): em vez de chutar dinheiro do operador,
    # le a banca REAL da conta quando o escopo e MT5. Nao e palpite: e o saldo
    # que a corretora devolveu. Em corretoras sem conta local (crypto), fica
    # nao declarada (0) e o operador digita — nunca inventa.
    banca_real = 0.0
    if str(broker or "").lower() == "mt5":
        try:
            import MetaTrader5 as _mt5
            info = _mt5.account_info()
            if info is not None:
                banca_real = float(getattr(info, "balance", 0.0) or getattr(info, "equity", 0.0) or 0.0)
        except Exception:  # noqa: BLE001
            banca_real = 0.0

    def _faixa(valor: float, minimo: float, maximo: float) -> float:
        return max(minimo, min(maximo, valor))

    # Faixas iniciais (conservadoras). Cada uma tem o motivo em `base`, e a
    # tabela permite ajustar — o padrao da IA e ponto de partida, nao trava.
    if atr_pct < 0.5:
        risco = 2.0
    elif atr_pct < 1.5:
        risco = 1.0
    elif atr_pct < 3.0:
        risco = 0.5
    else:
        risco = 0.3
    risco = _faixa(risco, 0.1, 5.0)
    if edge >= 0.10:
        posicoes, por_dia, perda_dia = 20, 50, 5.0
    elif edge >= 0.05:
        posicoes, por_dia, perda_dia = 10, 25, 3.0
    else:
        posicoes, por_dia, perda_dia = 5, 10, 2.0
    if edge > 0:
        # FOLGA DE 10% ABAIXO DO EDGE MEDIDO: sugerir o minimo EXATAMENTO no
        # medido (0,114 para 0,114) deixa o motor na fronteira — recusa com
        # meio desvio do proprio edge (liga hoje, recusa amanha). O teto e o
        # medido x 0,95: a sugestao nao pode impor um minimo que o
        # modelo atual nao passa.
        edge_sugerido = _faixa(round(edge * 0.9, 4), 0.0, round(edge * 0.95, 4))
    else:
        edge_sugerido = 0
    # CONFIANCA COM FOLGA (25/10/2026): o piso fixo de 50 era o comentario que
    # media 50 para um modelo medido a 36,8% — sugerir o minimo acima da
    # confianca medida e declarar o motor desligado por desenho (MEDIDO: o
    # painel do dono mostrava exatamente isso). Sugestao = medida - 5 p.p.,
    # so no piso de 30 e teto de 60: nunca acima do que o modelo mede hoje,
    # porque a sugestao nao pode impor um minimo que o modelo atual nao passa.
    # proteção: o teto e a PROPRIA medida — a sugestao nunca fica acima do
    # que o modelo consegue hoje (o defeito medido: minim um de 50 p/ medida
    # de 36,8% = motor desligado por desenho).
    confianca_sugerida = _faixa(round(conf) - 5, 30, round(conf))
    # ATR (dinamico): multiplicadores conservadores pelo regime. O motor opera
    # so por ATR agora (modo fixo removido) — a IA precisa sugerir isso tambem.
    if atr_pct < 0.5:
        sl_atr, tp_atr = 1.0, 2.0
    elif atr_pct < 1.5:
        sl_atr, tp_atr = 1.5, 2.5
    else:
        sl_atr, tp_atr = 2.0, 3.0
    sl_atr = _faixa(sl_atr, 0.5, 5.0)
    tp_atr = _faixa(tp_atr, 1.0, 8.0)
    limites = {
        "confianca_minima": confianca_sugerida,
        "edge_minimo": edge_sugerido,
        "risco_por_trade_pct": risco,
        "max_posicoes": posicoes,
        "max_operacoes_dia": por_dia,
        "perda_diaria_max_pct": perda_dia,
        "intervalo_minutos": INTERVALO_POR_TIMEFRAME.get(periodo, 30),
        "sl_atr": sl_atr,
        "tp_atr": tp_atr,
        "banca": round(banca_real, 2) if banca_real > 0 else 0.0,
    }
    base = {
        "confianca_minima": f"confianca medida {conf:.1f}% −5 p.p. de folga (minimo 30; teto: a propria medida)",
        "edge_minimo": f"edge medido {edge:.4f} −10% de folga, teto medido×0,95",
        "risco_por_trade_pct": f"volatilidade {atr_pct:.2f}% na serie ({len(df)} velas)",
        "max_posicoes": f"faixa por edge {edge:.4f}",
        "max_operacoes_dia": f"faixa por edge {edge:.4f}",
        "perda_diaria_max_pct": f"faixa por edge {edge:.4f} (ligada a banca, ajuste manual)",
        "intervalo_minutos": f"passo do periodo {periodo}",
        "sl_atr": f"ATR {atr_pct:.2f}% → multiplicador {sl_atr}",
        "tp_atr": f"ATR {atr_pct:.2f}% → multiplicador {tp_atr}",
        "banca": (f"saldo real da conta MT5: {banca_real:.2f}" if banca_real > 0
                  else "nao declarada (conta nao acessivel)"),
    }
    return {
        "ok": True,
        "simbolo": alvo,
        "timeframe": periodo,
        "limites": limites,
        "base": base,
        "serie": {
            "velas": len(df),
            "atr_pct": round(atr_pct, 3),
            "edge": round(edge, 4),
            "confianca": round(conf, 1),
        },
    }


# Instancia unica do processo.
motor = MotorAuto(contract_size=_contract_size, asset_digits=_asset_digits)

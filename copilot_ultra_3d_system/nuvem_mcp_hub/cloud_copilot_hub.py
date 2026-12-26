"""
============================================================================
PROJETO: Copilot Ultra 3D System (Cloud MCP Hub)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
============================================================================
"""

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel
from typing import Optional
import threading as _threading
from collections import deque as _deque
import os, uuid, time, base64, json, requests, subprocess, tempfile, traceback
from datetime import datetime as _dt, timezone as _tz, timedelta as _td
from google import genai
from google.genai import types

import multi_broker_router as mbr
import quantum_hybrid_engine as qhe
import puter_bridge as pb

VERSION = "1.0.0-HC"

app = FastAPI(title="Copilot_Ultra_3D_Omnipotent_Hub")

_FALLBACK_TOKEN = "TOKEN_SECRETO_123"
_API_TOKEN_ENV  = os.getenv("COPILOT_TOKEN", "").strip()
_NA_NUVEM       = bool(os.getenv("RENDER") or os.getenv("KOYEB_APP_NAME") or os.getenv("KOYEB_SERVICE_NAME"))

if not _API_TOKEN_ENV or _API_TOKEN_ENV == _FALLBACK_TOKEN:
    # Em producao (Render/Koyeb) o Hub se recusa a subir sem token real:
    # o token de fallback e publico e permitiria disparar ordens em conta real.
    if _NA_NUVEM:
        raise RuntimeError(
            "COPILOT_TOKEN ausente ou igual ao token de fallback. "
            "Defina um segredo forte nas variaveis de ambiente do Render/Koyeb."
        )
    _API_TOKEN_ENV = _FALLBACK_TOKEN  # apenas desenvolvimento local

API_TOKEN    = _API_TOKEN_ENV
GEMINI_KEY   = os.getenv("GEMINI_API_KEY", "")
GROQ_KEY     = os.getenv("GROQ_API_KEY", "")
GROQ_URL     = os.getenv("GROQ_URL", "https://api.groq.com/openai/v1/chat/completions")

# Modelos configuraveis. Os nomes hardcoded antigos (gemini-2.5-flash e
# llama-3.3-70b-versatile) foram aposentados pelos provedores, entao tentamos
# uma cadeia de fallback em vez de quebrar a resposta inteira.
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-3.8-flash")
GROQ_MODEL   = os.getenv("GROQ_MODEL", "openai/gpt-oss-120b")

GEMINI_MODELOS_FALLBACK = [
    GEMINI_MODEL, "gemini-flash-latest", "gemini-3.6-flash", "gemini-2.5-flash",
]
GROQ_MODELOS_FALLBACK = [
    GROQ_MODEL, "openai/gpt-oss-20b", "qwen/qwen3.8-27b", "meta-llama/llama-4-scout-17b-16e-instruct",
]


def _modelos_unicos(lista: list) -> list:
    vistos, saida = set(), []
    for m in lista:
        if m and m not in vistos:
            vistos.add(m)
            saida.append(m)
    return saida


GITHUB_TOKEN = os.getenv("GITHUB_TOKEN", "")
GITHUB_REPO  = os.getenv("GITHUB_REPO", "SEU_USUARIO/copilot-ultra-3d-system")

client = genai.Client(api_key=GEMINI_KEY) if GEMINI_KEY else None


def _gerar_gemini(contents, **config_kwargs):
    """Chama o Gemini percorrendo a cadeia de modelos ate um responder.

    Retorna (texto, erro). Se o modelo foi aposentado (404), tenta o proximo;
    em erro real (chave invalida, cota, rede) para e devolve o erro.
    """
    ultimo_erro = "nenhum modelo Gemini disponivel"
    for modelo in _modelos_unicos(GEMINI_MODELOS_FALLBACK):
        try:
            res = client.models.generate_content(
                model=modelo,
                contents=contents,
                config=types.GenerateContentConfig(**config_kwargs),
            )
        except Exception as e:
            ultimo_erro = f"{type(e).__name__}: {e}"
            marca = str(e).upper()
            recuparavel = ("404" in marca or "NOT_FOUND" in marca
                           or "NO LONGER AVAILABLE" in marca
                           or "503" in marca or "UNAVAILABLE" in marca
                           or "429" in marca or "RESOURCE_EXHAUSTED" in marca)
            if recuparavel:
                continue  # modelo aposentado ou sobrecarregado: tenta o proximo
            break         # erro real (chave invalida/permissao): trocar de modelo nao resolve
        if res.text:
            return res.text, None
        ultimo_erro = "resposta vazia (possivel bloqueio de seguranca)"
    return None, ultimo_erro

FILA_PERSIST_PATH = os.getenv("MT5_QUEUE_PATH", os.path.join(os.path.dirname(__file__), "mt5_queue.json"))

def _carregar_fila_persistida() -> list:
    try:
        if os.path.exists(FILA_PERSIST_PATH):
            with open(FILA_PERSIST_PATH, "r", encoding="utf-8") as f:
                data = json.load(f)
            if isinstance(data, list):
                return data
    except Exception:
        pass
    return []

def _salvar_fila_persistida():
    try:
        tmp = FILA_PERSIST_PATH + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(fila_ordens_online, f, ensure_ascii=False)
        os.replace(tmp, FILA_PERSIST_PATH)
    except Exception:
        # Persistência é best-effort; fila em memória continua válida
        pass

fila_ordens_online = _carregar_fila_persistida()
memorias_nuvem = []
# Sessoes de conta espelhadas: guarda apenas o HASH do token do celular.
# Nunca guarda senha. Chave: e-mail em lowercase.
sessoes_contas: dict = {}
EMERGENCY_STOP = False
timestamps_ordens = []
MAX_ORDENS_MINUTO = int(os.getenv("MAX_ORDENS_MINUTO", "6"))
MAX_ORDENS_MINUTO_ULTRA = int(os.getenv("MAX_ORDENS_MINUTO_ULTRA", "30"))
ULTRA_UNLIMITED_TRADING = os.getenv("ULTRA_UNLIMITED_TRADING", "").strip() == "1"
# None = sem limite (apenas com ULTRA_UNLIMITED_TRADING=1). Senao, cap alto (padrao 30/min).
_ULTRA_ORDEM_LIMIT = None if ULTRA_UNLIMITED_TRADING else MAX_ORDENS_MINUTO_ULTRA

# Modo corrente para o framework de tools saber se estamos em ULTRA_SECRET
_CURRENT_MODE = "NORMAL"

ACOES_VALIDAS = {"BUY", "SELL", "CLOSE_ALL", "AI_ENTRY"}
BROKERS_MT5 = {"MT5", "XP", "BTG", "CLEAR", "GENIAL", "RICO", "MODAL", "TERRA", "ICMARKETS", "EXNESS", "XM", "HFM", "PEPPERSTONE"}

def _normalizar_ordem(acao: str, ativo: str, volume: float, sl: int = 0, tp: int = 0, corretora: str = "MT5", origem: str = "hub") -> dict:
    acao_n = str(acao or "").upper().strip()
    if acao_n not in ACOES_VALIDAS:
        raise ValueError(f"Ação inválida: {acao_n}")
    ativo_n = str(ativo or "ALL").upper().strip() or "ALL"
    if acao_n == "CLOSE_ALL":
        volume_n, sl_n, tp_n = 0.0, 0, 0
        ativo_n = ativo_n or "ALL"
    elif acao_n == "AI_ENTRY":
        # 06/12/2026 - REGRA DO DONO: "EU NAO SEI BUY OU SELL, quero a IA
        # decidindo". AI_ENTRY nao traz lado nem lote: o EA decide o lado pelo
        # pipeline dele (IA + filtros + risco) e o lote pelos inputs dele. Por
        # isso volume/stops ficam a zero e o ativo e OBRIGATORIO (um comando =
        # um grafico dono do ativo).
        volume_n, sl_n, tp_n = 0.0, 0, 0
        if ativo_n in ("", "ALL"):
            raise ValueError("AI_ENTRY exige um ativo especifico")
    else:
        try:
            volume_n = float(volume)
        except Exception:
            volume_n = 0.0
        if volume_n <= 0:
            raise ValueError("Volume deve ser > 0")
        volume_n = round(min(volume_n, 100.0), 4)
        sl_n = max(0, int(sl or 0))
        tp_n = max(0, int(tp or 0))
    return {
        "id": str(uuid.uuid4()),
        "ts": time.time(),
        "origem": origem,
        "corretora": str(corretora or "MT5").upper().strip(),
        "acao": acao_n,
        "ativo": ativo_n,
        "volume": volume_n,
        "sl_pontos": sl_n,
        "tp_pontos": tp_n,
        "status": "PENDENTE",
    }

def _enfileirar_ordem(ordem: dict) -> dict:
    # Evita duplicatas idênticas muito próximas (idempotência simples)
    agora = time.time()
    for o in reversed(fila_ordens_online[-20:]):
        if (
            o.get("acao") == ordem.get("acao")
            and o.get("ativo") == ordem.get("ativo")
            and float(o.get("volume", 0)) == float(ordem.get("volume", 0))
            and o.get("corretora") == ordem.get("corretora")
            and agora - float(o.get("ts", 0)) < 2.0
        ):
            return {**o, "deduplicada": True}
    fila_ordens_online.append(ordem)
    _salvar_fila_persistida()
    return ordem


def _github_headers() -> dict:
    return {
        "Authorization": f"Bearer {GITHUB_TOKEN}",
        "Accept": "application/vnd.github+json",
    }


def _validar_token(x_token: str | None):
    if x_token != API_TOKEN:
        raise HTTPException(status_code=401, detail="Nao autorizado")


# =====================================================================
# FERRAMENTAS DISPONIVEIS EM QUALQUER MODO
# =====================================================================
def salvar_memoria(fato: str) -> str:
    memorias_nuvem.append(fato)
    if len(memorias_nuvem) > 150:
        memorias_nuvem.pop(0)
    return f"Memoria consolidada: {fato}"


# =====================================================================
# FERRAMENTAS DE TRADING (apenas ULTRA_SECRET)
# =====================================================================
def disparar_ordem_mt5(acao: str, ativo: str, volume: float, sl: int = 0, tp: int = 0) -> str:
    """Dispara ordem real imediata no adaptador EA do MetaTrader 5 (BUY, SELL, CLOSE_ALL)."""
    global EMERGENCY_STOP, _CURRENT_MODE
    if EMERGENCY_STOP:
        return "BLOQUEADO: Kill-Switch ativo."

    limite = (
        _ULTRA_ORDEM_LIMIT if _CURRENT_MODE == "ULTRA_SECRET"
        else MAX_ORDENS_MINUTO
    )
    agora = time.time()
    if limite is not None:
        timestamps_ordens[:] = [t for t in timestamps_ordens if agora - t < 60]
        if len(timestamps_ordens) >= limite:
            EMERGENCY_STOP = True
            fila_ordens_online.clear()
            _salvar_fila_persistida()
            return f"CIRCUIT BREAKER: limite de {limite} ordens/minuto excedido."

    try:
        ordem = _normalizar_ordem(acao, ativo, volume, sl, tp, corretora="MT5", origem="ferramenta_mt5")
    except Exception as e:
        return f"ORDEM REJEITADA: {e}"

    timestamps_ordens.append(agora)
    ordem = _enfileirar_ordem(ordem)
    return f"ORDEM ENFILEIRADA MT5: {ordem}"


def operar_qualquer_corretora(corretora: str, acao: str, ativo: str, volume: float, sl: int = 0, tp: int = 0) -> str:
    """Roteador Universal Multi-Corretora. Suporta MT5/XP/BTG/Clear/Genial (enfileira para EA),
    cripto via CCXT (Binance, Bybit, OKX, KuCoin, Gate.io, Bitget, Kraken),
    Alpaca (EUA) e Webhooks universais (Profit, Tryd, etc).

    Modo ULTRA_SECRET: limites elevados (MAX_ORDENS_MINUTO_ULTRA padrao = 30).
    Modo NORMAL: mesmos limites conservadores.
    """
    global EMERGENCY_STOP, _CURRENT_MODE
    if EMERGENCY_STOP:
        return "BLOQUEADO: Kill-Switch ativo."

    limite = (
        _ULTRA_ORDEM_LIMIT if _CURRENT_MODE == "ULTRA_SECRET"
        else MAX_ORDENS_MINUTO
    )
    if limite is not None:
        agora = time.time()
        timestamps_ordens[:] = [t for t in timestamps_ordens if agora - t < 60]
        if len(timestamps_ordens) >= limite:
            EMERGENCY_STOP = True
            fila_ordens_online.clear()
            _salvar_fila_persistida()
            return f"CIRCUIT BREAKER: limite de {limite} ordens/minuto excedido."

    # Validação básica antes de rotear (evita lixo na fila/roteador)
    acao_n = str(acao or "").upper().strip()
    if acao_n not in ACOES_VALIDAS:
        return f"ORDEM REJEITADA: ação inválida ({acao_n})"
    if acao_n != "CLOSE_ALL":
        try:
            if float(volume) <= 0:
                return "ORDEM REJEITADA: volume deve ser > 0"
        except Exception:
            return "ORDEM REJEITADA: volume inválido"

    timestamps_ordens.append(time.time())
    resultado = mbr.rotear_ordem_multi_corretora(
        corretora=corretora,
        acao=acao_n,
        ativo=str(ativo or "").upper().strip(),
        volume=float(volume) if acao_n != "CLOSE_ALL" else 0.0,
        sl_pontos=max(0, int(sl or 0)),
        tp_pontos=max(0, int(tp or 0)),
        fila_mt5_ref=fila_ordens_online,
    )
    # Roteador enfileira MT5 diretamente na lista; persiste se aplicável
    broker_n = str(corretora or "").upper().strip()
    if broker_n in BROKERS_MT5:
        _salvar_fila_persistida()
    return resultado


def executar_inferencia_quantica(tendencia: float, volatilidade: float, fluxo: float, sentimento: float) -> str:
    """Executa circuito quântico de 4 qubits emaranhados (PennyLane VQC) e retorna o colapso
    probabilistico. Use ANTES de decidir entradas em mercado (combo com multi-corretora).

    Args:
      tendencia: Direcao de mercado normalizada [-1.0 a +1.0]
      volatilidade: Volatilidade atual normalizada [-1.0 a +1.0]
      fluxo: Fluxo de ordens/sentimento do fluxo institucional [-1.0 a +1.0]
      sentimento: Sentimento geral de noticias/social [-1.0 a +1.0]
    """
    resultado = qhe.executar_inferencia_quantica(
        tendencia=tendencia,
        volatilidade=volatilidade,
        fluxo=fluxo,
        sentimento=sentimento,
    )
    return str(resultado)


# =====================================================================
# FERRAMENTAS DE ENGENHARIA AUTONOMA (apenas ULTRA_SECRET)
# =====================================================================
def pesquisar_web_e_docs(query_ou_url: str) -> str:
    """Le qualquer pagina web limpa via Jina Reader ou busca documentacao tecnica atualizada."""
    try:
        if query_ou_url.startswith("http"):
            r = requests.get(f"https://r.jina.ai/{query_ou_url}", timeout=12)
        else:
            r = requests.get(f"https://s.jina.ai/{requests.utils.quote(query_ou_url)}", timeout=12)
        return r.text[:4000]
    except Exception as e:
        return f"Falha na pesquisa: {e}"


def testar_codigo_sandbox(codigo_python: str) -> str:
    """Executa codigo Python em ambiente isolado na nuvem para validar antes de commitar."""
    with tempfile.NamedTemporaryFile(suffix=".py", delete=False, mode="w", encoding="utf-8") as tmp:
        tmp.write(codigo_python)
        tmp_path = tmp.name
    try:
        res = subprocess.run(["python", tmp_path], capture_output=True, text=True, timeout=15)
        if res.returncode == 0:
            return f"SUCESSO (Exit 0):\n{res.stdout[:2500]}"
        return f"ERRO DE EXECUCAO (Exit {res.returncode}):\n{res.stderr[:2500]}"
    except Exception:
        log.error("excecao interna: %s", traceback.format_exc()); return "EXCECAO: falha interna (detalhe no log do servidor)"
    finally:
        if os.path.exists(tmp_path):
            os.remove(tmp_path)


def ler_arquivo_repositorio(caminho_arquivo: str) -> str:
    """Le o conteudo atual de qualquer arquivo do repositorio GitHub antes de modificar."""
    if not GITHUB_TOKEN:
        return "Erro: GITHUB_TOKEN nao configurado na nuvem."
    url = f"https://api.github.com/repos/{GITHUB_REPO}/contents/{caminho_arquivo}"
    r = requests.get(url, headers=_github_headers(), timeout=15)
    if r.status_code == 200:
        content_b64 = r.json().get("content", "")
        return base64.b64decode(content_b64).decode("utf-8")
    return f"Arquivo nao encontrado ({r.status_code}): {caminho_arquivo}"


def listar_estrutura_repositorio(diretorio: str = "") -> str:
    """Mapeia todos os arquivos e pastas do projeto no GitHub."""
    if not GITHUB_TOKEN:
        return "Erro: GITHUB_TOKEN nao configurado na nuvem."
    url = f"https://api.github.com/repos/{GITHUB_REPO}/contents/{diretorio}"
    r = requests.get(url, headers=_github_headers(), timeout=15)
    if r.status_code == 200:
        itens = [f"{item['type']}: {item['path']}" for item in r.json()]
        return "\n".join(itens) if itens else "(vazio)"
    return f"Erro ao listar ({r.status_code}): {r.text[:500]}"


def github_commit_e_push(caminho_arquivo: str, novo_conteudo: str, mensagem_commit: str) -> str:
    """Cria/atualiza qualquer arquivo no repositorio GitHub e dispara o deploy automatico."""
    if not GITHUB_TOKEN:
        return "Erro: GITHUB_TOKEN nao configurado na nuvem."
    url = f"https://api.github.com/repos/{GITHUB_REPO}/contents/{caminho_arquivo}"
    get_resp = requests.get(url, headers=_github_headers(), timeout=15)
    sha = get_resp.json().get("sha") if get_resp.status_code == 200 else None

    payload = {
        "message": f"[ULTRA-AGENT] {mensagem_commit}",
        "content": base64.b64encode(novo_conteudo.encode("utf-8")).decode("utf-8"),
        "branch": "main",
    }
    if sha:
        payload["sha"] = sha

    put_resp = requests.put(url, headers=_github_headers(), json=payload, timeout=20)
    if put_resp.status_code in (200, 201):
        return f"PUSH CONCLUIDO EM {caminho_arquivo}. Deploy/build automatico iniciado."
    return f"ERRO PUSH: {put_resp.text[:800]}"


# =====================================================================
# ENDPOINT PRINCIPAL
# =====================================================================
class AndroidRequest(BaseModel):
    modo: str
    texto: Optional[str] = ""
    ui_tree: Optional[str] = None
    imagem_b64: Optional[str] = None


class AutoHealReport(BaseModel):
    origem: str
    thread: Optional[str] = "main"
    erro: str


class SessaoConta(BaseModel):
    conta: str
    dispositivo: Optional[str] = ""
    token_hash: str
    criado_em: Optional[float] = None


@app.post("/neural/executar")
def executar_nuvem(req: AndroidRequest, x_token: str = Header(None)):
    global _CURRENT_MODE
    _CURRENT_MODE = req.modo if req.modo in ("NORMAL", "ULTRA_SECRET") else "NORMAL"
    _validar_token(x_token)
    if EMERGENCY_STOP:
        return {"resposta": "Sistema em parada de emergencia. Envie /emergency/reset para reativar."}

    mem_txt = "\n".join(memorias_nuvem[-40:])

    if req.modo == "ULTRA_SECRET":
        tools = [
            operar_qualquer_corretora,
            executar_inferencia_quantica,
            listar_estrutura_repositorio,
            ler_arquivo_repositorio,
            testar_codigo_sandbox,
            github_commit_e_push,
            pesquisar_web_e_docs,
            salvar_memoria,
        ]
        instrucao = f"""[MODO ULTRA DESBLOQUEADO - ENGENHEIRO AUTONOMO & OPERADOR DE ELITE]
Voce e um assistente de elite operando com autoridade total do operador.
Para tarefas de codigo: 1) mapeie com listar_estrutura_repositorio e ler_arquivo_repositorio,
2) teste a logica na testar_codigo_sandbox e corrija erros sozinho,
3) aplique com github_commit_e_push.
Para trading MULTI-CORRETORA (MT5/XP/BTG/Clear/Genial para B3 e Forex-MT5; BINANCE/BYBIT/OKX/KUCOIN para cripto via CCXT; ALPACA para acoes EUA; WEBHOOK para Profit/Tryd e qualquer corretora sem API):
execute imediatamente via operar_qualquer_corretora(corretora, acao, ativo, volume, sl, tp).
Para decisao de ENTRADA no mercado: CHAME executar_inferencia_quantica(tendencia, volatilidade, fluxo, sentimento) ANTES de enviar qualquer ordem. O retorno estrativo e: COMPRA_FORTE, VENDA_FORTE ou NEUTRO_AGUARDAR.
Combine isso com pesquisa_web_e_docs/order book e so execute quando o consenso estiver alinhado.
Indices, acoes, forex, cripto: escolha a corretora pelo ativo (WIN/WDO/PETR = MT5-XP; BTC = BINANCE; AAPL = ALPACA).
Para a tela: retorne [TAP:x,y].
Seja conciso (sua resposta sera lida em voz alta pelo assistente).
Memorias: {mem_txt}"""
    else:
        tools = [salvar_memoria]
        instrucao = f"""[MODO NORMAL - ASSISTENTE PESSOAL E ESTUDOS]
Ajude a estudar, aprender e fechar anuncios ([TAP:x,y]).
NUNCA execute ordens reais nem altere codigo neste modo.
Memorias: {mem_txt}"""

    # Groq direto (modo NORMAL, sem imagem): baixa latencia
    if not req.imagem_b64 and GROQ_KEY and req.modo == "NORMAL":
        for modelo_groq in _modelos_unicos(GROQ_MODELOS_FALLBACK):
            try:
                resp = requests.post(
                    GROQ_URL,
                    headers={"Authorization": f"Bearer {GROQ_KEY}"},
                    json={
                        "model": modelo_groq,
                        "messages": [
                            {"role": "system", "content": instrucao},
                            {"role": "user", "content": f"Fala: {req.texto}\nTela: {(req.ui_tree or '')[:2500]}"},
                        ],
                        "temperature": 0.2,
                    },
                    timeout=8,
                )
            except Exception:
                continue  # rede/timeout: tenta o proximo modelo
            if resp.status_code == 200:
                return {"resposta": resp.json()["choices"][0]["message"]["content"]}
            # 404/400 = modelo aposentado ou invalido; 429 = cota. Cai no proximo.
            if resp.status_code not in (400, 404, 429):
                break

    if not client:
        return {"resposta": "Configure GEMINI_API_KEY ou GROQ_API_KEY na nuvem."}

    contents = [f"Fala: {req.texto}\nUI Android: {(req.ui_tree or '')[:3000]}"]
    if req.imagem_b64:
        contents.append(types.Part.from_bytes(
            data=base64.b64decode(req.imagem_b64), mime_type="image/jpeg"))

    config_kwargs = dict(
        system_instruction=instrucao,
        tools=tools,
        temperature=0.15,
    )

    texto, erro = _gerar_gemini(contents, **config_kwargs)
    if texto:
        return {"resposta": texto}
    # Devolve o erro exato no JSON em vez de estourar 500 no app
    log.warning("gemini: %s", erro); return {"resposta": "Erro no motor Gemini: falha na chamada (detalhe no log do hub)"}


@app.post("/neural/auto-heal")
def auto_corrigir_tempo_real(report: AutoHealReport, x_token: str = Header(None)):
    """Recebe um crash/traceback do Android/MT5, analisa com IA e aplica a correcao.

    Sem GEMINI_API_KEY/GITHUB_TOKEN: apenas registra o erro (LOGGED_ONLY), nao commita nada.
    """
    _validar_token(x_token)
    if not client or not GITHUB_TOKEN:
        return {"status": "LOGGED_ONLY", "motivo": "Chaves IA/GitHub ausentes"}

    prompt_heal = f"""ALERTA DE ERRO EM TEMPO REAL DETECTADO EM PRODUCAO:
Origem: {report.origem} | Thread: {report.thread}
Traceback:
{report.erro}

Analise o arquivo correspondente no repositorio GitHub, corrija a causa raiz,
valide na sandbox Python e confirme que a correcao compila antes de commitar.
"""
    try:
        texto, erro = _gerar_gemini(
            prompt_heal,
            tools=[ler_arquivo_repositorio, testar_codigo_sandbox, github_commit_e_push],
            temperature=0.1,
        )
        if texto:
            return {"status": "HEALED_IN_REAL_TIME", "acao_tomada": texto}
        log.warning("auto-heal sem texto: %s", erro); return {"status": "HEAL_FAILED", "erro": "falha interna (detalhe no log do hub)"}
    except Exception as e:
        log.exception("auto-heal falhou"); return {"status": "HEAL_FAILED", "erro": "falha interna (detalhe no log do hub)"}


@app.post("/mt5/clear")
def mt5_clear(x_token: str = Header(None)):
    _validar_token(x_token)
    descartadas = len(fila_ordens_online)
    fila_ordens_online.clear()
    _salvar_fila_persistida()
    return {"status": "FILA_LIMPA", "ordens_descartadas": descartadas}


# ============================================================================
# ORDEM DETERMINISTICA APP -> EA (sem LLM / sem modo ULTRA)
# O app envia {acao, ativo, volume, sl_pontos, tp_pontos} e a ordem entra na
# MESMA fila que /mt5/pull entrega ao EA. Este endpoint NAO executa nada:
# so enfileira. Quem executa e o EA, que aplica a estrategia e as guardas de
# risco (lote, TP e SL calculados pelo motor de execucao do EA).
# ============================================================================
class OrdemMT5Payload(BaseModel):
    acao: str
    ativo: str = "ALL"
    volume: float = 0.01
    sl_pontos: int = 0
    tp_pontos: int = 0

_ORDENS_RECENTES = {}


@app.post("/mt5/ordem")
def mt5_ordem(payload: OrdemMT5Payload, x_token: str = Header(None)):
    _validar_token(x_token)
    if EMERGENCY_STOP:
        raise HTTPException(status_code=423, detail="Kill-Switch ativo: envie /emergency/reset")
    try:
        ordem = _normalizar_ordem(
            payload.acao, payload.ativo, payload.volume,
            payload.sl_pontos, payload.tp_pontos,
            corretora="MT5", origem="app_operar",
        )
    except Exception as e:
        raise HTTPException(status_code=400, detail=f"Ordem rejeitada: {e}")
    ordem = _enfileirar_ordem(ordem)
    _ORDENS_RECENTES[ordem["id"]] = dict(ordem)
    if len(_ORDENS_RECENTES) > 100:
        for _k in list(_ORDENS_RECENTES.keys())[:-100]:
            _ORDENS_RECENTES.pop(_k, None)
    return {"enfileirado": True, "id": ordem["id"], "ordem": _ORDENS_RECENTES[ordem["id"]]}


@app.get("/mt5/status/{order_id}")
def mt5_status_ordem(order_id: str, x_token: str = Header(None)):
    _validar_token(x_token)
    for o in fila_ordens_online:
        if isinstance(o, dict) and o.get("id") == order_id:
            return {"status": o.get("status", "PENDENTE"), "ordem": o}
    if order_id in _ORDENS_RECENTES:
        return {"status": _ORDENS_RECENTES[order_id].get("status", "DESCONHECIDA"),
                "ordem": _ORDENS_RECENTES[order_id]}
    return {"status": "DESCONHECIDA"}


@app.get("/health")
def health():
    """Heart-beat do Hub. Mantém status "ONLINE" exato (o app Android procura por este
    substring na resposta). Payload extra da v5.0: diagnóstico ao vivo da fila e devices."""
    with _LOCK_MASCOTE:
        disp = dict(_ESTADO_DISPOSITIVOS)
        pendentes = len(_FILA_COMANDOS_MASCOTE)
    return {
        "status": "ONLINE",
        "version": "10.1",
        "estado_hub": "VIVO_ONLINE",
        "emergency_stop": EMERGENCY_STOP,
        "fila_mt5": len(fila_ordens_online),
        "memorias": len(memorias_nuvem),
        "sessoes_contas": len(sessoes_contas),
        "dispositivos_ativos": len(disp),
        "pendentes_fila": pendentes,
        "servidor_br": _dt.now(_tz(_td(hours=-3))).strftime("%d/%m/%Y %H:%M:%S (BRT)"),
    }



# --- CATÁLOGO DIÁRIO AUTOMÁTICO DE MODELOS GRATUITOS (2026+) ---
CACHE_CATALOGO_GRATIS = {"atualizado_em": "", "modelos": []}

@app.get("/ai/free-catalog")
async def obter_catalogo_modelos_gratis_diario(forcar: bool = False):
    try:
        hoje_str = _dt.now(_tz(_td(hours=-3))).strftime("%Y-%m-%d")
    except Exception:
        import datetime as _d
        hoje_str = _d.datetime.utcnow().strftime("%Y-%m-%d")
    if not forcar and CACHE_CATALOGO_GRATIS["atualizado_em"] == hoje_str and CACHE_CATALOGO_GRATIS["modelos"]:
        return CACHE_CATALOGO_GRATIS
    modelos_descobertos = [
        {"id": "pollinations/openai-coder", "nome": "Pollinations Coder (Zero-Key)", "provider": "pollinations", "contexto_max": 128000, "requer_chave": False, "prioridade": 10}
    ]
    try:
        import urllib.request, json as _json
        req = urllib.request.Request("https://openrouter.ai/api/v1/models", headers={"User-Agent": "CopilotUltra3D-DailySync/11.0"})
        with urllib.request.urlopen(req, timeout=8) as resp:
            dados = _json.loads(resp.read().decode("utf-8"))
            for item in dados.get("data", []):
                mid = item.get("id", "")
                pricing = item.get("pricing", {})
                if mid.endswith(":free") or (str(pricing.get("prompt")) == "0" and str(pricing.get("completion")) == "0"):
                    if any(k in mid.lower() for k in ["coder", "deepseek", "qwen", "llama", "gemini", "mistral"]):
                        modelos_descobertos.append({
                            "id": mid,
                            "nome": item.get("name", mid),
                            "provider": "openrouter",
                            "contexto_max": item.get("context_length", 65536),
                            "requer_chave": True,
                            "prioridade": 1 if "coder" in mid.lower() else 2
                        })
    except Exception:
        pass
    modelos_descobertos.sort(key=lambda x: x["prioridade"])
    CACHE_CATALOGO_GRATIS["atualizado_em"] = hoje_str
    CACHE_CATALOGO_GRATIS["modelos"] = modelos_descobertos[:15]
    return CACHE_CATALOGO_GRATIS

@app.get("/ai/health")
def ai_health():
    """Health da ponte de IA: latência local, fila MT5 e rotas gratuitas disponíveis."""
    inicio = time.time()
    gemini_ok = bool(os.environ.get("GEMINI_API_KEY", "").strip())
    groq_ok = bool(os.environ.get("GROQ_API_KEY", "").strip())
    latencia_ms = round((time.time() - inicio) * 1000, 3)
    return {
        "status": "ONLINE",
        "version": "10.1",
        "latencia_ms": latencia_ms,
        "fila_mt5": len(fila_ordens_online),
        "emergency_stop": EMERGENCY_STOP,
        "ia": {
            "pollinations_gratis": True,
            "gemini_configurada": gemini_ok,
            "groq_configurada": groq_ok,
        },
        "modo_recomendado": "online" if (groq_ok or gemini_ok) else "online_pollinations",
    }


@app.get("/media/imagem-gratis")
def imagem_gratis(prompt: str, largura: int = 512, altura: int = 512, seed: Optional[int] = None, modelo: str = "flux"):
    """Gera URL de imagem IA gratuita (Pollinations, sem chave). Útil para avatares/roupas/ícones do mascote."""
    from urllib.parse import quote
    p = (prompt or "").strip()
    if not p:
        raise HTTPException(status_code=400, detail="prompt vazio")
    w = max(64, min(int(largura or 512), 1536))
    h = max(64, min(int(altura or 512), 1536))
    m = (modelo or "flux").strip() or "flux"
    s = seed if seed is not None else int(time.time())
    url = f"https://image.pollinations.ai/prompt/{quote(p)}?width={w}&height={h}&seed={s}&model={quote(m)}&nologo=true"
    return {"status": "OK", "provider": "pollinations", "gratis": True, "url": url, "prompt": p, "seed": s}

@app.get("/mt5/status")
def mt5_status(x_token: str = Header(None)):
    _validar_token(x_token)
    ultimas = fila_ordens_online[-10:]
    return {
        "fila_mt5": len(fila_ordens_online),
        "emergency_stop": EMERGENCY_STOP,
        "ultimas_ordens": ultimas,
    }


# =====================================================================
# LOGIN LOCAL + NUVEM (so hash do token do aparelho; nunca a senha)
# =====================================================================
@app.post("/conta/sessao")
def salvar_sessao_conta(req: SessaoConta, x_token: str = Header(None)):
    _validar_token(x_token)
    conta = (req.conta or "").strip().lower()
    if not conta or "@" not in conta:
        raise HTTPException(status_code=400, detail="Conta invalida")
    if len(req.token_hash or "") < 16:
        raise HTTPException(status_code=400, detail="Token invalido")
    agora = time.time()
    anterior = sessoes_contas.get(conta, {})
    sessoes_contas[conta] = {
        "conta": conta,
        "dispositivo": req.dispositivo or "",
        "token_hash": req.token_hash,
        "criado_em": req.criado_em or agora,
        "visto_em": agora,
        "acessos": int(anterior.get("acessos", 0)) + 1,
    }
    return {
        "status": "SESSAO_SALVA",
        "conta": conta,
        "servidor_em": agora,
        "acessos": sessoes_contas[conta]["acessos"],
    }


@app.get("/conta/sessao")
def listar_sessoes_conta(x_token: str = Header(None)):
    _validar_token(x_token)
    return {"total": len(sessoes_contas), "sessoes": list(sessoes_contas.values())}


@app.delete("/conta/sessao/{conta}")
def remover_sessao_conta(conta: str, x_token: str = Header(None)):
    _validar_token(x_token)
    existia = sessoes_contas.pop(conta.strip().lower(), None) is not None
    return {"status": "REMOVIDA" if existia else "AUSENTE"}


@app.get("/system/version")
def system_version():
    import datetime as _dt
    return {
        "version": VERSION,
        "app_build": "1.0.0-HC",
        "engine": "Copilot_Ultra_3D_Omnipotent_Hub",
        "models": [
            os.getenv("GEMINI_MODEL", "gemini-3.8-flash") if os.getenv("GEMINI_API_KEY") else None,
            os.getenv("GROQ_MODEL", "openai/gpt-oss-120b") if os.getenv("GROQ_API_KEY") else None,
            "PennyLane-4Qubit-VQC",
            "CCXT-multi-broker",
            "MT5-pull-EA",
        ],
        "free_capabilities": {
            "image_generation": "/media/imagem-gratis (Pollinations, sem chave)",
            "tts_android": "Android TTS nativo no app (offline/voz do sistema)",
            "hosting": "Render free tier + keepalive workflow (/health)",
        },
        "server_time": _dt.datetime.now().isoformat(),
        "build_timestamp": _dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
    }


@app.get("/mt5/pull")
def mt5_pull(x_token: str = Header(None), simbolo: str = None):
    _validar_token(x_token)
    if not fila_ordens_online:
        return {"status": "IDLE"}

    # 06/12/2026 - CORRECAO DE ENTREGA: a fila e UNICA e cada grafico do MT5 faz
    # o seu poll. Sem filtrar, o primeiro grafico a perguntar consumia a ordem
    # de outro simbolo e o EA a descartava ("comando ignorado | ativo=..."),
    # perdendo a ordem. MEDIDO em 06/12/2026 23:40:47 com a ordem SELL BTCUSD
    # id fe4bbdae-... entregue ao grafico DOGEUSD.
    # O EA passa a enviar ?simbolo=<o seu _Symbol>; a ordem so sai da fila para
    # quem e o dono dela. CLOSE_ALL (e ativo=ALL) valem para qualquer grafico.
    alvo = str(simbolo or "").upper().strip()
    if alvo:
        escolhido = None
        for i, o in enumerate(fila_ordens_online):
            if not isinstance(o, dict):
                continue
            ativo_o = str(o.get("ativo", "")).upper().strip()
            if o.get("acao") == "CLOSE_ALL" or ativo_o in ("ALL", alvo):
                escolhido = i
                break
        if escolhido is None:
            return {"status": "IDLE", "para": alvo}
        ordem = fila_ordens_online.pop(escolhido)
    else:
        ordem = fila_ordens_online.pop(0)
    # Marca como entregue ao consumidor (EA) e persiste fila restante
    if isinstance(ordem, dict):
        ordem = {**ordem, "status": "ENTREGUE_EA", "entregue_em": time.time()}
        try:
            _ORDENS_RECENTES[ordem.get("id", "")] = dict(ordem)
        except Exception:
            pass
    _salvar_fila_persistida()
    return ordem


# ============================================================================
# PONTE DE DESENHO NO GRAFICO DO MT5 (Android -> fila -> EA CopilotChartPainter)
# ============================================================================
class GraficoDesenhoPayload(BaseModel):
    simbolo: str = ""
    acao: str = "DESENHAR"
    timeframe: str = ""
    direcao: str = "NEUTRO"
    nome: str = ""
    entrada: Optional[float] = None
    stop: Optional[float] = None
    alvo1: Optional[float] = None
    alvo2: Optional[float] = None
    confianca: int = 0
    rr1: Optional[float] = None
    rr2: Optional[float] = None
    racional: str = ""
    origem: str = "ANDROID_MASCOTE_GRAFICO"
    criado_em: Optional[int] = None


_FILA_GRAFICO = _deque(maxlen=200)
_LOCK_GRAFICO = _threading.Lock()


@app.post("/grafico/desenhar")
def grafico_desenhar(payload: GraficoDesenhoPayload, x_token: str = Header(None)):
    """Recebe o cenario montado pelo mascote e enfileira para o EA do MT5 desenhar."""
    _validar_token(x_token)
    acao = (payload.acao or "DESENHAR").upper().strip()
    simbolo = (payload.simbolo or "").upper().strip()
    if not simbolo:
        raise HTTPException(status_code=400, detail="simbolo obrigatorio")

    item = {
        "id": "G-" + str(uuid.uuid4())[:8],
        "ts": time.time(),
        "simbolo": simbolo,
        "acao": acao,
        "timeframe": payload.timeframe,
        "direcao": (payload.direcao or "NEUTRO").upper().strip(),
        "nome": payload.nome,
        "entrada": payload.entrada,
        "stop": payload.stop,
        "alvo1": payload.alvo1,
        "alvo2": payload.alvo2,
        "confianca": payload.confianca,
        "rr1": payload.rr1,
        "rr2": payload.rr2,
        "racional": payload.racional,
        "origem": payload.origem,
        "criado_em": payload.criado_em,
    }

    with _LOCK_GRAFICO:
        if acao == "LIMPAR":
            # Descarta desenhos pendentes do mesmo ativo; a limpeza vale como comando.
            for pendente in [x for x in _FILA_GRAFICO if x.get("simbolo") == simbolo]:
                try:
                    _FILA_GRAFICO.remove(pendente)
                except ValueError:
                    pass
        _FILA_GRAFICO.append(item)

    return {"enfileirado": True, "acao": acao, "simbolo": simbolo, "id": item["id"]}


@app.get("/grafico/pull")
def grafico_pull(x_token: str = Header(None), simbolo: str = None):
    """Consumido pelo EA do MT5: devolve o proximo desenho do simbolo do grafico."""
    _validar_token(x_token)
    alvo = str(simbolo or "").upper().strip()
    with _LOCK_GRAFICO:
        if not _FILA_GRAFICO:
            return {"status": "IDLE"}
        escolhido = None
        for i, o in enumerate(_FILA_GRAFICO):
            if not alvo or str(o.get("simbolo", "")).upper() == alvo:
                escolhido = i
                break
        if escolhido is None:
            return {"status": "IDLE", "para": alvo}
        item = _FILA_GRAFICO[escolhido]
        try:
            _FILA_GRAFICO.remove(item)
        except ValueError:
            return {"status": "IDLE"}
    return {"status": "OK", "grafico": item}


@app.get("/grafico/fila")
def grafico_fila(x_token: str = Header(None)):
    _validar_token(x_token)
    with _LOCK_GRAFICO:
        return {"pendentes": list(_FILA_GRAFICO), "total": len(_FILA_GRAFICO)}


@app.post("/emergency/kill")
@app.get("/emergency/kill")
def kill_switch(x_token: str = Header(None)):
    _validar_token(x_token)
    global EMERGENCY_STOP
    EMERGENCY_STOP = True
    # 1) Limpa fila e enfileira CLOSE_ALL na MT5 (a EA consome e fecha tudo)
    fila_ordens_online.clear()
    fila_ordens_online.append({
        "id": "KILL-" + str(uuid.uuid4())[:8],
        "ts": time.time(),
        "origem": "kill_switch",
        "acao": "CLOSE_ALL",
        "ativo": "ALL",
        "volume": 0,
        "corretora": "MT5",
        "sl_pontos": 0,
        "tp_pontos": 0,
        "status": "PENDENTE",
    })
    _salvar_fila_persistida()
    # 2) Dispara fechamento emergencial em todas as outras corretoras (CCXT/Alpaca/Webhook);
    #    MT5 nao entra aqui para evitar CLOSE_ALLs duplicados na fila do EA.
    detalhe = mbr.fechar_todas_corretoras_emergencia(fila_mt5_ref=None)
    # O `detalhe` vem do roteador e carrega texto de excecao de cada corretora
    # (py/stack-trace-exposure se voltar na resposta). Vai para o LOG; a
    # resposta diz que o fechamento foi disparado, sem citar o erro interno.
    log.warning("kill-switch: %s", detalhe)
    return {"status": "EMERGENCY_STOP_ACTIVE",
            "detalhe_corretoras": "fechamento disparado em todas as corretoras (detalhe no log do hub)"}


@app.post("/emergency/reset")
@app.get("/emergency/reset")
def reset_kill(x_token: str = Header(None)):
    _validar_token(x_token)
    global EMERGENCY_STOP
    EMERGENCY_STOP = False
    timestamps_ordens.clear()
    return {"status": "SYSTEM_READY"}


# ============================================================================
# ALWAYS-ONLINE HUB v5.0 — Command Center: Telemetria ao vivo sem reload,
# botoes de acao rapida, persistencia em disco e historico de eventos
# ============================================================================
import threading as _threading
from collections import deque as _deque
from typing import Dict, Any
from pathlib import Path as _Path
from fastapi.responses import HTMLResponse, JSONResponse

_FUSO_BR = _tz(_td(hours=-3))
_COPILOT_TOKEN = os.environ.get("COPILOT_TOKEN", "").strip()


def _token_confere(x_copilot_token: Optional[str] = None, x_token: Optional[str] = None, authorization: Optional[str] = None) -> bool:
    """Aceita X-Copilot-Token, x-token ou Authorization: Bearer <token> igualmente."""
    if not _COPILOT_TOKEN:
        return True
    for cand in (x_copilot_token, x_token):
        if cand and cand.strip() == _COPILOT_TOKEN:
            return True
    if authorization:
        auth = authorization.strip()
        if auth.lower().startswith("bearer "):
            return auth[7:].strip() == _COPILOT_TOKEN
        return auth == _COPILOT_TOKEN
    return False


def _exigir_token(x_copilot_token: Optional[str] = None, x_token: Optional[str] = None, authorization: Optional[str] = None):
    if not _token_confere(x_copilot_token, x_token, authorization):
        raise HTTPException(status_code=401, detail="Token inválido ou ausente (X-Copilot-Token). Informe o COPILOT_TOKEN configurado no Render.")
_STATE_FILE = _Path(__file__).resolve().parent / "hub_persistent_state.json"

_ESTADO_DISPOSITIVOS: Dict[str, Any] = {}
_FILA_COMANDOS_MASCOTE = _deque(maxlen=50)
_HISTORICO_EVENTOS = _deque(maxlen=30)
_LOCK_MASCOTE = _threading.Lock()


def _agora_br() -> str:
    return _dt.now(_FUSO_BR).strftime("%d/%m/%Y %H:%M:%S")


def _salvar_estado_disco():
    try:
        dados = {
            "dispositivos": _ESTADO_DISPOSITIVOS,
            "fila": list(_FILA_COMANDOS_MASCOTE),
            "historico": list(_HISTORICO_EVENTOS),
        }
        _STATE_FILE.write_text(json.dumps(dados, ensure_ascii=False, indent=2), encoding="utf-8")
    except Exception:
        pass


def _carregar_estado_disco():
    if not _STATE_FILE.exists():
        return
    try:
        dados = json.loads(_STATE_FILE.read_text(encoding="utf-8"))
        _ESTADO_DISPOSITIVOS.update(dados.get("dispositivos", {}))
        _FILA_COMANDOS_MASCOTE.extend(dados.get("fila", []))
        _HISTORICO_EVENTOS.extend(dados.get("historico", []))
    except Exception:
        pass


_carregar_estado_disco()


class HeartbeatPayload(BaseModel):
    dispositivo: str = "R9XY1016R6V"
    status: str = "VIVO_ONLINE"
    timestamp: Optional[float] = None
    telemetria: Dict[str, Any] = {}


class ComandoPayload(BaseModel):
    comando: str = "FALAR"
    payload: str = ""
    origem: str = "CONSOLE_WEB"


def _snapshot_dados():
    agora = time.time()
    dispositivos = {}
    for dev_id, info in _ESTADO_DISPOSITIVOS.items():
        ts = info.get("timestamp_unix", agora)
        segundos = int(agora - ts)
        dispositivos[dev_id] = {
            **info,
            "online_real": segundos <= 45,
            "segundos_atras": segundos,
        }
    return {
        "servidor_br": _agora_br(),
        "dispositivos": dispositivos,
        "fila_pendentes": list(_FILA_COMANDOS_MASCOTE),
        "historico": list(_HISTORICO_EVENTOS),
    }


@app.get("/api/live-snapshot")
def live_snapshot(x_copilot_token: Optional[str] = Header(default=None), x_token: Optional[str] = Header(default=None), authorization: Optional[str] = Header(default=None)):
    _exigir_token(x_copilot_token, x_token, authorization)
    return _snapshot_dados()


@app.post("/heartbeat")
def heartbeat_android(payload: HeartbeatPayload):
    agora = time.time()
    with _LOCK_MASCOTE:
        _ESTADO_DISPOSITIVOS[payload.dispositivo] = {
            "status": payload.status,
            "ultimo_pulso_br": _agora_br(),
            "timestamp_unix": agora,
            "telemetria": payload.telemetria,
        }
        proximo = _FILA_COMANDOS_MASCOTE.popleft() if _FILA_COMANDOS_MASCOTE else None
        if proximo:
            _HISTORICO_EVENTOS.appendleft({
                "hora": _agora_br(),
                "tipo": "ENTREGUE_AO_MASCOTE",
                "detalhe": f"[{proximo['comando']}] {proximo['payload']} (via {proximo.get('origem', 'WEB')})",
            })
        _salvar_estado_disco()
    resposta = {"ok": True, "servidor_br": _agora_br()}
    if proximo:
        resposta["comando"] = proximo["comando"]
        resposta["payload"] = proximo["payload"]
    return JSONResponse(content=resposta)


@app.post("/comando")
def comando_mascote(cmd: ComandoPayload, x_copilot_token: Optional[str] = Header(default=None), x_token: Optional[str] = Header(default=None), authorization: Optional[str] = Header(default=None)):
    _exigir_token(x_copilot_token, x_token, authorization)
    with _LOCK_MASCOTE:
        item = {
            "comando": cmd.comando.upper(),
            "payload": cmd.payload,
            "origem": cmd.origem,
            "criado_em": _agora_br(),
        }
        _FILA_COMANDOS_MASCOTE.append(item)
        _HISTORICO_EVENTOS.appendleft({
            "hora": _agora_br(),
            "tipo": "ENFILEIRADO",
            "detalhe": f"[{item['comando']}] {item['payload']} (origem: {item['origem']})",
        })
        _salvar_estado_disco()
    return {"enfileirado": True, "item": item}


@app.get("/mascote/fila")
def mascote_fila_status():
    return _snapshot_dados()


# ============================================================================
# ALWAYS-ONLINE HUB v5.0 — CAMADA SOCIAL MULTIUSUÁRIO
# Permite que diferentes aparelhos com o mesmo APK apareçam no Hub e
# conversem/enviem mensagens uns para os outros em tempo real.
# ============================================================================
_MENSAGENS_SOCIAIS = _deque(maxlen=60)
_CAIXA_ENTRADA: Dict[str, _deque] = {}


class SocialPingPayload(BaseModel):
    remetente_id: str
    remetente_nome: str = "Piloto"
    destinatario_id: str  # ID do destinatário ou "TODOS" para o mural global
    tipo: str = "MENSAGEM"  # "MENSAGEM", "PRESENTE_XP", "EMOJI"
    conteudo: str = ""


@app.post("/social/enviar")
def enviar_interacao_social(dados: SocialPingPayload):
    evento = {
        "hora": _agora_br(),
        "remetente_id": dados.remetente_id,
        "remetente_nome": dados.remetente_nome,
        "destinatario_id": dados.destinatario_id,
        "tipo": dados.tipo,
        "conteudo": dados.conteudo,
    }
    with _LOCK_MASCOTE:
        _MENSAGENS_SOCIAIS.appendleft(evento)

        def _entregar(para_id: str):
            if para_id not in _CAIXA_ENTRADA:
                _CAIXA_ENTRADA[para_id] = _deque(maxlen=20)
            _CAIXA_ENTRADA[para_id].append(evento)

        if dados.destinatario_id == "TODOS":
            for dev_id in list(_ESTADO_DISPOSITIVOS.keys()):
                if dev_id != dados.remetente_id:
                    _entregar(dev_id)
        else:
            _entregar(dados.destinatario_id)

        _HISTORICO_EVENTOS.appendleft({
            "hora": _agora_br(),
            "tipo": "SOCIAL",
            "detalhe": f"💬 {dados.remetente_nome} -> {dados.destinatario_id}: {dados.conteudo}",
        })
        _salvar_estado_disco()
    return {"enviado": True, "evento": evento}


@app.get("/social/feed/{usuario_id}")
def ler_feed_social(usuario_id: str):
    agora = time.time()
    usuarios_online = []
    with _LOCK_MASCOTE:
        for dev_id, info in _ESTADO_DISPOSITIVOS.items():
            if (agora - info.get("timestamp_unix", 0)) <= 60:
                tel = info.get("telemetria", {}) or {}
                usuarios_online.append({
                    "id": dev_id,
                    "apelido": tel.get("apelido", dev_id),
                    "nivel": tel.get("nivelRpg", 1),
                    "skin": tel.get("skin", "ROBO"),
                    "modo": tel.get("modo", "LIVRE"),
                })
        inbox = _CAIXA_ENTRADA.get(usuario_id)
        novas = list(inbox) if inbox else []
        if inbox is not None:
            inbox.clear()

    return {
        "usuarios_online": usuarios_online,
        "novas_mensagens_diretas": novas,
        "mural_global": list(_MENSAGENS_SOCIAIS)[:15],
    }


@app.get("/", response_class=HTMLResponse)
def painel_v5():
    html = """<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Copilot Ultra 3D — Command Center v13.0</title>
<style>
:root{--bg:#060911;--card:#0F1626;--border:#1E2D4A;--cyan:#00E5FF;--purple:#7C4DFF;--gold:#FFD600;--green:#00E676;--red:#FF1744;--text:#F8FAFC;--muted:#94A3B8}
*{box-sizing:border-box}
body{background:var(--bg);color:var(--text);font-family:'Segoe UI',system-ui,sans-serif;margin:0;padding:18px}
.wrap{max-width:860px;margin:0 auto}
.header{display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;border-bottom:1px solid var(--border);padding-bottom:14px}
.header h1{margin:0;font-size:1.35rem;color:var(--cyan);letter-spacing:1px}
.clock{font-family:monospace;color:var(--gold);background:var(--card);padding:6px 12px;border-radius:8px;border:1px solid var(--border);font-size:0.85rem}
.card{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:18px;margin-top:16px;box-shadow:0 10px 30px rgba(0,0,0,0.45)}
.card h3{margin:0 0 12px 0;font-size:0.95rem;text-transform:uppercase;letter-spacing:0.8px;color:var(--cyan)}
.dev-header{display:flex;justify-content:space-between;align-items:center;margin-bottom:12px}
.badge{padding:4px 12px;border-radius:20px;font-size:0.75rem;font-weight:bold}
.badge-on{background:rgba(0,230,118,0.15);color:var(--green);border:1px solid var(--green)}
.badge-off{background:rgba(255,23,68,0.15);color:var(--red);border:1px solid var(--red)}
.grid-stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:10px;margin:12px 0}
.stat{background:#080C16;border:1px solid #19253D;border-radius:10px;padding:10px;text-align:center}
.stat span{display:block;font-size:0.7rem;color:var(--muted);margin-bottom:4px}
.stat strong{font-family:monospace;font-size:1.05rem;color:var(--text)}
.xp-bar{background:#080C16;height:9px;border-radius:6px;overflow:hidden;margin-top:8px}
.xp-fill{background:linear-gradient(90deg,var(--cyan),var(--purple));height:100%;transition:width .4s ease}
.quick-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(135px,1fr));gap:8px;margin-bottom:12px}
.btn-quick{background:#152036;color:var(--text);border:1px solid var(--border);padding:10px;border-radius:10px;cursor:pointer;font-weight:600;font-size:0.8rem;transition:.2s}
.btn-quick:hover{border-color:var(--cyan);color:var(--cyan)}
input,select{width:100%;background:#080C16;border:1px solid var(--border);color:var(--text);padding:12px;border-radius:10px;margin-top:8px;font-size:0.95rem}
.btn-send{width:100%;background:linear-gradient(90deg,var(--cyan),#00B0FF);color:#000;font-weight:bold;border:none;padding:13px;border-radius:10px;margin-top:12px;cursor:pointer;font-size:0.95rem}
.log-list{list-style:none;padding:0;margin:0;max-height:230px;overflow-y:auto;font-family:monospace;font-size:0.82rem}
.log-list li{padding:8px 10px;border-bottom:1px solid #162035;display:flex;justify-content:space-between;gap:10px}
.muted{color:var(--muted);font-size:0.82rem}
</style>
</head>
<body>
<div class="wrap">
<div class="header">
<h1>🛰️ COPILOT ULTRA 3D — COMMAND CENTER v13.0</h1>
<div class="clock" id="relogioBr">Sincronizando BRT...</div>
</div>

<div id="painelDispositivos"><div class="card"><p class="muted">Conectando ao fluxo em tempo real...</p></div></div>

<div class="card">
<h3>⚡ Ações Rápidas &amp; Controle Remoto</h3>
<div class="quick-grid">
<button class="btn-quick" onclick="dispararRapido('MODO','TRADERS')">📈 Modo TRADERS</button>
<button class="btn-quick" onclick="dispararRapido('MODO','LIVRE')">🟢 Modo LIVRE</button>
<button class="btn-quick" onclick="dispararRapido('MODO','TAREFAS')">📋 Modo TAREFAS</button>
<button class="btn-quick" onclick="dispararRapido('MODO','VIGILANCIA')">👁️ Vigilância</button>
<button class="btn-quick" onclick="dispararRapido('FALAR','Status quântico verificado. Sistemas em potência máxima.')">⚛️ Ping de Voz</button>
<button class="btn-quick" onclick="dispararRapido('RADAR','SCAN_NOW')">📡 Escanear Radar</button>
</div>
<select id="cmdTipo">
<option value="FALAR">🔊 Falar no Celular (TTS + Balão)</option>
<option value="ALERTA">🚨 Alerta Prioritário na Tela</option>
<option value="MODO">⚙️ Trocar Modo de Trabalho</option>
<option value="RADAR">📡 Varredura de Radar</option>
</select>
<input type="text" id="cmdTexto" placeholder="Digite a mensagem para o mascote falar..." />
<input type="password" id="cmdToken" placeholder="Token de segurança (X-Copilot-Token)" />
<button class="btn-send" onclick="salvarToken()">🔑 Salvar Token</button>
<p id="tokenStatus" class="muted" style="margin-top:6px;"></p>
<button class="btn-send" onclick="enviarCustom()">ENVIAR PARA O MASCOTE AGORA</button>
<p id="feedbackEnvio" class="muted" style="margin-top:10px;"></p>
</div>

<div class="card">
<h3>📥 Fila Pendente (<span id="qtdFila">0</span>) &amp; Histórico ao Vivo</h3>
<ul class="log-list" id="listaLogs"><li class="muted">Carregando...</li></ul>
</div>
</div>

<script>
const tokenInput = document.getElementById('cmdToken');
const tokenStatus = document.getElementById('tokenStatus');
function atualizarStatusToken() {
    const t = tokenInput.value.trim();
    if (tokenStatus) {
        tokenStatus.innerText = t ? '🔑 Token salvo neste navegador' : '🔒 Informe o token (COPILOT_TOKEN do Render)';
        tokenStatus.style.color = t ? '#00E676' : '#FACC15';
    }
}
function salvarToken() {
    localStorage.setItem('copilot_hub_token', tokenInput.value.trim());
    atualizarStatusToken();
    atualizarPainel();
}
function tokenHeaders(extra) {
    const h = Object.assign({}, extra || {});
    const t = tokenInput.value.trim();
    if (t) { h['X-Copilot-Token'] = t; h['x-token'] = t; }
    return h;
}
tokenInput.value = localStorage.getItem('copilot_hub_token') || '';
tokenInput.addEventListener('input', () => { localStorage.setItem('copilot_hub_token', tokenInput.value.trim()); atualizarStatusToken(); });
tokenInput.addEventListener('change', () => localStorage.setItem('copilot_hub_token', tokenInput.value.trim()));
atualizarStatusToken();

async function enviarParaHub(comando, payload) {
    const feedback = document.getElementById('feedbackEnvio');
    const token = tokenInput.value.trim();
    feedback.innerText = '⏳ Transmitindo para o Hub...';
    try {
        const headers = tokenHeaders({ 'Content-Type': 'application/json' });
        const res = await fetch('/comando', {
            method: 'POST',
            headers: headers,
            body: JSON.stringify({ comando: comando, payload: payload, origem: 'CONSOLE_V5' })
        });
        if (res.ok) {
            feedback.innerText = '✅ [' + comando + '] "' + payload + '" enviado! Entrega no próximo pulso.';
            atualizarPainel();
        } else {
            const err = await res.json().catch(() => ({}));
            feedback.innerText = res.status === 401
                ? '🔒 Bloqueado (401): informe o COPILOT_TOKEN configurado no Render para liberar o controle remoto.'
                : '❌ Bloqueado: ' + (err.detail || res.status);
        }
    } catch (e) {
        feedback.innerText = '❌ Erro de rede ao contactar o servidor.';
    }
}
function dispararRapido(comando, payload) { enviarParaHub(comando, payload); }
function enviarCustom() {
    const tipo = document.getElementById('cmdTipo').value;
    const texto = document.getElementById('cmdTexto').value.trim();
    if (!texto) { document.getElementById('feedbackEnvio').innerText = '⚠️ Escreva uma mensagem.'; return; }
    enviarParaHub(tipo, texto);
    document.getElementById('cmdTexto').value = '';
}
async function atualizarPainel() {
    try {
        const res = await fetch('/api/live-snapshot', { headers: tokenHeaders() });
        if (res.status === 401) {
            document.getElementById('listaLogs').innerHTML = '<li class="muted">🔒 Informe o COPILOT_TOKEN configurado no Render (campo acima) para ver o dispositivo conectado.</li>';
            return;
        }
        if (!res.ok) return;
        const data = await res.json();
        document.getElementById('relogioBr').innerText = '🕒 ' + data.servidor_br;
        document.getElementById('qtdFila').innerText = data.fila_pendentes.length;
        const devs = Object.entries(data.dispositivos);
        const container = document.getElementById('painelDispositivos');
        if (devs.length === 0) {
            container.innerHTML = '<div class="card"><p class="muted">Nenhum dispositivo conectado ainda.</p></div>';
        } else {
            container.innerHTML = devs.map(([id, info]) => {
                const t = info.telemetria || {};
                const modo = t.modo || 'LIVRE';
                const lv = t.nivelRpg || 1;
                const xp = t.xpAtual || 0;
                const prox = Math.max(t.xpProximoNivel || 100, 1);
                const pct = Math.min(Math.round((xp / prox) * 100), 100);
                const badge = info.online_real
                    ? '<span class="badge badge-on">● VIVO ONLINE (' + info.segundos_atras + 's atrás)</span>'
                    : '<span class="badge badge-off">● AGUARDANDO PULSO (' + info.segundos_atras + 's)</span>';
                const card = '<div class="card"><div class="dev-header">' + badge +
                    '<span style="font-family:monospace;color:var(--gold);font-weight:bold;">📱 ' + id + '</span></div>' +
                    '<div class="muted">Último heartbeat: <strong>' + info.ultimo_pulso_br + '</strong></div>' +
                    '<div class="grid-stats">' +
                    '<div class="stat"><span>MODO ATIVO</span><strong style="color:var(--cyan);">' + modo + '</strong></div>' +
                    '<div class="stat"><span>NÍVEL RPG</span><strong style="color:var(--gold);">Lv. ' + lv + '</strong></div>' +
                    '<div class="stat"><span>PROGRESSO XP</span><strong>' + xp + ' / ' + prox + ' (' + pct + '%)</strong></div>' +
                    '</div>' +
                    '<div class="xp-bar"><div class="xp-fill" style="width:' + pct + '%"></div></div>' +
                    '</div>';
                return card;
            }).join('');
        }
        const logs = [
            ...data.fila_pendentes.map(f => '<li><span style="color:var(--gold);">⏳ [FILA] [' + f.comando + '] ' + f.payload +
                '</span><span class="muted">' + f.criado_em + '</span></li>'),
            ...data.historico.map(h => '<li><span>' + (h.tipo === 'ENTREGUE_AO_MASCOTE' ? '✅' : '📨') + ' ' + h.detalhe +
                '</span><span class="muted">' + h.hora + '</span></li>')
        ].join('') || '<li class="muted">Nenhum evento registrado ainda.</li>';
        document.getElementById('listaLogs').innerHTML = logs;
    } catch (e) {}
}
atualizarPainel();
setInterval(atualizarPainel, 2500);
</script>
</body>
</html>"""
    return HTMLResponse(content=html)



# ============================================================================
# Ponte de IA 100% gratuita (Puter.ai + Pollinations) - sem API key
# ============================================================================
app.include_router(pb.router)


# ============================================================================
# ALWAYS-ONLINE HUB v7.0 - Ranking Global, Clas, Duelos, Backup PQC Zero-Knowledge
# e Escudo Economico MT5. O servidor nunca ve conteudo decifrado (Zero-Knowledge).
# ============================================================================
_BACKUPS_NUVEM_PQC: Dict[str, Any] = {}
_CLAS_ATIVOS: Dict[str, Any] = {}
_DUELOS_ATIVOS = _deque(maxlen=40)
ESCUDO_NOTICIAS_MT5: Dict[str, Any] = {"ativo": False, "motivo": "Mercado normal", "ate_timestamp": 0}


class CloudBackupPayload(BaseModel):
    usuario_id: str
    pacote_pqc_cifrado: str  # Servidor nunca ve o conteudo real (Zero-Knowledge)


class ClaPayload(BaseModel):
    nome_cla: str
    lider_id: str
    lider_nome: str = "Piloto"


class DueloPayload(BaseModel):
    desafiante_id: str
    desafiante_nome: str = "Piloto"
    alvo_id: str
    meta_descricao: str
    xp_apostado: int = 50


class EscudoNoticiasPayload(BaseModel):
    ativo: bool
    motivo: str = "Janela de noticias"
    minutos_duracao: int = 15


@app.post("/v7/backup/salvar")
def salvar_backup_nuvem(dados: CloudBackupPayload):
    pacote = (dados.pacote_pqc_cifrado or "").strip()
    if not pacote:
        raise HTTPException(status_code=400, detail="Pacote vazio.")
    with _LOCK_MASCOTE:
        _BACKUPS_NUVEM_PQC[dados.usuario_id] = {
            "pacote": pacote,
            "atualizado_br": _agora_br(),
        }
        _HISTORICO_EVENTOS.appendleft({
            "hora": _agora_br(),
            "tipo": "BACKUP_PQC",
            "detalhe": f"Backup Zero-Knowledge salvo para {dados.usuario_id}",
        })
        _salvar_estado_disco()
    return {"salvo": True, "usuario_id": dados.usuario_id, "hora": _agora_br()}


@app.get("/v7/backup/restaurar/{usuario_id}")
def restaurar_backup_nuvem(usuario_id: str):
    item = _BACKUPS_NUVEM_PQC.get(usuario_id)
    if not item:
        raise HTTPException(status_code=404, detail="Nenhum backup encontrado para este ID.")
    return {"encontrado": True, **item}


@app.get("/v7/ranking")
def obter_ranking_global():
    lista = []
    for dev_id, info in _ESTADO_DISPOSITIVOS.items():
        tel = info.get("telemetria", {}) or {}
        lista.append({
            "id": dev_id,
            "apelido": tel.get("apelido", dev_id),
            "nivel": tel.get("nivelRpg", 1),
            "patente": tel.get("patente", "Recruta Neural"),
            "titulo": tel.get("tituloAtivo", tel.get("patente", "Recruta Neural")),
            "xp": tel.get("xpAtual", 0),
            "cla": tel.get("cla", "Sem Cla"),
        })
    lista.sort(key=lambda x: (x["nivel"], x["xp"]), reverse=True)
    return {"ranking_top_20": lista[:20], "atualizado_br": _agora_br()}


@app.post("/v7/cla/criar")
def criar_ou_entrar_cla(dados: ClaPayload):
    tag = dados.nome_cla.strip().upper()[:16]
    if not tag:
        raise HTTPException(status_code=400, detail="Nome do cla vazio.")
    with _LOCK_MASCOTE:
        cla = _CLAS_ATIVOS.setdefault(tag, {"nome": tag, "membros": [], "xp_coletivo": 0})
        if dados.lider_id not in cla["membros"]:
            cla["membros"].append(dados.lider_id)
            cla["xp_coletivo"] += 100
        _salvar_estado_disco()
    return {"ok": True, "cla": cla}


@app.get("/v7/cla/listar")
def listar_clas():
    return {"clas": list(_CLAS_ATIVOS.values()), "atualizado_br": _agora_br()}


@app.post("/v7/duelo/desafiar")
def criar_duelo(dados: DueloPayload):
    duelo = {
        "id": f"DUEL-{int(time.time())}",
        "desafiante": dados.desafiante_nome,
        "desafiante_id": dados.desafiante_id,
        "alvo_id": dados.alvo_id,
        "meta": dados.meta_descricao,
        "xp": dados.xp_apostado,
        "status": "ABERTO",
        "criado_br": _agora_br(),
    }
    with _LOCK_MASCOTE:
        _DUELOS_ATIVOS.appendleft(duelo)
        if dados.alvo_id not in _CAIXA_ENTRADA:
            _CAIXA_ENTRADA[dados.alvo_id] = _deque(maxlen=20)
        _CAIXA_ENTRADA[dados.alvo_id].append({
            "hora": _agora_br(),
            "remetente_id": dados.desafiante_id,
            "remetente_nome": dados.desafiante_nome,
            "tipo": "DUELO_PVP",
            "conteudo": f"Desafio de Arena ({dados.xp_apostado} XP): {dados.meta_descricao}",
        })
        _HISTORICO_EVENTOS.appendleft({
            "hora": _agora_br(),
            "tipo": "DUELO_PVP",
            "detalhe": f"{dados.desafiante_nome} desafiou {dados.alvo_id} ({dados.xp_apostado} XP)",
        })
        _salvar_estado_disco()
    return {"criado": True, "duelo": duelo}


@app.get("/v7/duelo/listar")
def listar_duelos():
    return {"duelos": list(_DUELOS_ATIVOS)}


@app.post("/v7/mt5/escudo")
def configurar_escudo_mt5(dados: EscudoNoticiasPayload, x_copilot_token: Optional[str] = Header(default=None), x_token: Optional[str] = Header(default=None), authorization: Optional[str] = Header(default=None)):
    _exigir_token(x_copilot_token, x_token, authorization)
    ESCUDO_NOTICIAS_MT5["ativo"] = dados.ativo
    ESCUDO_NOTICIAS_MT5["motivo"] = dados.motivo
    ESCUDO_NOTICIAS_MT5["ate_timestamp"] = time.time() + (dados.minutos_duracao * 60) if dados.ativo else 0
    _HISTORICO_EVENTOS.appendleft({
        "hora": _agora_br(),
        "tipo": "ESCUDO_MT5",
        "detalhe": f"{'ATIVADO' if dados.ativo else 'DESATIVADO'}: {dados.motivo}",
    })
    return {"escudo": ESCUDO_NOTICIAS_MT5}


@app.get("/v7/mt5/escudo")
def consultar_escudo_mt5():
    if ESCUDO_NOTICIAS_MT5["ativo"] and time.time() > ESCUDO_NOTICIAS_MT5["ate_timestamp"]:
        ESCUDO_NOTICIAS_MT5["ativo"] = False
        ESCUDO_NOTICIAS_MT5["motivo"] = "Janela de noticia encerrada"
    return ESCUDO_NOTICIAS_MT5


# --- pqc-backup persistente (Zero-Knowledge, por registro) ---
# O backup NAO e mais um arquivo cujo NOME sai do corpo do pedido HTTP.
# Uma expressao de caminho montada a partir de entrada de requisicao e
# exatamente o que py/path-injection mede, e normalizar o nome
# (`basename`/`normpath`/`startswith`) nao e reconhecido como saneador: o
# alerta continuava aberto. Aqui o `user_id` e a CHAVE de um registro em
# SQLite e o valor vai como parametro de consulta, entao nao existe caminho
# derivado de entrada em lugar nenhum. Escrita e leitura ficam atomicas.
import sqlite3 as _sqlite3

from pathlib import Path as _PqcPath

_PQC_VAULT_DIR = _PqcPath(os.getenv("COPILOT_VAULT_DIR", "/tmp/copilot_cloud_vault"))
_PQC_VAULT_DIR.mkdir(parents=True, exist_ok=True)
_PQC_DB = str(_PQC_VAULT_DIR / "cofre.sqlite3")


def _cofre_conexao() -> "_sqlite3.Connection":
    """Conexao do cofre, criando a tabela na primeira vez."""
    con = _sqlite3.connect(_PQC_DB, timeout=10)
    con.execute(
        "CREATE TABLE IF NOT EXISTS backups ("
        " user_id TEXT PRIMARY KEY,"
        " apelido TEXT NOT NULL,"
        " encrypted_blob TEXT NOT NULL,"
        " timestamp INTEGER NOT NULL)"
    )
    return con


def _id_cofre(user_id: str) -> str:
    """Identificador do cofre: RECUSADO se nao for alfanumerico de 8 a 64."""
    if not isinstance(user_id, str) or not user_id.isalnum() or not (8 <= len(user_id) <= 64):
        raise HTTPException(status_code=400, detail="Identificador invalido.")
    return user_id


class PqcCloudBackupPayload(BaseModel):
    user_id: str
    apelido: str = "Piloto"
    encrypted_blob: str
    timestamp: int = 0

@app.post("/v7/pqc-backup")
async def salvar_pqc_backup(payload: PqcCloudBackupPayload):
    if len(payload.user_id) < 8 or not payload.encrypted_blob:
        raise HTTPException(status_code=400, detail="Identificador ou pacote invalido.")
    safe_id = _id_cofre("".join(c for c in payload.user_id if c.isalnum())[:64])
    registro = {
        "user_id": safe_id,
        "apelido": (payload.apelido or "Piloto")[:40],
        "encrypted_blob": payload.encrypted_blob,
        "timestamp": payload.timestamp or int(time.time() * 1000),
    }
    con = _cofre_conexao()
    try:
        con.execute(
            "INSERT INTO backups (user_id, apelido, encrypted_blob, timestamp)"
            " VALUES (?, ?, ?, ?)"
            " ON CONFLICT(user_id) DO UPDATE SET"
            " apelido=excluded.apelido,"
            " encrypted_blob=excluded.encrypted_blob,"
            " timestamp=excluded.timestamp",
            (registro["user_id"], registro["apelido"],
             registro["encrypted_blob"], registro["timestamp"]),
        )
        con.commit()
    finally:
        con.close()
    return {"ok": True, "user_id": safe_id, "salvo_em": registro["timestamp"]}

@app.get("/v7/pqc-backup/{user_id}")
async def restaurar_pqc_backup(user_id: str):
    safe_id = _id_cofre("".join(c for c in user_id if c.isalnum())[:64])
    con = _cofre_conexao()
    try:
        linha = con.execute(
            "SELECT user_id, apelido, encrypted_blob, timestamp"
            " FROM backups WHERE user_id = ?",
            (safe_id,),
        ).fetchone()
    finally:
        con.close()
    if linha is None:
        raise HTTPException(status_code=404, detail="Nenhum progresso encontrado na nuvem.")
    return {"user_id": linha[0], "apelido": linha[1],
            "encrypted_blob": linha[2], "timestamp": linha[3]}

# -*- coding: utf-8 -*-
"""Ponte MT5: a VM (24/7, sem terminal) repassa leituras ao gateway do PC.

O APK fala com o Worker -> VM. A VM nao tem MetaTrader, entao as rotas que
dependem do terminal respondiam "sem terminal" e o cabecalho do app mostrava
`EA: sem terminal` / `MT5 desconectado` mesmo com o app conectado.

O PC do operador tem o MT5. Um quick tunnel do PC publica o gateway local
(`127.0.0.1:9027`) e escreve o endereco em `pc_upstream.txt`. Aqui as LEITURAS
(GET/HEAD) sao encaminhadas para o PC com o token do PC injetado no
`Authorization`. Se o PC estiver desligado/offline, a resposta local continua
valendo - degradacao explicita, sem 500 e sem derrubar a sessao do usuario.

Regras de seguranca:
  - somente GET/HEAD: nenhum comando de trade atravessa a ponte;
  - o token de sessao do usuario NUNCA vai para o PC; ele e trocado pelo
    token do gateway do PC, lido de `pc_token.txt`;
  - rotas de autenticacao, calendario publico, planos e docs ficam locais;
  - falha do PC nao vira erro para o app: cai no handler local.
"""

from __future__ import annotations

import json
import os
import socket
import time
import urllib.error
import urllib.request
from pathlib import Path
from urllib.parse import quote

from fastapi import Request
from fastapi.responses import Response

#: Diretorio montado no container (host: /home/ubuntu/.config/xau).
BRIDGE_DIR = Path(os.environ.get("XAU_PC_BRIDGE_DIR", "/app/config-xau"))
UPSTREAM_FILE = BRIDGE_DIR / "pc_upstream.txt"
TOKEN_FILE = BRIDGE_DIR / "pc_token.txt"

#: Cache curto da configuracao: o contrato e um arquivo pequeno, e reler a
#: cada polling de 2 s seria desperdicio.
_CONFIG_TTL = 2.0
_config_cache: dict[str, object] = {"at": 0.0, "url": "", "token": ""}

#: Depois de uma falha, nao tenta de novo por este intervalo. Sem isso, com o
#: PC desligado, cada polling esperaria o timeout inteiro.
_FAIL_COOLDOWN = 25.0
_fail_until = 0.0

#: Timeout total da chamada ao PC (conexao + leitura). O terminal do PC as
#: vezes demora alguns segundos para responder o heartbeat; 4 s era curto e
#: 10 s ficou no limite: MEDIDO 23/12/2026, a primeira chamada fria de
#: /api/ea/status pelo Worker levou 9,98 s (depois, 0,3 s). 15 s da folga
#: sem prender o app, porque falha de conexao real ainda cai no cooldown.
PROXY_TIMEOUT = 15.0

#: `/api/universal/assets` devolve o catalogo completo da corretora (~4,5 MB)
#: e leva ~6 s para montar no PC: timeout proprio, bem maior.
TIMEOUT_POR_ROTA = {"/api/universal/assets": 25.0}

#: Unica escrita que atravessa a ponte: configuracao do motor automatico
#: (par/timeframe/limites), sem enviar ordem nenhuma. O proprio motor valida
#: os campos; start/stop/ordem continuam na VM.
ROTAS_ESCRITA_SEGURAS = {("/api/auto/config", "POST")}


def timeout_para(path: str) -> float:
    for prefixo, segundos in TIMEOUT_POR_ROTA.items():
        if path.startswith(prefixo):
            return segundos
    return PROXY_TIMEOUT

#: Caminhos que NUNCA saem da VM: sessao, saude, dados publicos, planos,
#: documentacao e a rota interna do Worker.
LOCAL_ONLY_PREFIXES = (
    "/api/auth",
    "/api/health",
    "/api/docs",
    "/api/redoc",
    "/api/openapi",
    "/api/publico",
    "/api/economic",
    "/api/subscriptions",
    "/api/mobile",
    "/api/ai/predict",
    "/api/copilot",
    "/_internal",
    "/docs",
    "/redoc",
    "/openapi.json",
)

#: Prefixos que fazem sentido vir do PC (dados do terminal). Qualquer outro
#: GET continua na VM mesmo que a ponte esteja ativa.
PROXY_PREFIXES = (
    "/api/universal",
    "/api/ea",
    "/api/eas",
    "/api/account",
    "/api/positions",
    "/api/mt5",
    "/api/guardian",
    "/api/watchdog",
    "/api/queue",
    "/api/journal",
    "/api/risk",
    "/api/auto/state",
    "/api/auto/config",
    "/api/trade",
    "/api/latencia",
    "/api/status",
    "/api/boot",
    "/api/core",
    "/api/capabilities",
    "/api/connections",
    "/api/intents",
    "/api/models",
    "/api/events",
    "/api/telemetry",
    "/api/chart",
)


def _ler_arquivo(caminho: Path) -> str:
    try:
        return caminho.read_text(encoding="utf-8").strip()
    except (OSError, UnicodeDecodeError):
        return ""


def config() -> tuple[str, str]:
    """(url, token) do PC, com cache curto. Vazio quando nao configurado."""
    agora = time.time()
    if agora - float(_config_cache["at"]) < _CONFIG_TTL:  # type: ignore[arg-type]
        return str(_config_cache["url"]), str(_config_cache["token"])
    url = _ler_arquivo(UPSTREAM_FILE).rstrip("/")
    # O token vem do ambiente do container (arquivo .env.cloud, modo 600),
    # porque o processo roda como usuario sem permissao no diretorio do host.
    token = os.environ.get("XAU_PC_BRIDGE_TOKEN", "").strip() or _ler_arquivo(TOKEN_FILE)
    if not url.startswith("https://"):
        url = ""
    _config_cache.update(at=agora, url=url, token=token)
    return url, token


def habilitado() -> bool:
    url, token = config()
    return bool(url and token)


def deve_encaminhar(path: str, method: str) -> bool:
    """Decide se a requisicao vai para o PC.

    Somente leitura (GET/HEAD), com excecoes que NAO enviam ordem:
    - `/api/auto/config` (POST): configurar par, periodo e limites precisa
      valer no mesmo motor que responde `/api/auto/state`; sem isso a escolha
      do par feita no celular ficava so na VM e o GET (do PC) vinha vazio.
    - `/api/connections/<id>/test` (POST): valida a conexao contra o terminal,
      que so existe no PC. Na VM o handler estourava (502) porque nao tem MT5.

    Ordens, start/stop e qualquer outro comando continuam na VM, onde as
    travas de risco valem.
    """
    metodo = (method or "GET").upper()
    if any(path.startswith(p) for p in LOCAL_ONLY_PREFIXES):
        return False
    if metodo in {"GET", "HEAD"}:
        if not any(path.startswith(p) for p in PROXY_PREFIXES):
            return False
        return habilitado()
    if (path, metodo) in ROTAS_ESCRITA_SEGURAS:
        return habilitado()
    if metodo == "POST" and path.startswith("/api/connections/") and path.endswith("/test"):
        return habilitado()
    return False


def _requisitar(
    url: str,
    token: str,
    headers: dict[str, str],
    timeout: float,
    method: str = "GET",
    body: bytes | None = None,
) -> tuple[int, bytes, str]:
    """Requisicao no PC, sincrona (chamada via thread). Devolve (status, corpo, ctype).

    `HTTPError` e resposta HTTP legitima do PC (401/503 etc.), nao falha de
    rede. Antes ele era capturado como `URLError` la em cima e todo 503 do PC
    (ex.: terminal sem conexao) derrubava a ponte inteira por 25 s.
    """
    pedido = urllib.request.Request(url, data=body, method=method)
    pedido.add_header("Authorization", f"Bearer {token}")
    pedido.add_header("Accept", headers.get("accept", "application/json"))
    if body is not None:
        pedido.add_header("Content-Type", headers.get("content-type", "application/json"))
    pedido.add_header("User-Agent", "XAU-VM-Bridge/1.0")
    try:
        with urllib.request.urlopen(pedido, timeout=timeout) as resposta:  # noqa: S310 - URL vem do arquivo de config
            corpo = resposta.read()
            ctype = resposta.headers.get("Content-Type", "application/json")
            return int(resposta.status), corpo, ctype
    except urllib.error.HTTPError as erro:
        corpo = erro.read()
        ctype = (erro.headers.get("Content-Type", "application/json") if erro.headers else "application/json")
        return int(erro.code), corpo, ctype


def _e_timeout(exc: BaseException) -> bool:
    if isinstance(exc, (TimeoutError, socket.timeout)):
        return True
    if isinstance(exc, urllib.error.URLError) and isinstance(exc.reason, (TimeoutError, socket.timeout)):
        return True
    return False


async def encaminhar(request: Request) -> Response | None:
    """Encaminha a leitura ao PC. None = segue o handler local.

    O chamador ja validou a sessao do usuario; aqui o token do PC substitui o
    token do app para o gateway do PC, que tem banco de sessoes proprio.
    """
    global _fail_until
    path = request.url.path
    if not deve_encaminhar(path, request.method):
        return None
    if time.time() < _fail_until:
        return None

    url_base, token = config()
    # `request.url.path` ja vem DECODIFICADO pelo Starlette (espacos, @, :)
    # e http.client recusa URL com espaco ("URL can't contain control
    # characters" - medido no teste de conexao). Reencoda mantendo as barras.
    destino = f"{url_base}{quote(path, safe='/')}"
    if request.url.query:
        destino += f"?{request.url.query}"

    import asyncio

    metodo = request.method.upper()
    corpo_entrada = await request.body() if metodo not in {"GET", "HEAD"} else None
    timeout = timeout_para(path)
    try:
        status, corpo, ctype = await asyncio.wait_for(
            asyncio.to_thread(
                _requisitar, destino, token, dict(request.headers), timeout, metodo, corpo_entrada
            ),
            timeout=timeout + 1.5,
        )
    except (urllib.error.URLError, TimeoutError, OSError, ValueError) as exc:
        # Timeout de UMA rota lenta nao derruba a ponte inteira: so falha de
        # conexao (PC desligado/tunel morto) merece cooldown global.
        if not _e_timeout(exc):
            _fail_until = time.time() + _FAIL_COOLDOWN
        return None

    # 401/403 do PC significam token do PC desatualizado: nao adianta insistir
    # e a resposta local (401 de sessao) seria confusa. Cai no local e marca a
    # ponte como instavel por um tempo.
    if status in {401, 403}:
        _fail_until = time.time() + _FAIL_COOLDOWN
        return None
    # 530 = Cloudflare sem tunel ativo (cloudflared do PC fora do ar). Trata
    # como PC offline: cooldown curto e handler local.
    if status == 530:
        _fail_until = time.time() + _FAIL_COOLDOWN
        return None
    # 5xx do PC (ex.: terminal sem conexao) e resposta REAL do PC: repassa
    # como esta, sem cooldown - senao um instante sem terminal derrubaria a
    # ponte por 25 s e o app passaria a mostrar o estado da VM (sem MT5).

    headers = {"Content-Type": ctype, "Cache-Control": "no-store", "X-XAU-Bridge": "pc"}
    return Response(content=corpo, status_code=status, headers=headers, media_type=None)


def estado() -> dict[str, object]:
    """Diagnostico legivel da ponte (usado por /api/health da VM)."""
    url, token = config()
    return {
        "enabled": bool(url and token),
        "upstream_host": (url.split("//", 1)[-1] if url else ""),
        "cooling_down": time.time() < _fail_until,
        "cooldown_sec": max(0, int(_fail_until - time.time())),
        "json_ok": bool(json.dumps({"ok": True})),
    }

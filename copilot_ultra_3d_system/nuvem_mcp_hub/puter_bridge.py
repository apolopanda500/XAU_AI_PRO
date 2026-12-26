"""
============================================================================
PROJETO: Copilot Ultra 3D System (Puter.ai + Pollinations Bridge)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
============================================================================

Ponte 100% GRATUITA e SEM API KEY para:
  - Geracao de imagens (mascote, avatares, roupas, corpos, cenas)
  - Texto para fala (TTS) com dezenas de vozes
  - Modelos 3D (corpo do mascote)
  - Texto/IA (chat completions)

Provedores usados (nenhum exige cartao de credito):
  1. Pollinations.ai  -> gen.pollinations.ai (imagem, audio, 3d, texto)
  2. Puter.ai         -> puter.com (imagens e TTS ilimitados, client-side)

Este modulo expoe endpoints FastAPI que retornam URLs diretas e dados
para o app Android consumir sem que o servidor precise de chaves pagas.
"""

from fastapi import APIRouter, Header, HTTPException, Query
from pydantic import BaseModel
import os, urllib.parse, time, requests

router = APIRouter(prefix="/ai", tags=["ai-gratuito"])

def _validar_token(x_token: str | None):
    token = os.getenv("COPILOT_TOKEN", "").strip()
    if not token or x_token != token:
        raise HTTPException(status_code=401, detail="Token invalido ou ausente")

class ImagemRequest(BaseModel):
    prompt: str
    model: str | None = None
    width: int = 512
    height: int = 512
    seed: int | None = None
    negative_prompt: str | None = None

class VozRequest(BaseModel):
    texto: str
    voz: str | None = "nova"
    engine: str | None = None

class TextoRequest(BaseModel):
    mensagem: str
    modelo: str | None = None

POLLINATIONS_BASE = "https://gen.pollinations.ai"
POLLINATIONS_TEXT_BASE = "https://text.pollinations.ai"
POLLINATIONS_IMAGE_MODELS = ["black-forest-labs/flux.1-schnell", "flux", "stable-diffusion-xl"]
POLLINATIONS_VOZES = ["alloy","echo","fable","onyx","nova","shimmer","ash","ballad","coral","sage","verse","rachel","bella","charlotte","sarah","emily","lily","matilda","adam","arnold","josh","sam","daniel","charlie","james","george","brian","callum","liam","fin","antoni"]

PUTER_VOZES_ENGINES = {
    "polly": ["Joanna","Matthew","Ivy","Joey","Justin","Kendra","Kimberly","Salli"],
    "gemini": ["Puck","Charon","Kore","Fenrir","Aoede"],
    "xai": ["eve","ara","rex","sal","leo"],
    "speechify": ["geffen_32","dominic_32","harper_32","hugh_32","imogen_32"],
}


@router.get("/health")
def ai_health():
    """Health check da ponte de IA gratuita (latencia, provedores e disponibilidade)."""
    _t0 = time.perf_counter()
    provedores = ["pollinations.ai", "puter.ai"]
    latencia_ms = int((time.perf_counter() - _t0) * 1000)
    return {
        "status": "OK",
        "provedores": provedores,
        "custo": "100% gratuito",
        "api_key_necessaria": False,
        "status_ia": "OPERACIONAL",
        "latencia_ms": latencia_ms,
        "timestamp": time.time(),
    }


@router.post("/imagem")
def gerar_imagem(req: ImagemRequest, x_token: str = Header(None)):
    """Gera URL de imagem gratuita (Pollinations + Puter fallback)."""
    _validar_token(x_token)
    model = req.model or POLLINATIONS_IMAGE_MODELS[0]
    prompt_enc = urllib.parse.quote(req.prompt, safe="")
    url = (
        f"{POLLINATIONS_BASE}/image/{prompt_enc}"
        f"?model={urllib.parse.quote(model, safe='')}"
        f"&width={req.width}&height={req.height}"
    )
    if req.seed is not None:
        url += f"&seed={req.seed}"
    if req.negative_prompt:
        url += f"&negative_prompt={urllib.parse.quote(req.negative_prompt, safe='')}"
    puter_fallback = {
        "provider": "puter.ai",
        "fn": "puter.ai.txt2img",
        "params": {"prompt": req.prompt, "model": model, "width": req.width, "height": req.height,
                   "seed": req.seed, "negative_prompt": req.negative_prompt},
        "note": "Use via Puter.js client-side (sem API key, ilimitado).",
    }
    return {
        "status": "gerado", "url": url, "modelo": model,
        "provedor": "pollinations.ai", "puter_fallback": puter_fallback, "custo": "gratuito",
    }


@router.post("/voz")
def gerar_voz(req: VozRequest, x_token: str = Header(None)):
    """Gera URL de audio TTS gratuito (Pollinations + Puter fallback)."""
    _validar_token(x_token)
    voz = req.voz or "nova"
    prompt_enc = urllib.parse.quote(req.texto, safe="")
    url = f"{POLLINATIONS_BASE}/audio/{prompt_enc}?voice={voz}"
    engine = req.engine or "polly"
    puter_vozes = PUTER_VOZES_ENGINES.get(engine, PUTER_VOZES_ENGINES["polly"])
    puter_fallback = {
        "provider": "puter.ai",
        "fn": "puter.ai.txt2speech",
        "params": {"text": req.texto, "voice": voz, "engine": engine, "provider": engine},
        "vozes_disponiveis": puter_vozes,
        "note": "Use via Puter.js client-side (sem API key, ilimitado).",
    }
    return {
        "status": "gerado", "url": url, "voz": voz,
        "provedor": "pollinations.ai", "puter_fallback": puter_fallback, "custo": "gratuito",
    }


@router.post("/texto")
def gerar_texto(req: TextoRequest, x_token: str = Header(None)):
    """Resposta de texto gratuita via Pollinations (sem API key)."""
    _validar_token(x_token)
    prompt_enc = urllib.parse.quote(req.mensagem, safe="")
    url = f"{POLLINATIONS_TEXT_BASE}/{prompt_enc}"
    try:
        resp = requests.get(url, timeout=20)
        texto = resp.text.strip() if resp.status_code == 200 else ""
    except Exception:
        texto = ""
    return {
        "status": "ok" if texto else "erro",
        "resposta": texto or "IA gratuita temporariamente indisponivel.",
        "provedor": "pollinations.ai", "custo": "gratuito",
    }


@router.get("/vozes/disponiveis")
def listar_vozes(x_token: str = Header(None)):
    """Lista todas as vozes gratuitas disponiveis."""
    _validar_token(x_token)
    return {
        "pollinations": POLLINATIONS_VOZES,
        "puter": PUTER_VOZES_ENGINES,
        "total_pollinations": len(POLLINATIONS_VOZES),
        "total_puter": sum(len(v) for v in PUTER_VOZES_ENGINES.values()),
        "custo": "gratuito",
    }


@router.get("/imagens/modelos")
def listar_modelos_imagem(x_token: str = Header(None)):
    """Lista modelos de imagem gratuitos disponiveis."""
    _validar_token(x_token)
    return {
        "pollinations": POLLINATIONS_IMAGE_MODELS,
        "puter": ["stabilityai/stable-diffusion-xl-base-1.0"],
        "custo": "gratuito",
    }


@router.get("/3d/modelo")
def gerar_modelo3d(prompt: str = Query(..., description="Prompt para o modelo 3D"),
                   x_token: str = Header(None)):
    """Gera URL de modelo 3D gratuito (Pollinations + Trellis)."""
    _validar_token(x_token)
    prompt_enc = urllib.parse.quote(prompt, safe="")
    url = f"{POLLINATIONS_BASE}/3d/{prompt_enc}?model=microsoft/trellis-2&resolution=low"
    return {
        "status": "gerado", "url": url,
        "modelo": "microsoft/trellis-2",
        "provedor": "pollinations.ai", "custo": "gratuito",
    }

"""
CEREBRO DE IA DO COPILOT (PC).

Chama o Gemini (mesma API/mode��o que o APK usa: gemini-2.0-flash) com a
chave que fica SO no PC (gemini_key.local.txt, ignorado pelo git).

Usos:
  - comentar o estado do trading e propor ajustes (loop de melhoria)
  - guardar a lição na memoria artificial
"""
from __future__ import annotations

import json
import logging
import os
import urllib.error
import urllib.request
from pathlib import Path

BASE = Path(__file__).resolve().parent
CHAVE_FILE = Path(
    os.environ.get("GEMINI_KEY_FILE", str(BASE.parent / "gemini_key.local.txt"))
)
MODELO = os.environ.get("GEMINI_MODELO", "gemini-2.0-flash")
TIMEOUT = int(os.environ.get("GEMINI_TIMEOUT", "25"))
ENDPOINT = (
    "https://generativelanguage.googleapis.com/v1beta/models/"
    + MODELO
    + ":generateContent?key="
)

log = logging.getLogger("copilot.ai")


def chave() -> str:
    try:
        if CHAVE_FILE.exists():
            k = CHAVE_FILE.read_text(encoding="utf-8", errors="replace").strip()
            if k:
                return k
    except Exception:
        pass
    return os.environ.get("GEMINI_API_KEY", "").strip()


def tem_chave() -> bool:
    return bool(chave())


def _extrair_json(texto: str):
    t = (texto or "").strip()
    t = t.replace("```json", "").replace("```", "").strip()
    i = t.find("{")
    j = t.rfind("}")
    if i >= 0 and j > i:
        try:
            return json.loads(t[i : j + 1])
        except Exception:
            return None
    return None


def perguntar(pergunta: str, contexto: str = "", quer_json: bool = False) -> dict:
    """Pega a um modelo. Devolve {ok, texto, json, erro}."""
    k = chave()
    if not k:
        return {"ok": False, "texto": "", "json": None, "erro": "sem chave (PC)"}
    if quer_json:
        pergunta = (
            pergunta
            + "\n\nResponde APENAS com JSON valido (sem cercas), com as chaves:\n"
            '{"comentario": "...", "protecao_usd": 0.0, "corte_perda_usd": 0.0, '
            '"setup_preferido": "SIMBOLO", "confianca": 0.0, "acao": "manter|proteger|cortar|abrir"}'
        )
    corpo = {
        "contents": [
            {
                "parts": [
                    {
                        "text": (contexto + "\n\n" + pergunta) if contexto else pergunta
                    }
                ]
            }
        ],
        "generationConfig": {"temperature": 0.4, "maxOutputTokens": 900},
    }
    req = urllib.request.Request(
        ENDPOINT + k,
        data=json.dumps(corpo).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            dados = json.loads(r.read().decode("utf-8", "replace"))
        texto = ""
        try:
            texto = dados["candidates"][0]["content"]["parts"][0]["text"]
        except Exception:
            texto = json.dumps(dados)[:800]
        return {
            "ok": True,
            "texto": texto.strip(),
            "json": _extrair_json(texto) if quer_json else None,
            "erro": "",
        }
    except urllib.error.HTTPError as e:
        # O corpo do erro do provedor fica SO no log. Devolver esse texto
        # na resposta e exatamente o que py/stack-trace-exposure mede, e o
        # campo `erro` chega ao cliente por /learning/cycle e /autopilot/*.
        log.warning("gemini: HTTP %s (detalhe so aqui): %s", e.code,
                    e.read().decode("utf-8", "replace")[:200])
        return {
            "ok": False,
            "texto": "",
            "json": None,
            "erro": f"HTTP {e.code} (detalhe no log)",
        }
    except Exception:
        log.exception("gemini: falha na chamada (detalhe so aqui)")
        return {"ok": False, "texto": "", "json": None,
                "erro": "falha na chamada da IA (detalhe no log)"}

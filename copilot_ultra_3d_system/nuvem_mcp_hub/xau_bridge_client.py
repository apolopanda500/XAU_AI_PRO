from __future__ import annotations

import os
from typing import Any

import requests


def _base_url() -> str:
    # Sem hardcode de segredo/token; URL pode vir por env (local 9027 ou Worker remoto).
    return (os.getenv("XAU_GATEWAY_URL") or "http://127.0.0.1:9027").rstrip("/")


def _headers() -> dict[str, str]:
    headers = {"Content-Type": "application/json"}
    token = (os.getenv("XAU_GATEWAY_TOKEN") or "").strip()
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def executar_comando_xau(
    comando: str,
    *,
    symbol: str = "",
    timeframe: str = "",
    confirm: bool = False,
    timeout: float = 15.0,
) -> dict[str, Any]:
    """Encaminha comando do Copilot 3D para o endpoint local/remoto do XAU AI PRO."""
    payload = {
        "comando": (comando or "").strip(),
        "symbol": (symbol or "").strip().upper(),
        "timeframe": (timeframe or "").strip().upper(),
        "confirm": bool(confirm),
    }
    url = f"{_base_url()}/api/copilot/executar"
    resp = requests.post(url, json=payload, headers=_headers(), timeout=timeout)
    try:
        data = resp.json()
    except Exception:
        data = {"ok": False, "error": f"resposta invalida ({resp.status_code})"}
    if isinstance(data, dict):
        data.setdefault("http_status", resp.status_code)
        return data
    return {"ok": False, "error": "resposta invalida", "http_status": resp.status_code}

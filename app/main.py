# -*- coding: utf-8 -*-
"""Ponto de entrada do app XAU_AI_PRO.

A versao e lida de Docs/version.json (fonte unica) em vez de hardcoded.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

# Adiciona raiz do projeto ao PYTHONPATH
ROOT = Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))


def _read_version() -> str:
    """Le a versao do Docs/version.json (nao hardcoded)."""
    try:
        data = json.loads((ROOT / "Docs" / "version.json").read_text(encoding="utf-8"))
        return str(data.get("version", "desconhecida"))
    except Exception:
        return "desconhecida"


VERSION = _read_version()

from app.core import main  # noqa: E402

if __name__ == "__main__":
    main()

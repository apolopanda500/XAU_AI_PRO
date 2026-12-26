#!/usr/bin/env python3
"""
Smoke test básico do ecossistema Copilot Ultra 3D.
Valida: hub /health, endpoint raiz, latência básica e estrutura mínima esperada.
Uso:
  python scripts/smoke.py
  python scripts/smoke.py --hub https://copilot-ultra-3d-hub.onrender.com
"""
from __future__ import annotations
import argparse
import json
import sys
import time
import urllib.request
import urllib.error

DEFAULT_HUB = "https://copilot-ultra-3d-hub.onrender.com"


def get_response(url: str, timeout: int = 20):
    req = urllib.request.Request(url, headers={"User-Agent": "copilot-ultra-smoke/1.0"})
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            body = r.read().decode("utf-8", errors="replace")
            ms = int((time.time() - t0) * 1000)
            return r.status, body, ms
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace") if hasattr(e, "read") else str(e)
        ms = int((time.time() - t0) * 1000)
        return e.code, body, ms
    except Exception:
        raise


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--hub", default=DEFAULT_HUB, help="URL base do hub")
    args = ap.parse_args()
    hub = args.hub.rstrip("/")
    checks = []

    # /health
    try:
        status, body, ms = get_response(f"{hub}/health")
        data = {}
        try:
            data = json.loads(body)
        except Exception:
            pass
        st = str(data.get("status", "")).lower()
        ok = status == 200 and st in ("ok", "healthy", "online", "true", "1")
        checks.append({"name": "hub_health", "ok": bool(ok), "status": status, "ms": ms, "data": data})
    except Exception as e:
        checks.append({"name": "hub_health", "ok": False, "error": str(e)})

    # root
    try:
        status, body, ms = get_response(f"{hub}/")
        ok = status in (200, 404)  # raiz pode não existir; 404 ainda indica serviço respondendo
        checks.append({"name": "hub_root", "ok": bool(ok), "status": status, "ms": ms, "snippet": body[:300]})
    except Exception as e:
        checks.append({"name": "hub_root", "ok": False, "error": str(e)})

    # /mt5/status (pode exigir token; 401/403 indica endpoint vivo/protegido)
    try:
        status, body, ms = get_response(f"{hub}/mt5/status")
        ok = status in (200, 401, 403)
        checks.append({"name": "hub_mt5_status", "ok": bool(ok), "status": status, "ms": ms, "body": body[:300]})
    except Exception as e:
        checks.append({"name": "hub_mt5_status", "ok": False, "error": str(e)})

    passed = sum(1 for c in checks if c.get("ok"))
    report = {
        "ok": passed == len(checks),
        "hub": hub,
        "passed": passed,
        "total": len(checks),
        "checks": checks,
    }
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())

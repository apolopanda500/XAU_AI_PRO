# -*- coding: utf-8 -*-
"""Auto-atualizacao do XAU_AI_PRO via GitHub Releases.

Fluxo (modelo de atualizacao mensal v1.3.x):
  1) latest_release() consulta a API do GitHub pelo release mais recente;
  2) check_update() compara a versao local (VERSION) com a do release;
  3) download_asset() baixa o XAU_AI_PRO_Setup.exe com progresso;
  4) install_update() executa o instalador baixado (o app deve ser fechado).

Seguranca: so baixa assets do repositorio oficial (owner/repo fixos).
"""
from __future__ import annotations

import hashlib
import json
import os
import subprocess
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Callable

GITHUB_OWNER = "apolopanda500"
GITHUB_REPO = "XAU_AI_PRO"
API_LATEST = f"https://api.github.com/repos/{GITHUB_OWNER}/{GITHUB_REPO}/releases/latest"
_UA = {"User-Agent": "XAU_AI_PRO-updater/1.3.2"}


def _res(ok: bool, **kw: Any) -> dict[str, Any]:
    return {"ok": ok, **kw}


def local_version() -> str:
    """Le a versao local do arquivo VERSION na raiz do projeto."""
    root = Path(__file__).resolve().parent.parent
    vfile = root / "VERSION"
    if vfile.exists():
        return vfile.read_text(encoding="utf-8").strip()
    return "1.3.2"


def parse_semver(v: str) -> tuple[int, ...]:
    """'v1.3.2' -> (1, 3, 2). Ignora prefixo v/V e sufixos (-rc1 etc.)."""
    v = v.strip().lstrip("vV")
    core = v.split("-")[0]
    parts = []
    for p in core.split("."):
        digits = "".join(ch for ch in p if ch.isdigit())
        parts.append(int(digits) if digits else 0)
    while len(parts) < 3:
        parts.append(0)
    return tuple(parts[:3])


def is_newer(remote: str, local: str) -> bool:
    return parse_semver(remote) > parse_semver(local)


def expected_asset_name() -> str:
    """Nome canônico do asset de update, alinhado ao installer.iss.

    O instalador gera ``XAU_AI_PRO_Setup_<versao>.exe`` (installer.iss:
    ``OutputBaseFilename=XAU_AI_PRO_Setup_{#MyAppVersion}``). Buscar um nome
    literal diferente faz ``check_update()`` nunca encontrar atualização,
    deixando usuários presos em builds antigos e inseguros.
    """
    return "xau_ai_pro_setup"


def _is_update_asset(name: str) -> bool:
    """True para assets de instalador.

    Aceita Inno Setup (``XAU_AI_PRO_Setup_<versao>.exe``) e Tauri/NSIS
    (``XAU.AI.PRO_*_x64-setup.exe``).
    """
    lowered = name.lower()
    if lowered.startswith("xau_ai_pro_setup_") and lowered.endswith(".exe"):
        return True
    if lowered.startswith("xau.ai.pro_") and lowered.endswith(".exe") and "_x64-setup" in lowered:
        return True
    return False


def _asset_version(name: str) -> tuple[int, ...]:
    """Extrai (major, minor, patch) da versao no nome do asset."""
    import re

    m = re.search(r"(\d+)\.(\d+)\.(\d+)", name)
    if not m:
        return (0, 0, 0)
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)))


def find_update_asset(assets: list) -> dict[str, Any] | None:
    """Seleciona o asset de instalador do release mais recente.

    Aceita Inno Setup (``XAU_AI_PRO_Setup_<versao>.exe``) e Tauri/NSIS
    (``XAU.AI.PRO_*_x64-setup.exe``).
    """
    candidates = [asset for asset in (assets or []) if _is_update_asset(str(asset.get("name", "")))]
    if not candidates:
        return None

    def asset_key(asset: dict) -> tuple:
        name = str(asset.get("name", ""))
        return (_asset_version(name), name.lower())

    candidates.sort(key=asset_key, reverse=True)
    chosen = candidates[0]
    return {
        "name": chosen.get("name", ""),
        "url": chosen.get("browser_download_url", ""),
        "size": chosen.get("size", 0),
        # GitHub passou a expor `digest` ("sha256:<hex>") por asset da API.
        # Quando presente, o download e conferido antes de executar.
        "digest": chosen.get("digest", "") or "",
    }


def latest_release(timeout: int = 15) -> dict[str, Any]:
    """Consulta o release mais recente publicado. Nunca levanta excecao."""
    req = urllib.request.Request(API_LATEST, headers=_UA)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        return _res(True,
                    tag=data.get("tag_name", ""),
                    name=data.get("name", ""),
                    notes=(data.get("body") or "")[:500],
                    assets=data.get("assets", []))
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return _res(False, error="Nenhum release publicado ainda")
        return _res(False, error=f"HTTP {e.code}")
    except Exception as e:  # noqa: BLE001
        return _res(False, error=f"Sem conexao: {e}")


def check_update() -> dict[str, Any]:
    """Compara versao local com o ultimo release.

    Retorna {ok, has_update, local, remote, asset{name,url,size}, notes, error}.
    """
    local = local_version()
    rel = latest_release()
    if not rel.get("ok"):
        return _res(False, has_update=False, local=local, error=rel.get("error", ""))
    remote = rel.get("tag", "")
    has = is_newer(remote, local)
    asset = find_update_asset(rel.get("assets", []))
    if asset is not None:
        asset["sha256"] = find_expected_sha256(rel.get("assets", []), asset["name"])
    return _res(True, has_update=has, local=local, remote=remote,
                asset=asset, notes=rel.get("notes", ""))


def download_asset(url: str, dest: Path,
                   progress: Callable[[int, int], None] | None = None,
                   expected_digest: str = "") -> dict[str, Any]:
    """Baixa o asset com callback de progresso (baixados, total).

    `expected_digest` no formato "sha256:<hex>" (campo `digest` da API do
    GitHub). Quando informado, o arquivo baixado e conferido por SHA-256 e
    removido se divergir. Ausente nao bloqueia releases antigos sem digest.
    """
    if not url.startswith(f"https://github.com/{GITHUB_OWNER}/{GITHUB_REPO}/"):
        return _res(False, error="URL de origem nao autorizada")
    digest_esperado = ""
    if expected_digest:
        algo, _, hexdigest = str(expected_digest).partition(":")
        if algo.lower() != "sha256" or len(hexdigest) != 64:
            return _res(False, error="Digest do asset invalido")
        digest_esperado = hexdigest.lower()
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".part")
    req = urllib.request.Request(url, headers=_UA)
    sha = hashlib.sha256()
    try:
        with urllib.request.urlopen(req, timeout=60) as resp, open(tmp, "wb") as fh:
            total = int(resp.headers.get("Content-Length", 0))
            done = 0
            while True:
                chunk = resp.read(1 << 20)
                if not chunk:
                    break
                fh.write(chunk)
                sha.update(chunk)
                done += len(chunk)
                if progress:
                    progress(done, total)
        obtido = sha.hexdigest()
        if digest_esperado and obtido != digest_esperado:
            tmp.unlink(missing_ok=True)
            return _res(False, error="Digest SHA-256 do atualizador nao confere")
        tmp.replace(dest)
        return _res(True, path=str(dest), size=dest.stat().st_size,
                    sha256=obtido, verified=bool(digest_esperado))
    except Exception as e:  # noqa: BLE001
        tmp.unlink(missing_ok=True)
        return _res(False, error=f"Falha no download: {e}")


def install_update(setup_path: str | Path, expected_sha256: str | None = None) -> dict[str, Any]:
    """Executa o instalador baixado. O app deve ser fechado pelo usuario.

    Se `expected_sha256` for informado, o hash do arquivo e verificado
    antes de iniciar (SHA256SUMS.txt do release).
    """
    p = Path(setup_path)
    if not p.exists():
        return _res(False, error="Instalador nao encontrado")
    if expected_sha256 is not None and not verify_sha256(p, expected_sha256):
        return _res(False, error="Hash SHA-256 do instalador invalido")
    try:
        subprocess.Popen(["cmd", "/c", "start", "", str(p)], close_fds=True)
        return _res(True, message="Instalador iniciado. Feche o XAU AI PRO para concluir.")
    except Exception as e:  # noqa: BLE001
        return _res(False, error=f"Falha ao iniciar: {e}")


SHA256SUMS_NAME = "SHA256SUMS.txt"


def find_expected_sha256(assets: list, asset_name: str) -> str | None:
    """Procura o hash SHA-256 do asset no arquivo SHA256SUMS.txt do release."""
    for asset in assets or []:
        if str(asset.get("name", "")) != SHA256SUMS_NAME:
            continue
        url = asset.get("browser_download_url")
        if not url:
            continue
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=_UA), timeout=15) as resp:
                text = resp.read().decode("utf-8", errors="replace")
        except Exception:
            continue
        for line in text.splitlines():
            parts = line.split()
            if len(parts) >= 2 and parts[1].lstrip("*").strip() == asset_name:
                return parts[0].lower()
        return None
    return None


def verify_sha256(dest: Path, expected_sha256: str) -> bool:
    """Compara o hash SHA-256 do arquivo com o esperado."""
    import hashlib

    h = hashlib.sha256()
    with dest.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest() == expected_sha256.strip().lower()


class AppUpdater:
    """Interface orientada a objetos para o sistema de atualizacao.

    Mantida como wrapper leve em cima das funcoes modulares definidas acima
    (latest_release, check_update, download_asset, install_update) para facilitar
    o uso dentro da GUI sem precisar importar cada funcao individualmente.
    """
    owner = GITHUB_OWNER
    repo = GITHUB_REPO

    @staticmethod
    def latest_release(timeout: int = 15) -> dict:
        return latest_release(timeout=timeout)

    @staticmethod
    def check_update() -> dict:
        return check_update()

    @staticmethod
    def download_asset(url: str, dest, progress=None, expected_digest: str = "") -> dict:
        if isinstance(dest, str):
            dest = Path(dest)
        return download_asset(url, dest, progress, expected_digest)

    @staticmethod
    def install_update(setup_path, expected_sha256=None) -> dict:
        return install_update(setup_path, expected_sha256=expected_sha256)
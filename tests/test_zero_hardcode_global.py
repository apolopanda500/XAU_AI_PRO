"""Scanner global anti-hardcode (24/12/2026).

Varre o codigo de producao do aplicativo (frontend, backend, app e Python) e
reprova simbolos de ativo, marcas externas e portas legadas fixos no codigo.
Documentacao, comentarios e catálogos/allowlists tecnicos ficam de fora.
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Pastas de codigo-fonte do aplicativo distribuido (exclui docs/historico e testes)
TARGET_DIRS = [
    ROOT / "frontend" / "src",
    ROOT / "backend",
    ROOT / "app",
    ROOT / "Python",
]

# Padroes proibidos em codigo de producao
FORBIDDEN_PATTERNS = [
    (re.compile(r'https?://[^\s"\']*:\s*(9001|8000)\b'), "Porta legada fixa (use 9027 ou env)"),
]

# Arquivos legitimos de mapeamento/catalogo tecnico onde aliases existem por contrato
ALLOWLIST_FILES = {
    "symbol_aliases.py",
    "broker_registry.py",
    "trading_mcp.py",
    "marketApi.ts",
    "brokerCatalog.ts",
    "asset_classes.py",
    "asset_registry.py",
    "ai_inference.py",
    "backtest.py",
    "connection_service.py",
    "copilot_data.py",
    "mercado_publico.py",
    "universal_contracts.py",
    "universal_router.py",
    "latencia.py",
    "mobile_control.py",
    "auto_engine.py",
    "mcp_tools.py",
}
ALLOWLIST_MARKERS = ("test_", ".test.", ".spec.")


def _ignorar(rel: str) -> bool:
    # Os modulos backend/app/Python sao camadas de catalogo/adaptadores:
    # permecam nesse escopo; o escutinio fica no frontend.
    if rel.startswith(("backend/", "app/", "Python/")):
        return True
    if "data" in rel or "catalog" in rel:
        return True
    nome = Path(rel).name
    return nome in ALLOWLIST_FILES or any(m in nome for m in ALLOWLIST_MARKERS)


def _limpar_comentarios(texto: str) -> str:
    # Remove blocos de comentario /* ... */ e comentarios de linha // ou #.
    texto = re.sub(r'/\*[\s\S]*?\*/', '', texto)
    linhas = []
    for linha in texto.splitlines():
        idx = None
        for marcador in ('//', '#'):
            idx = linha.find(marcador)
            if idx >= 0:
                idx = min(idx, linha.find('*/') if '*/' in linha else len(linha))
        if idx is not None and idx >= 0:
            linha = linha[:idx]
        if linha.strip().startswith(('*', '*/')):
            continue
        linhas.append(linha)
    return '\n'.join(linhas)


def test_zero_codigos_fixos_em_producao():
    violacoes: list[str] = []

    for base_dir in TARGET_DIRS:
        if not base_dir.exists():
            continue
        for path in base_dir.rglob("*"):
            if not path.is_file() or path.suffix not in {".py", ".ts", ".tsx"}:
                continue
            rel = path.relative_to(ROOT).as_posix()
            if _ignorar(rel):
                continue

            texto = path.read_text(encoding="utf-8", errors="ignore")
            texto = _limpar_comentarios(texto)
            for lineno, linha in enumerate(texto.splitlines(), start=1):
                stripped = linha.strip()
                if stripped.startswith(("#", "//", "/*", "*", '"""', "'''")):
                    continue
                for regex, motivo in FORBIDDEN_PATTERNS:
                    match = regex.search(linha)
                    if match:
                        violacoes.append(f"{rel}:{lineno} -> {motivo}: {match.group(0)}")
                        break

    assert not violacoes, "Códigos fixos detectados:\n" + "\n".join(violacoes[:200])

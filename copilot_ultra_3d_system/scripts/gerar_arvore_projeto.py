"""Gera docs/ARVORE_DO_PROJETO.md — árvore completa anotada do Copilot Ultra 3D System."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

EXTENSIONS = {'.kt', '.java', '.py', '.xml', '.kts', '.gradle', '.md', '.yml', '.yaml', '.mql5', '.mq5', '.js', '.ts'}
IGNORE_DIRS = {'.git', '.idea', 'node_modules', 'build', '.gradle', 'tmp', '__pycache__', '.venv', 'venv', '.venv312', '.env', 'site-packages', '.pytest_cache', '.mypy_cache', '.ruff_cache', 'Pods'}

def summarize(path: Path):
    try:
        txt = path.read_text(encoding='utf-8', errors='replace')
    except Exception:
        return '(não legível)'
    lines = txt.splitlines()[:40]
    # package
    pkg = ''
    for l in lines[:12]:
        m = re.match(r'\s*package\s+([\w\.]+)', l)
        if m:
            pkg = m.group(1)
            break
    # primeira linha útil do banner /** ... */ (ignora linhas ═══ e * puras)
    banner = ''
    m = re.search(r'/\*\*(.*?)\*/', txt[:6000], re.S)
    if m:
        for raw in m.group(1).splitlines():
            line = raw.strip().strip('*').strip()
            if len(line) >= 18 and not re.fullmatch(r'[=\-]{6,}', line):
                banner = line
                break
    # declarações top-level
    decls = re.findall(r'^(?:public\s+)?(?:abstract\s+)?(?:data\s+)?(?:object|class|interface|enum class)\s+([A-Za-z_]\w*)', txt, re.M)[:4]
    parts = []
    if pkg: parts.append(f'`{pkg}`')
    if banner: parts.append(banner)
    if decls: parts.append('tipos: ' + ', '.join(decls))
    head = ' — '.join(parts) if parts else '(sem cabeçalho)'
    try:
        n = len(txt.splitlines())
    except Exception:
        n = 0
    head = f'{head} [~{n} linhas]'
    if path.suffix == '.py' and 'site-packages' not in str(path) and '.venv' not in str(path):
        decos = re.findall(r'@(?:app|router)\s*\.\s*(get|post|put|delete|patch|websocket|api_route)\s*\(\s*["\']([^"\']*)', txt)
        if decos:
            eps = ', '.join(f"{m} {p}" for m, p in decos)
            head += f' | ENDPOINTS: {eps}'
    return head

sections = [
    ('android-mascot-app', '📱 Aplicativo Android (Kotlin + Java)'),
    ('nuvem_mcp_hub', '☁️ Hub na nuvem (FastAPI · Render)'),
    ('mt5-adapter-ea', '📈 Expert Advisor (MQL5 · MetaTrader 5)'),
    ('scripts', '🧪 Scripts de teste & validação'),
    ('.github', '🔁 CI/CD (GitHub Actions)'),
    ('render.yaml', '🚀 Blueprint de deploy (Render)'),
]

out = []
out.append('# 🌳 Árvore Completa do Projeto — Copilot Ultra 3D System\n')
out.append('> Gerada automaticamente a partir do código-fonte (cada arquivo com seu objetivo).')
out.append('> Para entender o "porquê" das camadas, veja `docs/ARQUITETURA_CAMADAS.md`.\n')
out.append('## Como ler')
out.append('- Cada arquivo lista: pacote/módulo · objetivo (do cabeçalho) · tipos principais.')
out.append('- Ordem por pasta, igual ao disco.\n')

for rel, title in sections:
    p = ROOT / rel
    if p.is_file():
        out.append(f'\n## {title}\n')
        out.append(f'- `{rel}` — {summarize(p)}')
        continue
    if not p.exists():
        out.append(f'\n## {title}\n\n_(não encontrado)_')
        continue
    out.append(f'\n## {title}\n')
    files = sorted((x for x in p.rglob('*') if x.is_file() and x.suffix.lower() in EXTENSIONS and not (set(x.parts) & IGNORE_DIRS)), key=lambda x: (len(x.parts), x.as_posix()))
    out.append(f'_{len(files)} arquivos_\n')
    last_dir = None
    for f in files:
        d = f.parent.relative_to(p).as_posix()
        d = '.' if d == '.' else d
        if d != last_dir:
            out.append(f'\n### `{rel.rstrip("/")}/{d}/`')
            last_dir = d
        size_kb = f.stat().st_size / 1024.0
        out.append(f'- `{f.name}` ({size_kb:.0f} KB) — {summarize(f)}')

out.append('\n---\n')
out.append('## Arquivos-raiz\n')
for f in sorted(ROOT.iterdir()):
    if f.is_file() and (f.suffix.lower() in EXTENSIONS or f.name in ('README.md', '.gitignore')):
        if f.name == 'README.md':
            out.append('- `README.md` — porta de entrada do repositório: visão geral, releases, status do CI, instalação rápida.')
        elif f.name == 'render.yaml':
            out.append('- `render.yaml` — Blueprint Render: sobe o Hub `cloud_copilot_hub.py` com as variáveis de ambiente seguras.')
        elif f.name == '.gitignore':
            out.append('- `.gitignore` — exclui `local.properties` (token secreto), builds e caches.')

(ROOT / 'docs' / 'ARVORE_DO_PROJETO.md').write_text('\n'.join(out) + '\n', encoding='utf-8')
print('escrito docs/ARVORE_DO_PROJETO.md —', len(out), 'linhas')

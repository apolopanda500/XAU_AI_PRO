"""Valida todos os catálogos/dicionários de texto do app.
Uso: python scripts/validar_dicionarios.py"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / 'android-mascot-app/app/src/main/java/com/seuprojeto/copilot'

problemas = []
arquivos = list(SRC.rglob('*.kt'))

moji = re.compile('Ã[\u0080-\u00FF\u00A0]|â€[\u0080-\u00FF]?|Â[\u0080-\u00FF]|ðŸ[\u0080-\u00FF]{2}|âœ[\u0080-\u00FF]')

for f in arquivos:
    txt = f.read_text(encoding='utf-8', errors='replace')
    if moji.search(txt) or '\ufffd' in txt:
        problemas.append(f'{f.name}: texto corrompido (mojibake/U+FFFD)')

# Biblioteca de conhecimento: entradas com chave/resposta vazias ou duplicadas
bib = (SRC / 'BibliotecaConhecimento.kt').read_text(encoding='utf-8')
entradas = re.findall(r'Entrada\(listOf\((.*?)\),\s*"([^"]*)"\)', bib, re.S)
chaves_vistas = set()
for chaves, resposta in entradas:
    if not resposta.strip():
        problemas.append('BibliotecaConhecimento: resposta vazia')
    ks = re.findall(r'"([^"]+)"', chaves)
    if not ks:
        problemas.append('BibliotecaConhecimento: entrada sem chaves')
    for k in ks:
        if k in chaves_vistas:
            problemas.append(f'BibliotecaConhecimento: chave duplicada "{k}"')
        chaves_vistas.add(k)

# Guarda-roupa: emblemas e rótulos não podem estar vazios
ward = (SRC / 'MascotWardrobe.kt').read_text(encoding='utf-8')
for linha in ward.splitlines():
    if re.search(r'\(\s*"[^"]*"\s*,\s*"[^"]*"\s*,\s*0x[0-9A-Fa-f]+\.toInt\(\)\s*,\s*""\s*\)', linha):
        problemas.append(f'MascotWardrobe: emblema vazio -> {linha.strip()}')
if 'GUARDIÃO' not in ward and 'GUARDI' not in ward:
    problemas.append('MascotWardrobe: classe Guardião ausente')

# Personas de voz: rótulos não vazios
settings = (SRC / 'CopilotSettings.kt').read_text(encoding='utf-8')
for m in re.finditer(r'([A-Z]+\("[^"]+",\s*"([^"]*)")', settings):
    if not m.group(2).strip():
        problemas.append('VoicePersona: rótulo vazio')

print('=' * 62)
print('VALIDAÇÃO DE DICIONÁRIOS E CATÁLOGOS DE TEXTO')
print('=' * 62)
print(f'Arquivos .kt examinados: {len(arquivos)}')
print(f'Entradas no dicionário: {len(entradas)}')
print(f'Chaves únicas: {len(chaves_vistas)}')
if problemas:
    for p in problemas[:40]:
        print('[FALHA]', p)
    print(f'RESULTADO: {len(problemas)} problema(s)')
    sys.exit(1)
print('[OK] Nenhum texto corrompido, vazio ou duplicado encontrado')
print('RESULTADO: OK')

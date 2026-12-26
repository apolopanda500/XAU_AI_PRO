"""
Simulacao total robusta: todas as telas + todos os botoes 1 a 1.
Detecta crash do APP (nao do uiautomator), app morto, widgets cortados, erros relevantes.
Pula acoes perigosas por seguranca (listadas).
"""
import subprocess, time, json, re, sys, io, os

DEV = os.environ.get('DEV', 'R9XY1016R6V')
PKG = 'com.seuprojeto.copilot'
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')
TMP = r'C:\Users\Micro\AppData\Local\Temp\opencode'
OUT_DIR = r'C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075\MQL5\docs\simulacao_visual'
os.makedirs(OUT_DIR, exist_ok=True)
ABAS = ['Núcleo', 'Arena', 'Terminal', 'Mercado', 'Ajustes']
PERIGOSO = re.compile(r'push|pull|deploy|delete|apagar|remover|reset|kill|encerrar app|fechar app|sair|logout|token|senha|secret|api key|ordem real|comprar|vender|\bbuy\b|\bsell\b|pay|pagar|transfer|saque|format|wipe', re.I)
TAB_LABELS = {a.lower() for a in ABAS}

def adb(c, timeout=45):
    return subprocess.run(f'adb -s {DEV} {c}', shell=True, capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=timeout).stdout

def app_pid():
    return adb('shell pidof ' + PKG).strip()

def foreground_pkg():
    out = adb('shell dumpsys window | grep mCurrentFocus', timeout=20)
    m = re.search(r'([\w.]+)/', out)
    return m.group(1) if m else ''

def relaunch():
    adb('shell monkey -p ' + PKG + ' -c android.intent.category.LAUNCHER 1')
    time.sleep(4)

def dump_raw(retry=2):
    for _ in range(retry + 1):
        adb('shell uiautomator dump /sdcard/ui.xml')
        time.sleep(0.3)
        path = os.path.join(TMP, 'sweep.xml')
        adb(f'pull /sdcard/ui.xml {path}')
        try:
            data = open(path, encoding='utf-8', errors='replace').read()
            if '<hierarchy' in data and len(data) > 100:
                return data
        except Exception:
            pass
        time.sleep(0.4)
    return ''

def app_crashes(pid):
    if not pid:
        return ['app nao vivo']
    logs = adb(f'shell logcat -d --pid={pid} -t 120')
    rel = [l for l in logs.splitlines() if ('AndroidRuntime' in l or 'FATAL EXCEPTION' in l or 'ERROR' in l and PKG in l)]
    # erros do nosso app realmente graves
    grave = [l for l in rel if 'AndroidRuntime' in l or 'FATAL' in l]
    return [l.strip()[:200] for l in grave][:6]

def clickables(xml):
    m0 = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    W, H = (m0.group(3), m0.group(4)) if m0 else ('1080', '2400')
    W = int(W); H = int(H)
    out = []
    for m in re.finditer(r'<node[^>]*>', xml):
        node = m.group(0)
        if f'package="{PKG}"' not in node or 'clickable="true"' not in node or 'enabled="false"' in node:
            continue
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        txt = re.search(r'text="([^"]*)"', node); desc = re.search(r'content-desc="([^"]*)"', node)
        label = ((txt.group(1) if txt else '') or (desc.group(1) if desc else '')).strip()
        clipped = x1 < 0 or y1 < 0 or x2 > W or y2 > H
        if label.lower() in TAB_LABELS and y1 >= H - 160:
            continue
        out.append(dict(label=label, cx=(x1 + x2) // 2, cy=(y1 + y2) // 2, clipped=clipped, bounds=[x1, y1, x2, y2]))
    return out, W, H

def ensure_tab(idx, W):
    adb('shell monkey -p ' + PKG + ' -c android.intent.category.LAUNCHER 1'); time.sleep(0.3)
    cx = int(W * (idx + 0.5) / 5)
    # y da barra: pegar da arvore
    xml = dump_raw()
    clics, w, h = clickables(xml)
    navy = h - 20
    for c in clics:
        if c['label'].lower() in TAB_LABELS and c['cy'] > h - 200:
            navy = c['cy']; break
    adb(f'shell input tap {int(w * (idx + 0.5) / 5)} {navy}')
    time.sleep(1.2)

def main():
    adb('logcat -c'); adb('shell am force-stop ' + PKG); time.sleep(1); relaunch()
    rel = dict(screens=[], total_botoes=0, total_tocados=0, total_pulados=0, total_clipped=0, total_crashes=0)
    for idx, nome in enumerate(ABAS):
        ensure_tab(idx, 1080)
        xml = dump_raw()
        # screenshot
        adb(f'shell screencap -p /sdcard/sim{idx}.png'); adb(f'pull /sdcard/sim{idx}.png {os.path.join(OUT_DIR, f"sim_{nome}.png")}')
        clics, W, H = clickables(xml)
        screen = dict(aba=nome, index=idx, num_clickables=len(clics), clipped=[], crashes=[], botoes=[])
        for b in clics[:70]:
            label = b['label'] or '(sem rotulo)'
            entry = dict(label=label, bounds=b['bounds'], clipped=b['clipped'])
            if b['clipped']:
                screen['clipped'].append(label); rel['total_clipped'] += 1
            if PERIGOSO.search(label):
                entry['resultado'] = 'pulado-por-seguranca'; rel['total_pulados'] += 1; screen['botoes'].append(entry); continue
            pid_before = app_pid()
            adb('shell logcat -c')
            adb(f'shell input tap {b["cx"]} {b["cy"]}')
            time.sleep(0.8)
            time.sleep(0.3)
            pid_after = app_pid()
            alive = bool(pid_after)
            crashes = app_crashes(pid_after or pid_before)
            rel['total_tocados'] += 1
            entry['app_vivo'] = alive
            if crashes:
                entry['crashes'] = crashes; screen['crashes'].extend(crashes); rel['total_crashes'] += 1
            if (not alive) and crashes:
                entry['resultado'] = 'APP MORTO'; screen['crashes'].append('app nao vivo: ' + label); rel['total_crashes'] += 1
                relaunch(); ensure_tab(idx, W)
            else:
                entry['resultado'] = 'ok'
                ensure_tab(idx, W)
            screen['botoes'].append(entry)
        rel['total_botoes'] += len(clics); rel['screens'].append(screen)
    path = os.path.join(OUT_DIR, 'relatorio_simulacao_total.json')
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(rel, f, ensure_ascii=False, indent=2)
    print('relatorio:', path)
    print('total_botoes=', rel['total_botoes'], 'tocados=', rel['total_tocados'], 'pulados=', rel['total_pulados'], 'clipped=', rel['total_clipped'], 'crashes=', rel['total_crashes'])
    for s in rel['screens']:
        print(' -', s['aba'], 'clickables=', s['num_clickables'], 'clipped=', len(s['clipped']), 'crashes=', len(s['crashes']))

if __name__ == '__main__':
    main()

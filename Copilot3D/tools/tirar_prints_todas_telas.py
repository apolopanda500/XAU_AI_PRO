import subprocess, time, os, sys, io, re
DEV='R9XY1016R6V'; PKG='com.seuprojeto.copilot'
sys.stdout=io.TextIOWrapper(sys.stdout.buffer,encoding='utf-8',errors='replace')
def adb(c,t=45): return subprocess.run(f'adb -s {DEV} {c}',shell=True,capture_output=True,text=True,encoding='utf-8',errors='replace',timeout=t).stdout

ROOT=r'C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075\MQL5'
FOLDER=os.path.join(ROOT,'docs','simulacao_visual','todas_telas')
os.makedirs(FOLDER,exist_ok=True)
# limpa prints antigos para atualizar
for fn in os.listdir(FOLDER):
    if fn.endswith('.png'):
        try: os.remove(os.path.join(FOLDER,fn))
        except Exception: pass

def shot(name):
    sd=f'/sdcard/_print_{name}.png'
    adb(f'shell screencap -p {sd}'); dest=os.path.join(FOLDER,name+'.png'); adb(f'pull {sd} "{dest}"')
    print('saved',name); return dest

wm=adb('shell wm size'); W,H=1080,2400
m=re.search(r'(\d+)x(\d+)',wm)
if m: W,H=int(m.group(1)),int(m.group(2))
print('screen',W,H)

def swipe_down():
    adb(f'shell input swipe {W//2} {int(H*0.78)} {W//2} {int(H*0.30)} 300'); time.sleep(0.8)

def swipe_up():
    adb(f'shell input swipe {W//2} {int(H*0.30)} {W//2} {int(H*0.78)} 300'); time.sleep(0.8)

adb('shell am force-stop '+PKG); time.sleep(1)
adb('shell monkey -p '+PKG+' -c android.intent.category.LAUNCHER 1'); time.sleep(5)

# ---- Onboarding (captura cada passo antes de concluir) ----
shot('00_onboarding_inicio')
adb('shell input tap 540 1890'); time.sleep(0.8); shot('00b_onboarding_genero')
adb('shell input tap 540 2232'); time.sleep(1.2); shot('00c_onboarding_apos_comecar')
adb('shell input tap 540 2232'); time.sleep(1.5); shot('00d_pos_onboarding')

ABAS=[('01_nucleo','Núcleo',0),('02_arena','Arena',1),('03_terminal','Terminal',3),('04_mercado','Mercado',2),('05_ajustes','Ajustes',4)]
NAVY=H-22
for nome,label,idx in ABAS:
    cx=int(W*(idx+0.5)/5)
    adb(f'shell input tap {cx} {NAVY}'); time.sleep(1.8)
    shot(nome+'_topo')
    swipe_down(); shot(nome+'_meio'); swipe_down(); shot(nome+'_base'); swipe_up(); swipe_up()

# aba Ajustes: percorrer configs
cx=int(W*(4+0.5)/5); adb(f'shell input tap {cx} {NAVY}'); time.sleep(1.2)
for i in range(3): swipe_down(); shot(f'05_ajustes_secao_{i+1}')

# mascote overlay
shot('06_mascote_overlay')

# limpar temp device
adb('shell rm -f /sdcard/_print_*.png')

n=len([f for f in os.listdir(FOLDER) if f.endswith('.png')])
print('PASTA',FOLDER); print('DONE',n,'imagens')

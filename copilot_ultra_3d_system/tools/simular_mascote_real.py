import subprocess, time, re, io, sys, os
DEV='R9XY1016R6V'; PKG='com.seuprojeto.copilot'
sys.stdout=io.TextIOWrapper(sys.stdout.buffer,encoding='utf-8',errors='replace')
def adb(c,t=45): return subprocess.run(f'adb -s {DEV} {c}',shell=True,capture_output=True,text=True,encoding='utf-8',errors='replace',timeout=t).stdout
OUT=r'C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075\MQL5\docs\simulacao_visual\mascote_real'
os.makedirs(OUT,exist_ok=True)
def shot(name):
    adb(f'shell screencap -p /sdcard/{name}.png'); adb(f'pull /sdcard/{name}.png {OUT}\\{name}.png'); print('shot',name)
def dump(name):
    adb(f'shell uiautomator dump /sdcard/{name}.xml'); time.sleep(0.3); p=r'C:\Users\Micro\AppData\Local\Temp\opencode\masc.xml'; adb(f'pull /sdcard/{name}.xml {p}'); return open(p,encoding='utf-8',errors='replace').read() if os.path.exists(p) else ''

adb('shell am force-stop '+PKG); time.sleep(1); adb('shell monkey -p '+PKG+' -c android.intent.category.LAUNCHER 1'); time.sleep(5)
adb('shell dumpsys window | grep mCurrentFocus'); print('focus', adb('shell dumpsys window').find(PKG)>=0)
shot('01_mascote_inicial')
xml=dump('01')
print('app nodes', xml.count(PKG))
print('clickable', xml.count('clickable="true"'))
# find mascote window in dumpsys window
w=adb('shell dumpsys window windows')
for line in w.splitlines():
    if PKG in line or 'TYPE_APPLICATION_OVERLAY' in line or 'mFlags' in line:
        print(line.strip()[:180])
# screenshot after, try tap bottom-right mascote area
dm=adb('shell wm size'); m=re.search(r'(\d+)x(\d+)',dm); W,H=(int(m.group(1)),int(m.group(2))) if m else (1080,2400)
print('screen',W,H)
# tap probable mascote corner (inferior direito, ~190x247 +12)
tx=W-100; ty=int(H*0.33); adb(f'shell input tap {tx} {ty}'); time.sleep(1.2)
shot('02_apos_tocar_mascote')
xml2=dump('02'); print('app nodes after tap', xml2.count(PKG))
crash=adb('logcat -b crash -d'); app_crash='\n'.join(l for l in crash.splitlines() if PKG in l or 'copilot' in l.lower())
print('app crash?', bool(app_crash)); print(app_crash[:400])
print('OUT',OUT)

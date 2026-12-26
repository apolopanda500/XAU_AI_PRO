import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path

DEVICE = "R9XY1016R6V"
PKG = "com.seuprojeto.copilot"
ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "docs" / "auditoria_verdade"
OUT_DIR.mkdir(parents=True, exist_ok=True)


def adb(cmd: str, timeout: int = 20) -> str:
    res = subprocess.run(f"adb -s {DEVICE} {cmd}", shell=True, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    return ((res.stdout or "") + "\n" + (res.stderr or "")).strip()


def dump_ui(nome: str) -> list:
    xml_path = OUT_DIR / f"{nome}.xml"; png_path = OUT_DIR / f"{nome}.png"
    adb(f"shell screencap -p /sdcard/{nome}.png"); adb(f'pull /sdcard/{nome}.png "{png_path}"'); adb(f"shell rm /sdcard/{nome}.png")
    adb(f"shell uiautomator dump /sdcard/{nome}.xml"); adb(f'pull /sdcard/{nome}.xml "{xml_path}"'); adb(f"shell rm /sdcard/{nome}.xml")
    nos = []
    if xml_path.exists():
        try:
            tree = ET.parse(str(xml_path))
            for el in tree.iter("node"):
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", el.attrib.get("bounds", ""))
                if m:
                    x1, y1, x2, y2 = map(int, m.groups())
                    nos.append({"text": el.attrib.get("text", "").strip(), "desc": el.attrib.get("content-desc", "").strip(), "class": el.attrib.get("class", ""), "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2})
        except Exception:
            pass
    return nos


def clicar_elemento(nos, alvo) -> bool:
    for n in nos:
        if alvo.lower() in n["text"].lower() or alvo.lower() in n["desc"].lower():
            if n["cx"] > 0 and n["cy"] > 0:
                adb(f"shell input tap {n['cx']} {n['cy']}"); time.sleep(0.9); return True
    return False


def enviar_comando_no_terminal(nos, comando: str) -> bool:
    campo = next((n for n in nos if "campo_comando_terminal" in n["desc"]), None)
    if campo is None:
        campo = next((n for n in nos if "campo_comando_opencode" in n["desc"]), None)
    if campo is None:
        campo = next((n for n in nos if "EditText" in n["class"]), None)
    if campo is None:
        return False
    adb(f"shell input tap {campo['cx']} {campo['cy']}"); time.sleep(0.4)
    adb("shell input keyevent 123")
    for _ in range(40):
        adb("shell input keyevent 67")
    # Nao encadear && cru no Android; enviar comando unico por vez. '&&' e testado separado se possivel.
    cmd_escaped = comando.replace(" ", "%s")
    adb(f'shell input text "{cmd_escaped}"'); time.sleep(0.4)
    nos_atual = dump_ui("temp_antes_exec")
    if not clicar_elemento(nos_atual, "Executar") and not clicar_elemento(nos_atual, "Run"):
        adb("shell input keyevent 66")
    time.sleep(1.8); return True


def executar_auditoria_verdade():
    print("INICIANDO AUDITORIA REAL CELULAR -> PC (SEM SIMULACAO FALSA)...")
    devs = subprocess.run("adb devices", shell=True, capture_output=True, text=True).stdout
    if f"{DEVICE}\tdevice" not in devs:
        print(f"Dispositivo {DEVICE} nao encontrado."); return
    adb("logcat -c"); adb(f"shell monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(2.5)

    nos = dump_ui("01_inicio"); abriu_terminal = clicar_elemento(nos, "Terminal"); time.sleep(1.0); nos_term = dump_ui("02_aba_terminal")

    comandos_teste = ["pwd", "/sys", "whoami", "/help"]
    resultados = []
    for cmd in comandos_teste:
        ok = enviar_comando_no_terminal(nos_term, cmd)
        nos_pos = dump_ui("cmd_" + str(len(resultados) + 1)); textos = [n["text"] for n in nos_pos if n["text"]]
        resultados.append({"comando": cmd, "digitado_e_enviado": ok, "amostra_tela_apos": textos[-12:]}); nos_term = nos_pos

    # arquivo prova: enviar 'mkdir prova_pc' e 'touch prova_pc/...' separados (sem '&&' cru)
    enviar_comando_no_terminal(nos_term, "mkdir prova_pc"); nos_term = dump_ui("mkdir")
    enviar_comando_no_terminal(nos_term, "touch prova_pc/resposta_celular.txt"); nos_term = dump_ui("touch")

    sessao_persistida = adb(f"shell run-as {PKG} cat files/terminal_sessions_persist.json")
    runas_ok = "not debuggable" not in sessao_persistida.lower() and "unknown package" not in sessao_persistida.lower() and sessao_persistida.strip() != ""
    arquivo_prova = adb(f"shell run-as {PKG} ls -la files/copilot_workspace/prova_pc")
    crashes = adb("logcat -d -s AndroidRuntime:E")
    crashes = "\n".join(l for l in crashes.splitlines() if PKG in l or PKG.split(".")[-1] in l)
    (OUT_DIR / "resposta_bruta_terminal_celular.txt").write_text(sessao_persistida, encoding="utf-8")

    verdades = []; falhas = []
    if abriu_terminal: verdades.append("Aba Terminal localizada e aberta.")
    else: falhas.append("Nao foi possivel clicar na aba Terminal.")
    if "resposta_celular.txt" in arquivo_prova: verdades.append("CLI nativo criou arquivo no celular.")
    else: falhas.append("Arquivo prova_pc/resposta_celular.txt nao encontrado no celular: " + arquivo_prova[:200])
    if not runas_ok:
        falhas.append("run-as indisponivel (app RELEASE nao debuggable); nao da para provar arquivos internos por adb. Build debug para auditoria.")
    if any(r["digitado_e_enviado"] for r in resultados): verdades.append("Comandos digitados no campo real + Executar/ENTER.")
    else: falhas.append("Nao digitou comando no campo.")
    if "FATAL EXCEPTION" not in crashes: verdades.append("Zero crashes AndroidRuntime.")
    else: falhas.append("Crash: " + crashes[:300])
    # /sys honesto
    sys_ok = any(("CPU" in " ".join(r["amostra_tela_apos"]) or "RAM" in " ".join(r["amostra_tela_apos"]) or "BRT" in " ".join(r["amostra_tela_apos"]) or "RJ" in " ".join(r["amostra_tela_apos"])) for r in resultados if r["comando"] == "/sys")
    if not sys_ok: falhas.append("/sys nao apareceu claramente; honesto, nao invento.")

    veredito = "100_VERDADE_COMPROVADA" if not falhas else "DIVERGENCIAS_ENCONTRADAS"
    relatorio = {"timestamp_br": datetime.now().strftime("%d/%m/%Y %H:%M:%S"), "dispositivo": DEVICE, "app_release_debuggable_assumido": False, "verdades_comprovadas": verdades, "falhas_ou_mentiras_detectadas": falhas, "comandos_testados": resultados, "evidencia_arquivo_celular": arquivo_prova, "runas_ok": runas_ok, "veredito_final": veredito}
    laudo = ROOT / "docs" / "RELATORIO_VERDADE_E2E_PC.json"; laudo.write_text(json.dumps(relatorio, indent=2, ensure_ascii=False), encoding="utf-8")
    print("=" * 68); print("AUDITORIA CELULAR -> PC CONCLUIDA:", veredito); print("Verdades:", verdades); print("Divergencias:", falhas); print("Relatorio:", laudo); print("=" * 68)


if __name__ == "__main__":
    executar_auditoria_verdade()

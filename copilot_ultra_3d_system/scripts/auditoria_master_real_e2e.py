"""Auditoria E2E real do Copilot Ultra 3D no aparelho fisico.

Honestidade do metodo:
- O APK release NAO e depuravel, entao `run-as` nao le a pasta privada do app.
- A prova de execucao vem da propria UI (campo, resposta do Terminal) + prints,
  e da saida do CLI nativo (`ls`) que roda dentro do app.
- Nenhum token, ordem real ou alteracao de risco e executada.
"""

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
OUT_DIR = ROOT / "docs" / "auditoria_master_real"
OUT_DIR.mkdir(parents=True, exist_ok=True)


def run_cmd(cmd: str, timeout: int = 120) -> str:
    res = subprocess.run(
        cmd, shell=True, capture_output=True, text=True,
        encoding="utf-8", errors="replace", timeout=timeout,
    )
    return (res.stdout + "\n" + res.stderr).strip()


def adb(cmd: str, timeout: int = 30) -> str:
    return run_cmd(f"adb -s {DEVICE} {cmd}", timeout=timeout)


def dump_ui(etapa: str):
    png = OUT_DIR / f"{etapa}.png"
    xml = OUT_DIR / f"{etapa}.xml"
    adb("shell input keyevent 224")
    adb(f"shell screencap -p /sdcard/{etapa}.png")
    adb(f'pull /sdcard/{etapa}.png "{png}"')
    adb(f"shell rm /sdcard/{etapa}.png")
    adb(f"shell uiautomator dump /sdcard/{etapa}.xml")
    adb(f'pull /sdcard/{etapa}.xml "{xml}"')
    adb(f"shell rm /sdcard/{etapa}.xml")

    nos = []
    if xml.exists():
        try:
            for el in ET.parse(xml).iter("node"):
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", el.attrib.get("bounds", ""))
                if not m:
                    continue
                x1, y1, x2, y2 = map(int, m.groups())
                nos.append({
                    "text": el.attrib.get("text", "").strip(),
                    "desc": el.attrib.get("content-desc", "").strip(),
                    "class": el.attrib.get("class", ""),
                    "cx": (x1 + x2) // 2,
                    "cy": (y1 + y2) // 2,
                })
        except Exception as exc:
            print(f"  aviso: XML invalido em {etapa}: {exc}")
    return nos


def clicar(nos, termo: str) -> bool:
    for n in nos:
        if termo.lower() in n["text"].lower() or termo.lower() in n["desc"].lower():
            if n["cx"] > 0 and n["cy"] > 0:
                adb(f"shell input tap {n['cx']} {n['cy']}")
                time.sleep(0.9)
                return True
    return False


def clicar_aba(nos, nome: str) -> bool:
    """Toca apenas o rotulo da barra inferior (evita textos descritivos iguais)."""
    candidatos = [
        n for n in nos
        if n["text"].strip().lower() == nome.lower() or n["desc"].strip().lower() == nome.lower()
    ]
    candidatos = [n for n in candidatos if n["cy"] > 2050] or candidatos
    if not candidatos:
        return False
    alvo = max(candidatos, key=lambda n: n["cy"])
    adb(f"shell input tap {alvo['cx']} {alvo['cy']}")
    time.sleep(0.9)
    return True


def teclado_aberto() -> bool:
    return "mInputShown=true" in adb("shell dumpsys input_method")


def localizar_campo(tentativas: int = 8):
    for i in range(tentativas):
        nos = dump_ui("_tmp_campo")
        campo = next((n for n in nos if "campo_comando_terminal" in n["desc"]), None)
        if campo is None:
            campo = next((n for n in nos if "EditText" in n["class"]), None)
        if campo:
            return campo, nos
        y1, y2 = ("1850", "700") if i % 2 == 0 else ("700", "1850")
        adb(f"shell input swipe 540 {y1} 540 {y2} 300")
        time.sleep(0.8)
    return None, dump_ui("_tmp_campo_falhou")


def localizar_run(tentativas: int = 8):
    for i in range(tentativas):
        nos = dump_ui("_tmp_run")
        run = next((n for n in nos if n["text"] == "Run"), None)
        if run:
            return run
        y1, y2 = ("1850", "700") if i % 2 == 0 else ("700", "1850")
        adb(f"shell input swipe 540 {y1} 540 {y2} 300")
        time.sleep(0.7)
    return None


def enviar_comando(comando: str, etapa: str, espera: int = 12):
    campo, nos = localizar_campo()
    if campo is None:
        # garante que estamos na aba Terminal antes de desistir
        clicar_aba(nos, "Terminal")
        time.sleep(1)
        campo, _ = localizar_campo()
    if campo is None:
        return {"comando": comando, "enviado": False, "erro": "campo nao encontrado"}

    adb(f"shell input tap {campo['cx']} {campo['cy']}")
    time.sleep(0.7)
    adb("shell input keyevent 123")
    adb("shell input keyevent " + " ".join(["67"] * 80))
    time.sleep(0.6)

    adb(f'shell input text "{comando.replace(" ", "%s")}"')
    time.sleep(0.6)

    if teclado_aberto():
        adb("shell input keyevent 4")
        time.sleep(0.7)

    run = localizar_run()
    if run is None:
        return {"comando": comando, "enviado": False, "erro": "botao Run nao encontrado"}
    adb(f"shell input tap {run['cx']} {run['cy']}")
    time.sleep(espera)

    nos = dump_ui(etapa)
    textos = [n["text"] for n in nos if n["text"]]
    (OUT_DIR / f"{etapa}.txt").write_text("\n".join(textos), encoding="utf-8")
    return {"comando": comando, "enviado": True, "saida_visivel": textos[-30:]}


def main():
    print("INICIANDO AUDITORIA E2E REAL (celular -> PC)...")
    if f"{DEVICE}\tdevice" not in run_cmd("adb devices"):
        print(f"APARELHO {DEVICE} NAO CONECTADO.")
        return

    adb("logcat -c")
    adb(f"shell monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(4)

    verdades = []
    divergencias = []
    limitacoes = []

    # 1. Navegar pelas 5 abas
    abas_ok = 0
    for aba in ["Núcleo", "Arena", "Mercado", "Ajustes", "Terminal"]:
        nos = dump_ui(f"01_aba_{aba.lower()}")
        if clicar_aba(nos, aba):
            abas_ok += 1
            time.sleep(0.7)
    if abas_ok == 5:
        verdades.append("5/5 abas navegadas via toque real.")
    else:
        divergencias.append(f"Apenas {abas_ok}/5 abas responderam ao toque.")

    # 2. Garantir Terminal aberto (pela barra inferior, nao por texto descritivo)
    nos = dump_ui("02_terminal")
    clicar_aba(nos, "Terminal")
    time.sleep(1)

    # 3. Bateria real de comandos
    resultados = []
    roteiro = [
        ("clima Campo Grande RJ", "03_clima", 14),
        ("diagnostico completo do sistema", "04_diagnostico", 8),
        ("analise mercado", "05_mercado", 14),
        ("mkdir auditoria_final", "06_mkdir", 6),
        ("touch auditoria_final/ok_pc.txt", "07_touch", 6),
        ("ls auditoria_final", "08_ls", 6),
        ("/sys", "09_sys", 6),
        ("/models", "10_models", 6),
    ]
    for comando, etapa, espera in roteiro:
        print(f"  -> {comando}")
        resultados.append(enviar_comando(comando, etapa, espera))

    # 4. Evidencias por texto real do Terminal
    def saida_de(etapa):
        p = OUT_DIR / f"{etapa}.txt"
        return p.read_text(encoding="utf-8", errors="replace") if p.exists() else ""

    clima = saida_de("03_clima")
    diag = saida_de("04_diagnostico")
    mercado = saida_de("05_mercado")
    ls = saida_de("08_ls")
    models = saida_de("10_models")

    if "Clima agora" in clima and "°C" in clima:
        verdades.append("Clima real Open-Meteo respondeu com temperatura.")
    else:
        divergencias.append("Clima real nao confirmado na resposta.")

    if "DIAGNÓSTICO LOCAL" in diag and "[LOCAL] Modelos" in diag:
        verdades.append("Diagnostico local executou /sys + matriz de modelos + /ps sem LLM.")
    else:
        divergencias.append("Diagnostico local nao confirmado.")

    if "BTCUSD" in mercado and "sem ordem real" in mercado.lower():
        verdades.append("Analise de mercado local respondeu com guarda 'sem ordem real'.")
    else:
        divergencias.append("Analise de mercado nao confirmada com guarda.")

    if "ok_pc.txt" in ls:
        verdades.append("CLI nativo criou e listou auditoria_final/ok_pc.txt dentro do app.")
    else:
        divergencias.append("Arquivo auditoria_final/ok_pc.txt nao apareceu no `ls` do app.")

    if "Provedores" in models:
        verdades.append("/models listou os provedores gratuitos.")
    else:
        divergencias.append("/models nao confirmado.")

    # 5. run-as (se o APK instalado permitir) — prova fisica no aparelho
    run_as = adb(f"shell run-as {PKG} ls -la files/copilot_workspace/auditoria_final", timeout=20)
    if "not debuggable" in run_as:
        limitacoes.append("run-as indisponivel: APK release nao depuravel. Prova feita pela UI/CLI do app.")
    else:
        (OUT_DIR / "run_as_workspace.txt").write_text(run_as, encoding="utf-8")
        if "ok_pc.txt" in run_as:
            verdades.append("run-as confirmou fisicamente files/copilot_workspace/auditoria_final/ok_pc.txt.")
        else:
            divergencias.append(f"run-as nao encontrou ok_pc.txt: {run_as[:160]}")
        sessoes = adb(f"shell run-as {PKG} ls files/copilot_saved_sessions", timeout=20)
        (OUT_DIR / "run_as_sessoes.txt").write_text(sessoes, encoding="utf-8")

    # 6. Crash check
    crashes = adb(f"logcat -d -s AndroidRuntime:E {PKG}:E", timeout=30)
    if "FATAL EXCEPTION" not in crashes:
        verdades.append("Zero crashes fatais durante a bateria.")
    else:
        divergencias.append("Crash fatal detectado no logcat.")

    # 7. Validadores do repositorio
    val_dic = run_cmd("python scripts\\validar_dicionarios.py")
    val_cantos = run_cmd("python scripts\\validar_cantos_e_tempos.py")
    if "RESULTADO: OK" in val_dic:
        verdades.append("validar_dicionarios.py aprovado.")
    else:
        divergencias.append(f"validar_dicionarios.py: {val_dic[-200:]}")
    if "15/15" in val_cantos:
        verdades.append("validar_cantos_e_tempos.py 15/15 aprovado.")
    else:
        divergencias.append(f"validar_cantos_e_tempos.py: {val_cantos[-200:]}")

    laudo = {
        "data_hora_rj": datetime.now().strftime("%d/%m/%Y %H:%M:%S"),
        "dispositivo": DEVICE,
        "pacote": PKG,
        "verdades_comprovadas": verdades,
        "divergencias_encontradas": divergencias,
        "limitacoes_do_metodo": limitacoes,
        "comandos": resultados,
        "veredito": "APROVADO_REAL" if not divergencias else "AJUSTES_PENDENTES",
    }
    laudo_path = ROOT / "docs" / "LAUDO_AUDITORIA_MASTER_REAL.json"
    laudo_path.write_text(json.dumps(laudo, indent=2, ensure_ascii=False), encoding="utf-8")

    print("\n" + "=" * 70)
    print(f"AUDITORIA CONCLUIDA -> {laudo['veredito']}")
    print(f"Verdades ({len(verdades)}):")
    for v in verdades:
        print(f"  [OK] {v}")
    print(f"Divergencias ({len(divergencias)}):")
    for d in divergencias:
        print(f"  [!] {d}")
    print(f"Limitacoes ({len(limitacoes)}):")
    for l in limitacoes:
        print(f"  [-] {l}")
    print(f"Laudo: {laudo_path}")
    print("=" * 70)


if __name__ == "__main__":
    main()

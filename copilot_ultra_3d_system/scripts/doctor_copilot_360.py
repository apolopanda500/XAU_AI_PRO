import json
import os
import re
import subprocess
import time
import urllib.request
from pathlib import Path

DEVICE = "R9XY1016R6V"
PKG = "com.seuprojeto.copilot"
HUB_URL = "https://copilot-ultra-3d-hub.onrender.com"
ROOT_DIR = Path(__file__).resolve().parent.parent
ANDROID_SRC = ROOT_DIR / "android-mascot-app" / "app" / "src" / "main"


def run_cmd(cmd: str) -> str:
    res = subprocess.run(cmd, shell=True, capture_output=True, text=True)
    return (res.stdout + "\n" + res.stderr).strip()


def adb(cmd: str) -> str:
    return run_cmd(f"adb -s {DEVICE} {cmd}")


class CopilotDoctor360:
    def __init__(self):
        self.falhas = []
        self.avisos = []
        self.aprovados = []

    def registrar_falha(self, categoria: str, titulo: str, detalhe: str, correcao: str):
        self.falhas.append({
            "categoria": categoria,
            "titulo": titulo,
            "detalhe": detalhe,
            "correcao_sugerida": correcao,
        })
        print(f"  [FAIL] {categoria} -> {titulo}: {detalhe}")

    def registrar_aviso(self, categoria: str, titulo: str, detalhe: str):
        self.avisos.append({"categoria": categoria, "titulo": titulo, "detalhe": detalhe})
        print(f"  [WARN] {categoria} -> {titulo}: {detalhe}")

    def registrar_ok(self, categoria: str, titulo: str):
        self.aprovados.append({"categoria": categoria, "titulo": titulo})
        print(f"  [OK] {categoria} -> {titulo}")

    # 1. AUDITORIA ESTATICA DE CODIGO-FONTE (Caça bugs antes mesmo de compilar)
    def auditar_codigo_fonte(self):
        print("\n[1/5] Auditando codigo-fonte Kotlin & Python...")
        kt_files = list(ANDROID_SRC.rglob("*.kt")) if ANDROID_SRC.exists() else []

        for f in kt_files:
            try:
                conteudo = f.read_text(encoding="utf-8", errors="ignore")
            except Exception:
                continue
            nome = f.name

            if "?? MODO" in conteudo or "?? " in conteudo:
                self.registrar_falha(
                    "Encoding/UI",
                    f"Emoji corrompido (??) em {nome}",
                    "Caracteres '??' detectados em strings de interface.",
                    "Substitua por escapes Unicode (ex: \\uD83D\\uDD25 para fogo).",
                )

            if nome == "MascotOverlayService.kt":
                if "bolha" in conteudo.lower() or "bubble" in conteudo.lower():
                    if ".measure(" not in conteudo:
                        self.registrar_falha(
                            "Layout Overlay",
                            "Bolha posicionada sem .measure() previo",
                            "Sem chamar view.measure(), measuredHeight pode ser 0 ou usar altura antiga, jogando a nuvem longe do mascote.",
                            "Chame bolhaView.measure(...) antes de calcular bolhaParams.y = mascotParams.y - bolhaView.measuredHeight - margemDp.",
                        )
                    else:
                        self.registrar_ok("Layout Overlay", "Medicao previa da bolha presente no MascotOverlayService.kt")

            if "ScrollView(" in conteudo and "StableScrollView" not in conteudo and nome == "MainActivity.kt":
                self.registrar_aviso(
                    "Estabilidade Scroll",
                    "ScrollView padrao detectado no MainActivity.kt",
                    "Pode causar salto para o topo ao clicar em botoes.",
                )

        hub_py = ROOT_DIR / "nuvem_mcp_hub" / "cloud_copilot_hub.py"
        if hub_py.exists():
            py_check = run_cmd(f'python -m py_compile "{hub_py}"')
            if py_check:
                self.registrar_falha("Hub Python", "Erro de sintaxe em cloud_copilot_hub.py", py_check, "Corrija o import ou indentacao apontada.")
            else:
                self.registrar_ok("Hub Python", "Sintaxe de cloud_copilot_hub.py 100% integrante")

    # 2. AUDITORIA DE JANELAS FLUTUANTES NO APARELHO (Distancia real Mascote <-> Bolha)
    def auditar_geometria_overlay_no_celular(self):
        print("\n[2/5] Medindo distancia real entre Mascote e Bolha na tela do celular...")
        win_dump = adb("shell dumpsys window windows")
        if "no devices" in win_dump or not win_dump:
            self.registrar_aviso("Dispositivo ADB", "Aparelho R9XY1016R6V nao conectado no momento", "Conecte via USB para auditoria fisica.")
            return

        blocos = win_dump.split("Window #")
        janelas_app = []
        for b in blocos:
            if PKG in b:
                m_frame = re.search(r"mFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
                if m_frame:
                    x1, y1, x2, y2 = map(int, m_frame.groups())
                    janelas_app.append({"x1": x1, "y1": y1, "x2": x2, "y2": y2, "w": x2 - x1, "h": y2 - y1})

        if len(janelas_app) >= 2:
            janelas_app.sort(key=lambda j: j["y1"])
            sup, inf = janelas_app[0], janelas_app[1]
            distancia_px = inf["y1"] - sup["y2"]
            print(f"     -> Janela Superior: {sup} | Janela Inferior: {inf} | Distancia vertical: {distancia_px}px")
            if distancia_px > 90:
                self.registrar_falha(
                    "Alinhamento Bolha",
                    f"Nuvem de pensamento muito distante ({distancia_px}px acima do mascote)",
                    f"A base da bolha termina em y={sup['y2']} e o topo do mascote comeca em y={inf['y1']}.",
                    "Ajuste bolhaParams.y = mascotParams.y - alturaBolha - (10 * density).toInt().",
                )
            else:
                self.registrar_ok("Alinhamento Bolha", f"Distancia vertical ideal ({distancia_px}px)")
        else:
            self.registrar_ok("Janelas Overlay", f"{len(janelas_app)} janela(s) ativa(s) detectada(s) no WindowManager")

    # 3. CAÇA A CRASHES E ANRs RECENTES NO LOGCAT
    def auditar_crashes_e_memoria(self):
        print("\n[3/5] Verificando crashes silenciosos (FATAL EXCEPTION / ANR) e consumo de RAM...")
        logs = adb("logcat -d -t 400")
        if "no devices" in logs or not logs:
            return

        encontrou = False
        for linha in logs.splitlines():
            if PKG in linha and ("FATAL EXCEPTION" in linha or "ANR in" in linha or "OutOfMemoryError" in linha):
                self.registrar_falha("Estabilidade Runtime", "Crash ou ANR detectado no Logcat", linha.strip(), "Inspecione a stacktrace completa com adb logcat -b crash.")
                encontrou = True
                break
        if not encontrou:
            self.registrar_ok("Estabilidade Runtime", "Zero crashes ou ANRs nos ultimos 400 eventos do sistema")

        mem = adb("shell dumpsys meminfo " + PKG)
        m_pss = re.search(r"TOTAL PSS:\s+(\d+)", mem)
        if m_pss:
            mb = int(m_pss.group(1)) / 1024.0
            if mb > 380:
                self.registrar_aviso("Memoria RAM", f"Consumo elevado de RAM: {mb:.1f} MB", "Verifique bitmaps ou modelos 3D em cache.")
            else:
                self.registrar_ok("Memoria RAM", f"Consumo saudavel: {mb:.1f} MB")

    # 4. SIMULACAO DE ESTRESSE DE REDE E RECUPERACAO
    def simular_caos_e_recuperacao(self):
        print("\n[4/5] Executando simulacao de estresse (Arraste + Modo Aviao + Reconexao)...")
        pid_antes = adb("shell pidof " + PKG)
        if not pid_antes or "no devices" in pid_antes:
            return

        adb("shell input swipe 400 1200 700 900 350")
        time.sleep(1)
        adb("shell cmd connectivity airplane-mode enable")
        time.sleep(2)
        adb("shell cmd connectivity airplane-mode disable")
        time.sleep(3)

        pid_depois = adb("shell pidof " + PKG)
        if pid_antes.strip() == pid_depois.strip() and pid_depois.strip() != "":
            self.registrar_ok("Resiliencia 24/7", f"App sobreviveu ao arraste e oscilacao de rede sem reiniciar (PID {pid_depois})")
        else:
            self.registrar_falha("Resiliencia 24/7", "Processo reiniciou durante oscilacao de rede", f"PID mudou de {pid_antes} para {pid_depois}", "Verifique tratamento de excecao no AlwaysOnlineLiveEngine.")

    # 5. AUDITORIA DO HUB NUVEM (RENDER)
    def auditar_hub_nuvem(self):
        print("\n[5/5] Testando latencia e rotas do Hub na Nuvem...")
        inicio = time.time()
        try:
            with urllib.request.urlopen(f"{HUB_URL}/health", timeout=10) as resp:
                lat_ms = int((time.time() - inicio) * 1000)
                if resp.status == 200:
                    self.registrar_ok("Hub Render", f"Online e saudavel (HTTP 200 em {lat_ms}ms)")
                else:
                    self.registrar_falha("Hub Render", f"Status inesperado HTTP {resp.status}", "", "Verifique logs no painel do Render.")
        except Exception as e:
            self.registrar_falha("Hub Render", "Falha ao conectar no Render", str(e), "Verifique conexao com a internet ou status do servico.")

    def gerar_relatorio_final(self):
        relatorio = {
            "resumo": {
                "aprovados": len(self.aprovados),
                "avisos": len(self.avisos),
                "falhas_criticas": len(self.falhas),
            },
            "falhas": self.falhas,
            "avisos": self.avisos,
            "aprovados": self.aprovados,
        }
        out_path = ROOT_DIR / "docs" / "DIAGNOSTICO_DOCTOR_360.json"
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(relatorio, indent=2, ensure_ascii=False), encoding="utf-8")

        print("\n" + "=" * 60)
        print(f"DOCTOR360 CONCLUIDO: {len(self.aprovados)} OK | {len(self.avisos)} AVISOS | {len(self.falhas)} FALHAS")
        print(f"Laudo completo salvo em: {out_path}")
        print("=" * 60)


if __name__ == "__main__":
    doc = CopilotDoctor360()
    doc.auditar_codigo_fonte()
    doc.auditar_geometria_overlay_no_celular()
    doc.auditar_crashes_e_memoria()
    doc.simular_caos_e_recuperacao()
    doc.auditar_hub_nuvem()
    doc.gerar_relatorio_final()

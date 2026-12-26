"""Servidor MCP de Visão em Tempo Real para validação do Copilot Ultra 3D System."""
import subprocess
import base64
import xml.etree.ElementTree as ET
import json
import time

DEVICE = "R9XY1016R6V"
PKG = "com.seuprojeto.copilot"


def adb(cmd: str) -> str:
    """Executa comando ADB e retorna saída padrão."""
    res = subprocess.run(f"adb -s {DEVICE} {cmd}", shell=True, capture_output=True, text=True)
    return res.stdout.strip()


def capturar_percepcao_tempo_real() -> dict:
    """Captura screenshot em Base64 + extrai elementos visíveis com coordenadas."""
    adb("shell screencap -p /sdcard/mcp_live.png")
    adb("pull /sdcard/mcp_live.png ./mcp_live.png")
    adb("shell uiautomator dump /sdcard/mcp_live.xml")
    adb("pull /sdcard/mcp_live.xml ./mcp_live.xml")

    with open("./mcp_live.png", "rb") as f:
        img_b64 = base64.b64encode(f.read()).decode("utf-8")

    elementos = []
    try:
        tree = ET.parse("./mcp_live.xml")
        for node in tree.getroot().iter("node"):
            texto = node.attrib.get("text", "")
            desc = node.attrib.get("content-desc", "")
            bounds = node.attrib.get("bounds", "")
            clicavel = node.attrib.get("clickable", "false")
            if texto or desc or clicavel == "true":
                coords = bounds.replace("][", ",").replace("[", "").replace("]", "").split(",")
                if len(coords) == 4:
                    cx = (int(coords[0]) + int(coords[2])) // 2
                    cy = (int(coords[1]) + int(coords[3])) // 2
                    elementos.append({
                        "texto": texto,
                        "descricao": desc,
                        "clicavel": clicavel == "true",
                        "centro": [cx, cy],
                        "bounds": bounds
                    })
    except Exception as e:
        elementos.append({"erro_xml": str(e)})

    return {
        "timestamp": time.time(),
        "elementos_tela": elementos,
        "screenshot_base64": img_b64
    }


def tocar_por_texto_exato(texto_alvo: str) -> str:
    """Encontra botão pelo texto e clica no centro."""
    percepcao = capturar_percepcao_tempo_real()
    for el in percepcao["elementos_tela"]:
        if texto_alvo.lower() in el.get("texto", "").lower() or texto_alvo.lower() in el.get("descricao", "").lower():
            cx, cy = el["centro"]
            adb(f"shell input tap {cx} {cy}")
            return f"Toque preciso executado em '{texto_alvo}' nas coordenadas ({cx}, {cy})."
    return f"Elemento '{texto_alvo}' não encontrado na tela atual."


def executar_bateria_precisao(id_bateria: str) -> dict:
    """Executa cenário controlado com verificação antes/depois."""
    antes = capturar_percepcao_tempo_real()
    
    if id_bateria == "B1_EXPLORAR_ARENA_E_SKINS":
        tocar_por_texto_exato("Arena")
        time.sleep(1.5)
    elif id_bateria == "B2_TESTE_MODO_SECRETO_8TAPS":
        wm_size = adb("shell wm size")
        largura, altura = map(int, wm_size.split(":")[-1].strip().split("x"))
        x_alvo, y_alvo = int(largura * 0.08), int(altura * 0.90)
        for _ in range(8):
            adb(f"shell input tap {x_alvo} {y_alvo}")
            time.sleep(1.4)
    elif id_bateria == "B3_ESTRESSE_TERMICO_60_TO_15FPS":
        adb("shell dumpsys battery unplug")
        adb("shell dumpsys battery set level 10")
        adb("shell dumpsys battery set temp 430")
        time.sleep(3)
    elif id_bateria == "B4_CEREBRO_OFFLINE_MODO_AVIAO":
        adb("shell cmd connectivity airplane-mode enable")
        time.sleep(3)
    
    depois = capturar_percepcao_tempo_real()
    return {"bateria": id_bateria, "antes": antes["elementos_tela"], "depois": depois["elementos_tela"]}


if __name__ == "__main__":
    # Exemplo: mostrar elementos da tela ao executar diretamente
    elementos = capturar_percepcao_tempo_real()["elementos_tela"]
    print(f"Elementos encontrados na tela: {len(elementos)}")
    for el in elementos[:5]:  # Mostrar os primeiros 5
        print(f"  - {el.get('texto', 'Sem texto')}: bounds={el.get('bounds')}, clicável={el.get('clicavel')}")
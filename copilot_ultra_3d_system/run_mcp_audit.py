import json
import time
import sys

import mcp_realtime_vision_server as mcp

baterias = [
    "B1_EXPLORAR_ARENA_E_SKINS",
    "B2_TESTE_MODO_SECRETO_8TAPS",
    "B3_ESTRESSE_TERMICO_60_TO_15FPS",
    "B4_CEREBRO_OFFLINE_MODO_AVIAO",
    "B5_DEEP_DOZE_SURVIVAL",
    "B6_SCREEN_VISION_OCR",
    "B7_MIDNIGHT_RESET_SP",
    "B8_AUDIO_FOCUS_FREE_MODE",
    "B9_MEMORY_PRESSURE_STRESS",
    "B10_TOUCH_PASSTHROUGH_AUDIT"
]

resultados = []

for i, bateria in enumerate(baterias, 1):
    print(f"[{i}/10] Executando {bateria}...")
    try:
        res = mcp.executar_bateria_precisao(bateria)
        res["sucesso"] = True
        # Tenta capturar antes/depois, mas não falha se demorar
        try:
            antes = mcp.capturar_percepcao_tempo_real()
            depois = mcp.capturar_percepcao_tempo_real()
            res["antes"] = len(antes["elementos_tela"])
            res["depois"] = len(depois["elementos_tela"])
        except Exception as e:
            res["antes"] = 0
            res["depois"] = 0
            res["percepcao_erro"] = str(e)[:200]
    except Exception as e:
        res = {"bateria": bateria, "sucesso": False, "erro": str(e)[:300]}
    resultados.append(res)
    print(f"  -> Concluído: sucesso={res.get('sucesso', False)}")
    time.sleep(1)  # Small delay between batteries

aprovadas = sum(1 for r in resultados if r.get("sucesso", False))

relatorio = {
    "dispositivo": "R9XY1016R6V",
    "sistema": "Copilot Ultra 3D System v4.0",
    "total_baterias": len(resultados),
    "baterias_aprovadas": aprovadas,
    "status_geral": "APTO" if aprovadas == len(resultados) else "REQUER_AJUSTES",
    "resultados_detalhados": resultados,
    "timestamp": time.time()
}

with open("relatorio_auditoria_mcp.json", "w", encoding="utf-8") as f:
    json.dump(relatorio, f, indent=2, ensure_ascii=False)

print(f"\n[AUDITORIA CONCLUIDA] {aprovadas}/{len(resultados)} aprovadas. Salvo em relatorio_auditoria_mcp.json")
print(f"Status geral: {relatorio['status_geral']}")
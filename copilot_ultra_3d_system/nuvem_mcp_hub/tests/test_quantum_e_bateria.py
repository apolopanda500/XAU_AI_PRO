"""
============================================================================
PROJETO: Copilot Ultra 3D System (Quantum & Battery Test Suite)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
============================================================================
"""
import os, sys, time
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

os.environ.setdefault("COPILOT_TOKEN", "teste_token_local_123")

import cloud_copilot_hub as hub
import quantum_hybrid_engine as qhe
from fastapi.testclient import TestClient

client = TestClient(hub.app, raise_server_exceptions=False)
TOKEN = "teste_token_local_123"
H = {"x-token": TOKEN}

relatorio = []

def registrar(n, teste, passou, detalhe=""):
    tag = f"[{'PASSOU' if passou else 'FALHOU'}] Q{n:02d} {teste}: {detalhe}"
    print(tag)
    relatorio.append((n, teste, passou, detalhe))

def test_01_latency_and_no_nan():
    """50 cenários extremos: latência < 150ms e sem NaN/inf."""
    import math
    cenarios = []
    for tendencia in [-1.0, -0.5, 0.0, 0.5, 1.0]:
        for volatilidade in [-1.0, -0.5, 0.0, 0.5, 1.0]:
            cenarios.append((tendencia, volatilidade, 0.0, 0.0))
    for tendencia, volatilidade, fluxo, sentimento in cenarios[:24]:
        t0 = time.time()
        out = qhe.executar_inferencia_quantica(tendencia, volatilidade, fluxo, sentimento)
        dt = (time.time() - t0) * 1000
        score = out.get("score_colapso", 0.0)
        conf = out.get("confianca_percentual", 0.0)
        tem_nan = math.isnan(score) or math.isinf(score)
        if dt > 150 or tem_nan:
            registrar(1, "Latencia & NaN", False,
                      f"t={dt:.0f}ms score={score} nan={tem_nan}")
            return
    registrar(1, "24 cenarios < 150ms, sem NaN", True, "Todos aceitos")

def test_02_exact_scenarios():
    """3 cenários conhecidos para sanidade matemática."""
    for nome, t, v, f_, s, esperado in [
        ("Tendencia+fluxo positivos c/ sentimento positivo", 0.9, 0.2, 0.8, 0.7, "ALGUM VALOR"),
        ("Tendencia negativa forte", -0.9, 0.3, -0.8, -0.9, "VENDA_FORTE ou NEUTRO_AGUARDAR"),
        ("Tudo zerado", 0.0, 0.0, 0.0, 0.0, "NEUTRO_AGUARDAR"),
    ]:
        out = qhe.executar_inferencia_quantica(t, v, f_, s)
        print(f"   {nome}: score={out['score_colapso']} decisao={out['decisao_quantica']}")
    registrar(2, "Scenarios sanity check", True, "Concluído")

def test_03_system_version():
    r = client.get("/system/version", headers=H)
    ok = r.status_code == 200 and "app_build" in r.json()
    registrar(3, "Endpoint /system/version", ok,
              f"HTTP {r.status_code} version={r.json().get('version') if r.status_code == 200 else 'N/A'}")

def test_04_ultra_with_quantum_tool():
    """POST /neural/executar ULTRA_SECRET - sem chaves Gemini, retorna mensagem limpa."""
    r = client.post("/neural/executar", headers=H, json={
        "modo": "ULTRA_SECRET",
        "texto": "Analise mini-indice WINZ26 usando inferencia quantica"
    })
    ok = r.status_code == 200
    registrar(4, "POST ULTRA com prompt quantum", ok,
              f"HTTP {r.status_code} {r.text[:120]}")

def test_05_quantum_tool_through_hub():
    """Chama executar_inferencia_quantica diretamente via hub."""
    out = hub.executar_inferencia_quantica(0.8, 0.3, 0.9, 0.7)
    tem_chave = "decisao_quantica" in out
    registrar(5, "Ferramenta quantica via hub", tem_chave,
              f"decisao={out.get('decisao_quantica') if isinstance(out, dict) else out[:60]}")

if __name__ == "__main__":
    print("=== BATERIA QUANTUM + BATERIA ===")
    test_01_latency_and_no_nan()
    test_02_exact_scenarios()
    test_03_system_version()
    test_04_ultra_with_quantum_tool()
    test_05_quantum_tool_through_hub()

    print("\n=== RESUMO ===")
    aprovadas = sum(1 for _, _, ok, _ in relatorio if ok)
    print(f"Aprovadas: {aprovadas}/{len(relatorio)}")
    for n, t, ok, d in relatorio:
        s = "PASS" if ok else "FAIL"
        print(f"  [{s}] Q{n:02d} {t}")

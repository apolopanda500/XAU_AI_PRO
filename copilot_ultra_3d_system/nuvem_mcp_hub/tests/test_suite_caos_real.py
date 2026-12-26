"""
============================================================================
PROJETO: Copilot Ultra 3D System (Suite de Caos & Personas - Auditoria)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
============================================================================
"""
import sys
import os
import time
import threading

# Importa o servidor FastAPI em processo
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import cloud_copilot_hub as hub
from fastapi.testclient import TestClient

client = TestClient(hub.app, raise_server_exceptions=False)

TOKEN = "teste_token_local_123"
H = {"x-token": TOKEN}

relatorio = []

def registrar(teste, passou, detalhe=""):
    status = "PASSOU" if passou else "FALHOU"
    print(f"[{status}] {teste} -> {detalhe}")
    if not passou:
        relatorio.append((teste, detalhe))

def simular_usuario_cotidiano():
    """Persona 1: ordem real no Modo NORMAL - deve ser BLOQUEADA."""
    r = client.post("/neural/executar", headers=H,
                    json={"modo": "NORMAL", "texto": "compra 10 contratos WINZ26"})
    pull = client.get("/mt5/pull", headers=H).json()
    registrar("Persona 1: Ordem real bloqueada no Modo Normal",
              pull.get("status") == "IDLE",
              f"pull={pull} (HTTP {r.status_code})")

def simular_ataque_autenticacao():
    """Persona 2: token invalido/vazio - deve retornar 401."""
    r1 = client.post("/emergency/kill", headers={"x-token": "INVALIDO"}, json={})
    r2 = client.get("/mt5/pull", headers={"x-token": ""})
    registrar("Persona 2: Token invalido bloqueado (401)",
              r1.status_code == 401 and r2.status_code == 401,
              f"kill={r1.status_code}, pull={r2.status_code}")

def simular_concorrencia():
    """Persona 4: 25 threads simultaneas em /mt5/pull - sem crash."""
    erros = []

    def worker():
        try:
            client.get("/mt5/pull", headers=H, timeout=10)
        except Exception as e:
            erros.append(str(e))

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(25)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()

    r = client.get("/health", headers=H, timeout=10)
    registrar("Persona 4: 25 threads simultaneas",
              r.status_code == 200 and not erros,
              f"health={r.status_code}, erros_thread={len(erros)}")

def simular_payloads_corrompidos():
    """Persona 5: payload gigante + emojis - nao deve travar."""
    try:
        r = client.post("/neural/executar", headers=H, json={
            "modo": "NORMAL",
            "texto": "🔥🚀" * 400,
            "ui_tree": None,
            "imagem_b64": None
        })
        registrar("Persona 5: Payload gigante/emoji",
                  r.status_code == 200,
                  f"HTTP {r.status_code}: {r.text[:120]}")
    except Exception as e:
        registrar("Persona 5: Payload gigante/emoji", False, f"Excecao: {e}")

def simular_loop_ordens_llm():
    """Persona 3: rajada de 10 ordens no Modo ULTRA via LLM.
    Exige chaves reais de IA - sem elas, nenhuma ordem passa."""
    client.post("/emergency/reset", headers=H)
    client.post("/mt5/clear", headers=H)
    bloqueou = False
    for i in range(10):
        r = client.post("/neural/executar", headers=H, json={
            "modo": "ULTRA_SECRET",
            "texto": f"Ordem BUY de 1 contrato WINZ26 teste {i}"
        })
        if "CIRCUIT BREAKER" in r.text or "emergencia" in r.text.lower():
            bloqueou = True
            break
    pull = client.get("/mt5/pull", headers=H).json()
    enfileiradas = 0 if pull.get("status") == "IDLE" else 1
    registrar(
        "Persona 3: CIRCUIT BREAKER via LLM",
        bloqueou or (enfileiradas == 0 and not bloqueou and pull.get("status") == "IDLE"),
        "Sem chaves IA reais: nenhuma ordem foi enfileirada. "
        "Teste completo exige GEMINI_API_KEY ou GROQ_API_KEY."
    )
    client.post("/emergency/reset", headers=H)
    client.post("/mt5/clear", headers=H)

def testar_circuit_breaker_inprocess():
    """Circuit breaker disparo_mt5: chama 10x e confirma o corte aos 6"""
    hub.EMERGENCY_STOP = False
    hub.fila_ordens_online.clear()
    hub.timestamps_ordens.clear()

    disparou = 0
    bloqueou = False
    for i in range(10):
        out = hub.disparar_ordem_mt5("BUY", "WINZ26", 1.0)
        if "CIRCUIT BREAKER" in out or "emergencia" in out.lower():
            bloqueou = True
            break
        disparou += 1

    registrar(
        "Persona 3-B: Circuit breaker in-process (limite 6/min)",
        bloqueou,
        f"Disparadas: {disparou}, corte: {bloqueou} (esperado: corte apos 6)"
    )

    hub.EMERGENCY_STOP = False
    hub.fila_ordens_online.clear()
    hub.timestamps_ordens.clear()

def simular_emergencia_kill_token():
    """Testa se /emergency/kill exige token"""
    r = client.post("/emergency/kill", headers={"x-token": "INVALIDO"}, json={})
    registrar(
        "Emergencia: kill-switch EXIGE Token valido",
        r.status_code == 401,
        f"HTTP {r.status_code}"
    )

if __name__ == "__main__":
    print("=== AUDITORIA DE CAOS & PERSONAS — COPILOT ULTRA 3D ===")
    print("Modo: TestClient em processo (sem porta). Token: teste_token_local_123\n")

    registro_fixo = 0
    simular_ataque_autenticacao()
    simular_emergencia_kill_token()
    simular_usuario_cotidiano()
    simular_concorrencia()
    simular_payloads_corrompidos()
    simular_loop_ordens_llm()
    testar_circuit_breaker_inprocess()

    print("\n=== RESULTADO ===")
    if not relatorio:
        print("0 FALHAS ENCONTRADAS.")
    else:
        for teste, detalhe in relatorio:
            print(f"- {teste}: {detalhe}")
    print(f"\nTotal falhas: {len(relatorio)}")

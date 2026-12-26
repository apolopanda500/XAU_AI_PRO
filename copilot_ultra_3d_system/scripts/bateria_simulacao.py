#!/usr/bin/env python3
"""
Bateria de simulação/validação lógica do Copilot (regras locais e invariantes).
Não substitui testes instrumentados no Android, mas valida comportamentos-chave
esperados em módulos de decisão (modos, energia, anúncios, ociosidade, mercado).
"""
from __future__ import annotations
import json
import random
import datetime
import sys


def sma(v, n):
    return sum(v[-n:]) / n if len(v) >= n else (sum(v) / len(v) if v else 0.0)


def rsi(closes, n=14):
    if len(closes) < 2:
        return 50.0
    gains, losses = [], []
    for i in range(1, len(closes)):
        d = closes[i] - closes[i - 1]
        gains.append(max(d, 0))
        losses.append(max(-d, 0))
    if len(gains) < n:
        ag = (sum(gains) / len(gains)) if gains else 0.0
        al = (sum(losses) / len(losses)) if losses else 0.0
    else:
        ag = sum(gains[-n:]) / n
        al = sum(losses[-n:]) / n
    if al <= 1e-9:
        return 100.0 if ag > 0 else 50.0
    rs = ag / al
    return 100 - (100 / (1 + rs))


def size_pos(saldo, risco_pct, stop):
    if stop <= 0:
        return 0.0
    return max(0.0, (saldo * (risco_pct / 100.0)) / stop)


# --- Regras alinhadas ao comportamento esperado ---

def ad_eh_seguro(rotulo: str) -> bool:
    armadilhas = [
        "instalar", "install", "abrir", "open", "continuar", "continue", "claim", "free",
        "buy", "comprar", "depositar", "visitar", "visit", "jogar", "play", "google play",
        "assinar", "subscribe", "permitir", "allow"
    ]
    t = (rotulo or "").lower().strip()
    seguros = {"fechar", "close", "pular", "skip", "x", "×", "✕", "✖", "agora não", "agora nao"}
    if t in seguros:
        return True
    return not any(a in t for a in armadilhas)


def deve_pausar_por_bateria(nivel: int, carregando: bool) -> bool:
    # Pausa de proteção operacional (alinhada ao ciclo): bateria muito baixa e não carregando
    return nivel >= 0 and nivel <= 20 and not carregando


def modo_economia_auto_ativo(nivel: int, carregando: bool, eco_atual: bool) -> bool:
    # Regra simplificada do governor: ativa <=20% sem carga; desativa >=35% ou carregando
    if nivel < 0:
        return eco_atual
    if nivel <= 20 and not carregando:
        return True
    if eco_atual and (carregando or nivel >= 35):
        return False
    return eco_atual


def modo_livre_permite_acao_autonoma(modo: str) -> bool:
    return modo.lower().strip() != "livre"


def deve_passear(minutos_sem_toque: int, limite: int = 10) -> bool:
    return minutos_sem_toque >= limite


def turno_sem_limite(minutos_config: int) -> bool:
    return minutos_config <= 0


def main():
    cases = []

    # Indicadores / risco
    cases.append(("SMA básica", abs(sma([1, 2, 3, 4, 5], 5) - 3.0) < 1e-9))
    cases.append(("RSI tendência alta > 50", rsi(list(range(1, 40))) > 55))
    cases.append(("RSI tendência baixa < 50", rsi(list(range(40, 1, -1))) < 45))
    cases.append(("Size posição risco 1%", abs(size_pos(10000, 1, 100) - 1.0) < 1e-6))
    cases.append(("Size posição stop inválido", size_pos(10000, 1, 0) == 0.0))

    # Anúncios / segurança
    cases.append(("Ad fechar seguro", ad_eh_seguro("Fechar")))
    cases.append(("Ad x seguro", ad_eh_seguro("x")))
    cases.append(("Ad instalar bloqueado", not ad_eh_seguro("Instalar agora")))
    cases.append(("Ad continue bloqueado", not ad_eh_seguro("Continue")))
    cases.append(("Ad abrir bloqueado", not ad_eh_seguro("Abrir app")))

    # Modos / energia / turno
    cases.append(("Modo livre bloqueia ação autônoma", not modo_livre_permite_acao_autonoma("livre")))
    cases.append(("Modo tarefas permite contexto autônomo", modo_livre_permite_acao_autonoma("tarefas")))
    cases.append(("Pausa por bateria 15% sem carga", deve_pausar_por_bateria(15, False)))
    cases.append(("Sem pausa por bateria carregando", not deve_pausar_por_bateria(15, True)))
    cases.append(("Eco auto ativa em 20% sem carga", modo_economia_auto_ativo(20, False, False)))
    cases.append(("Eco auto desativa em 35%", not modo_economia_auto_ativo(35, False, True)))
    cases.append(("Turno sem limite quando 0", turno_sem_limite(0)))
    cases.append(("Turno com limite quando >0", not turno_sem_limite(60)))

    # Ociosidade
    cases.append(("Idle 9min não passeia", not deve_passear(9)))
    cases.append(("Idle 10min passeia", deve_passear(10)))

    # Simulações
    random.seed(7)
    ok = 0
    for _ in range(120):
        p = 100.0
        closes = [p]
        for _ in range(60):
            p = max(1.0, p + random.uniform(-2.0, 2.2))
            closes.append(p)
        r = rsi(closes)
        s = sma(closes, 20)
        if 0 <= r <= 100 and s > 0:
            ok += 1
    cases.append(("Simulação mercado 120/120", ok == 120))

    random.seed(11)
    acertos = 0
    rotulos = ["Fechar", "Close", "Instalar", "Continue", "x", "Buy", "Pular", "Skip", "Open", "Visitar", "Google Play", "Assinar"]
    for _ in range(300):
        rot = random.choice(rotulos)
        esperado = rot.lower().strip() in {"fechar", "close", "pular", "skip", "x"}
        if ad_eh_seguro(rot) == esperado:
            acertos += 1
    cases.append(("Simulação anúncios 300/300", acertos == 300))

    random.seed(3)
    ok2 = 0
    for _ in range(100):
        mins = random.randint(0, 30)
        if deve_passear(mins) == (mins >= 10):
            ok2 += 1
    cases.append(("Simulação ociosidade 100/100", ok2 == 100))

    passed = sum(1 for _, v in cases if v)
    total = len(cases)
    report = {
        "timestamp": datetime.datetime.utcnow().isoformat() + "Z",
        "total": total,
        "passed": passed,
        "failed": total - passed,
        "cases": [{"name": n, "ok": bool(v)} for n, v in cases],
    }
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if passed == total else 1


if __name__ == "__main__":
    sys.exit(main())

"""
============================================================================
PROJETO: Copilot Ultra 3D System (Quantum-Classical Hybrid Engine)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
============================================================================
"""
import math

try:
    import pennylane as qml
    from pennylane import numpy as pnp
    _PENNYLANE_AVAILABLE = True
except ImportError:
    qml = None
    pnp = None
    _PENNYLANE_AVAILABLE = False

if _PENNYLANE_AVAILABLE:
    dev = qml.device("default.qubit", wires=4)

    @qml.qnode(dev)
    def circuito_decisao_quantica(pesos_entrada):
        """Circuito Variacional Quantico (VQC) de 4 qubits emaranhados."""
        # Codificacao de sinais nos angulos de RY
        for i in range(4):
            qml.RY(pesos_entrada[i], wires=i)

        # Emaranhamento circular
        qml.CNOT(wires=[0, 1])
        qml.CNOT(wires=[1, 2])
        qml.CNOT(wires=[2, 3])
        qml.CNOT(wires=[3, 0])

        # Segunda camada de rotacao interferometria
        for i in range(4):
            qml.RZ(pesos_entrada[i] * 0.5, wires=i)

        return [qml.expval(qml.PauliZ(i)) for i in range(4)]

    def executar_inferencia_quantica(
        tendencia: float,
        volatilidade: float,
        fluxo: float,
        sentimento: float
    ) -> dict:
        """Inferencia quantica real em 4 qubits emaranhados."""
        angulos = pnp.array([
            (max(-1.0, min(1.0, tendencia)) + 1.0) * (math.pi / 2.0),
            (max(-1.0, min(1.0, volatilidade)) + 1.0) * (math.pi / 2.0),
            (max(-1.0, min(1.0, fluxo)) + 1.0) * (math.pi / 2.0),
            (max(-1.0, min(1.0, sentimento)) + 1.0) * (math.pi / 2.0),
        ], requires_grad=False)

        medidos = circuito_decisao_quantica(angulos)
        score_colapso = float(sum(medidos) / 4.0)
        confianca_pct = round(abs(score_colapso) * 100.0, 2)

        if score_colapso > 0.35:
            direcao = "COMPRA_FORTE"
        elif score_colapso < -0.35:
            direcao = "VENDA_FORTE"
        else:
            direcao = "NEUTRO_AGUARDAR"

        return {
            "motor": "PennyLane_4Qubit_Entangled_VQC",
            "qubits_medidos": [round(float(x), 4) for x in medidos],
            "score_colapso": round(score_colapso, 4),
            "confianca_percentual": confianca_pct,
            "decisao_quantica": direcao,
        }

else:
    def executar_inferencia_quantica(
        tendencia: float,
        volatilidade: float,
        fluxo: float,
        sentimento: float
    ) -> dict:
        """Fallback classico quando PennyLane nao esta instalado."""
        score = (tendencia * 0.3 + volatilidade * 0.2 + fluxo * 0.3 + sentimento * 0.2)
        import math as _m
        score = max(-1.0, min(1.0, score))
        confianca = round(abs(score) * 100.0, 2)

        if score > 0.35:
            direcao = "COMPRA_FORTE"
        elif score < -0.35:
            direcao = "VENDA_FORTE"
        else:
            direcao = "NEUTRO_AGUARDAR"

        return {
            "motor": "FALLBACK_CLASSIC (instale pennylane)",
            "qubits_medidos": [score] * 4,
            "score_colapso": round(score, 4),
            "confianca_percentual": confianca,
            "decisao_quantica": direcao,
        }

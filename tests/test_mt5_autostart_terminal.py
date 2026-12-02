"""AUTO-START DO TERMINAL MT5 (medido 22/10/2026)

O gateway recusava conectar quando o `terminal64.exe` nao estava aberto, e o
app ficava `offline` ate o dono abrir o terminal na mao. O dono pediu que o
app abrisse o terminal que ele ja configurou.

O que este teste trava:

1. terminal aberto -> nao abre uma segunda janela;
2. terminal fechado e caminho confirmado -> abre UMA vez (Popen) e ANEXA
   com `initialize()` SEM `path=`: passar o caminho faz o pacote abrir
   uma SEGUNDA janela e derrubar a que esta a correr;
3. terminal fechado e caminho ausente -> RECUSA, sem `Popen` e sem
   `initialize` (nada de caminho presumido);
4. `XAU_MT5_AUTOSTART=0` -> nao abre nada;
5. a trava de 45 s impede uma janela por requisicao.

Prova negativa: os casos 2 e 3 rodam o mesmo `_ensure_mt5`; o que muda e a
existencia do caminho. Se o codigo presumisse um caminho padrao, o caso 3
passaria a abrir terminal e o teste reprovaria.
"""
from __future__ import annotations

import importlib
import subprocess
import sys

import pytest

# Autostart do terminal e fluxo de `subprocess`/caminho do `terminal64.exe`
# são API do Windows. No gateway o autostart fica DESLIGADO quando
# `os.name != "nt"` (por design: `if os.name == "nt"`), então no CI Linux essas
# condições pedem comportamento Windows e reproduzem sem valor — mesmo motivo
# dos skips "DPAPI é API do Windows" deste arquivo.
pytestmark = pytest.mark.skipif(
    __import__("os").name != "nt",
    reason="autostart do terminal e API do Windows",
)

_gateway = importlib.import_module("backend.mt5_gateway")


class Conta:
    def __init__(self, login: int = 113568614, server: str = "MetaQuotes-Demo") -> None:
        self.login = login
        self.server = server


class FakeMT5:
    def __init__(self, ok: bool = True, conta: Conta | None = None) -> None:
        self.ok = ok
        self.conta = conta
        self.initialize_calls: list[dict] = []
        self.shutdown_calls = 0

    def initialize(self, **kwargs):
        self.initialize_calls.append(dict(kwargs))
        if not self.ok:
            return False
        if "login" in kwargs and self.conta is None:
            self.conta = Conta(kwargs["login"], kwargs.get("server", ""))
        return True

    def account_info(self):
        return self.conta

    def shutdown(self):
        self.shutdown_calls += 1

    def terminal_info(self):
        return None


@pytest.fixture(autouse=True)
def _sem_efeito_colateral(monkeypatch):
    monkeypatch.setattr(_gateway, "_TERMINAL_LAST_START", 0.0)
    monkeypatch.setattr(_gateway, "_TERMINAL_START_TIMEOUT", 0.01)
    # Espera de prontidao curta e sem rede: quem mede a escuta e' o duble.
    monkeypatch.setattr(_gateway, "_TERMINAL_IPC_TIMEOUT", 0.01)
    monkeypatch.setattr(_gateway, "_TERMINAL_IPC_SETTLE", 0.01)
    monkeypatch.setattr(_gateway, "_terminal_escuta", lambda *_a, **_k: False)
    monkeypatch.delenv("XAU_TERMINAL_IPC_PORT", raising=False)
    monkeypatch.delenv("XAU_TERMINAL_IPC_TIMEOUT", raising=False)
    monkeypatch.setattr(_gateway.intent_log, "reconcile", lambda _m: {})
    monkeypatch.setattr(_gateway.watchdog, "record", lambda *_a, **_k: None)
    monkeypatch.setattr(_gateway.watchdog, "snapshot_metrics", lambda *_a, **_k: {})
    monkeypatch.delenv("XAU_MT5_AUTOSTART", raising=False)
    monkeypatch.delenv("XAU_MT5_TERMINAL", raising=False)


class TestTerminalJaAberto:
    def test_nao_abre_outra_janela(self, monkeypatch):
        fake = FakeMT5()
        popen: list[list[str]] = []
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: True)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", lambda *a, **k: popen.append(a[0]))

        assert _gateway._ensure_mt5() is True
        assert popen == []
        assert fake.initialize_calls == [{}]


class TestTerminalFechado:
    def test_abre_uma_vez_e_conecta(self, monkeypatch):
        fake = FakeMT5()
        vivo = {"valor": False}
        popen: list[list[str]] = []
        caminho = r"C:\Program Files\MetaTrader 5\terminal64.exe"

        def abrir(argv, **_kwargs):
            popen.append(argv)
            vivo["valor"] = True

        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: vivo["valor"])
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: caminho)
        monkeypatch.setattr(_gateway.subprocess, "Popen", abrir)

        assert _gateway._ensure_mt5() is True
        assert popen == [[caminho]]
        assert fake.initialize_calls == [{}]

    def test_sem_caminho_recusa_sem_presumir(self, monkeypatch):
        fake = FakeMT5()
        popen: list[list[str]] = []
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: False)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: None)
        monkeypatch.setattr(_gateway.subprocess, "Popen", lambda *a, **k: popen.append(a[0]))

        assert _gateway._ensure_mt5() is False
        assert popen == []
        assert fake.initialize_calls == []


class TestDesligado:
    def test_autostart_desligado_nao_abre(self, monkeypatch):
        fake = FakeMT5()
        popen: list[list[str]] = []
        monkeypatch.setenv("XAU_MT5_AUTOSTART", "0")
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: False)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", lambda *a, **k: popen.append(a[0]))

        assert _gateway._ensure_mt5() is False
        assert popen == []
        assert fake.initialize_calls == []


class TestTravaDeIntervalo:
    def test_duas_chamadas_seguidas_abrem_uma_janela(self, monkeypatch):
        popen: list[list[str]] = []
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: False)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", lambda *a, **k: popen.append(a[0]))

        assert _gateway._start_terminal() is False
        assert _gateway._start_terminal() is False
        assert len(popen) == 1


class TestCaminhoConfigurado:
    def test_env_so_vale_se_o_arquivo_existe(self, monkeypatch, tmp_path):
        alvo = tmp_path / "terminal64.exe"
        monkeypatch.setenv("XAU_MT5_TERMINAL", str(alvo))
        assert _gateway._terminal_path() is None

        alvo.write_bytes(b"")
        assert _gateway._terminal_path() == str(alvo)

    def test_padrao_ligado_e_desligado_por_env(self, monkeypatch):
        assert _gateway._terminal_autostart_enabled() is True
        monkeypatch.setenv("XAU_MT5_AUTOSTART", "nao")
        assert _gateway._terminal_autostart_enabled() is False


class TestLoginAutomatico:
    def test_credencial_do_ambiente_faz_login(self, monkeypatch, capsys):
        fake = FakeMT5(conta=None)
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: True)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setenv("XAU_MT5_LOGIN", "123456")
        monkeypatch.setenv("XAU_MT5_PASSWORD", "segredo-de-teste")
        monkeypatch.setenv("XAU_MT5_SERVER", "Broker-Demo")

        assert _gateway._ensure_mt5() is True
        assert fake.initialize_calls == [
            {},
            {
                "login": 123456,
                "password": "segredo-de-teste",
                "server": "Broker-Demo",
            },
        ]
        assert fake.shutdown_calls == 1
        assert "segredo-de-teste" not in capsys.readouterr().out

    def test_sessao_certa_nao_reloga(self, monkeypatch):
        fake = FakeMT5(conta=Conta(123456, "Broker-Demo"))
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: True)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setenv("XAU_MT5_LOGIN", "123456")
        monkeypatch.setenv("XAU_MT5_PASSWORD", "segredo")
        monkeypatch.setenv("XAU_MT5_SERVER", "Broker-Demo")

        assert _gateway._ensure_mt5() is True
        assert fake.initialize_calls == [{}]
        assert fake.shutdown_calls == 0

    def test_credencial_incompleta_nao_reloga(self, monkeypatch):
        fake = FakeMT5(conta=Conta(999, "Outro-Server"))
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: True)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setenv("XAU_MT5_LOGIN", "123456")
        monkeypatch.delenv("XAU_MT5_PASSWORD", raising=False)
        monkeypatch.setenv("XAU_MT5_SERVER", "Broker-Demo")

        assert _gateway._ensure_mt5() is True
        assert fake.initialize_calls == [{}]
        assert fake.shutdown_calls == 0

    def test_status_nunca_devolve_senha(self, monkeypatch):
        monkeypatch.setenv("XAU_MT5_LOGIN", "123456")
        monkeypatch.setenv("XAU_MT5_PASSWORD", "segredo")
        monkeypatch.setenv("XAU_MT5_SERVER", "Broker-Demo")
        status = _gateway._auto_login_status()
        assert status["configured"] is True
        assert status["login"] == 123456
        assert "password" not in status


@pytest.mark.skipif(sys.platform != "win32", reason="DPAPI e API do Windows")
class TestArquivoDpapi:
    def test_grava_cifrado_e_le_de_volta(self, tmp_path, monkeypatch):
        monkeypatch.setenv("APPDATA", str(tmp_path))
        status = _gateway._save_auto_login(
            {"login": "123456", "password": "segredo-de-teste", "server": "Broker-Demo"}
        )
        assert status["configured"] is True
        assert status["source"] == "file"
        bruto = _gateway._auto_login_file().read_text(encoding="utf-8")
        assert "segredo-de-teste" not in bruto
        assert _gateway._auto_login_credentials() == {
            "login": 123456,
            "password": "segredo-de-teste",
            "server": "Broker-Demo",
        }

    def test_clear_remove_o_arquivo(self, tmp_path, monkeypatch):
        monkeypatch.setenv("APPDATA", str(tmp_path))
        _gateway._save_auto_login(
            {"login": "1", "password": "x", "server": "S"}
        )
        status = _gateway._save_auto_login({"clear": True})
        assert status["configured"] is False
        assert not _gateway._auto_login_file().exists()

class Saida:
    """Saida de `subprocess.run` para os testes de medicao do terminal.

    O gateway le apenas `returncode` e `stdout`; um duble com esses dois campos
    exercita a REGRA sem depender do `CompletedProcess` real nem do idioma do
    Windows. `stdout` vazio e `returncode != 0` sao "nao medido", nunca
    "fechado".
    """

    def __init__(self, returncode: int, stdout: str):
        self.returncode = returncode
        self.stdout = stdout


class TestMedicaoTriEstado:
    """`_terminal_running()` nao pode confundir "nao consegui medir" com "fechado".

    Medido em 01/12/2026: prazo estourado no `tasklist` devolvia `False` e o
    `_start_terminal()` abria uma segunda janela, o que reiniciava o terminal em
    curso (13 experts recarregados, forward zerado). A prova negativa esta em
    `test_medicao_falha_nao_abre_terminal`.
    """

    def test_prazo_estourado_e_nao_medido(self, monkeypatch):
        def estoura(*_a, **_k):
            raise subprocess.TimeoutExpired(cmd="tasklist", timeout=5)

        monkeypatch.setattr(_gateway.subprocess, "run", estoura)
        assert _gateway._terminal_running() is None

    def test_falha_do_sistema_e_nao_medido(self, monkeypatch):
        def falha(*_a, **_k):
            raise OSError("tasklist ausente")

        monkeypatch.setattr(_gateway.subprocess, "run", falha)
        assert _gateway._terminal_running() is None

    def test_linha_csv_do_terminal_e_vivo(self, monkeypatch):
        saida = '"terminal64.exe","8160","Console","1","312.456 K"\r\n'
        monkeypatch.setattr(
            _gateway.subprocess,
            "run",
            lambda *_a, **_k: Saida(returncode=0, stdout=saida),
        )
        assert _gateway._terminal_running() is True

    def test_linha_info_sem_tarefa_e_fechado(self, monkeypatch):
        # A linha INFO e traduzida pelo Windows; o que se mede e nao haver linha
        # CSV, nunca o texto.
        saida = "INFO: Nenhuma tarefa em execucao corresponde aos criterios.\r\n"
        monkeypatch.setattr(
            _gateway.subprocess,
            "run",
            lambda *_a, **_k: Saida(returncode=0, stdout=saida),
        )
        assert _gateway._terminal_running() is False

    def test_saida_vazia_e_nao_medido(self, monkeypatch):
        monkeypatch.setattr(
            _gateway.subprocess,
            "run",
            lambda *_a, **_k: Saida(returncode=0, stdout=""),
        )
        assert _gateway._terminal_running() is None

    def test_codigo_de_erro_nao_e_fechado(self, monkeypatch):
        monkeypatch.setattr(
            _gateway.subprocess,
            "run",
            lambda *_a, **_k: Saida(returncode=1, stdout="ERRO: acesso negado\r\n"),
        )
        assert _gateway._terminal_running() is None

    def test_medicao_falha_nao_abre_terminal(self, monkeypatch):
        """PROVA NEGATIVA: com a medicao em duvida, nenhuma janela pode abrir."""
        fake = FakeMT5()
        popen: list[list[str]] = []
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: None)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", lambda *a, **k: popen.append(a[0]))

        assert _gateway._start_terminal() is False
        assert _gateway._ensure_mt5() is False
        assert popen == []
        assert fake.initialize_calls == []
class TestNuncaPedeJanelaNova:
    """`initialize()` nunca leva `path=`: quem abre janela e o `_start_terminal`.

    MEDIDO 01/12/2026 no `Logs\\20261201.log`: com o terminal a correr, cada
    `initialize(path=...)` abria uma SEGUNDA janela; o log registava
    'terminal process already started' 0,5 s depois do 'started' e a instancia
    em curso era derrubada ('stopped with 0' + 'shutdown with 0'). O log do
    gateway nao tem '[gateway] terminal MT5 iniciado', o que prova que o Popen
    do `_start_terminal()` nunca correu.

    Prova negativa: os dois testes reprovam se QUALQUER chamada levar `path` —
    e o caso `test_terminal_fechado...` reprova tambem se o Popen acontecer
    mais de uma vez.
    """

    def test_terminal_a_correr_nao_recebe_caminho(self, monkeypatch):
        fake = FakeMT5()
        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: True)
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")

        assert _gateway._ensure_mt5() is True
        assert fake.initialize_calls == [{}]
        assert all("path" not in chamada for chamada in fake.initialize_calls)

    def test_terminal_fechado_abre_uma_janela_e_anexa_sem_caminho(self, monkeypatch):
        fake = FakeMT5()
        vivo = {"valor": False}
        popen: list[list[str]] = []

        def abrir(argv, **_kwargs):
            popen.append(argv)
            vivo["valor"] = True

        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: vivo["valor"])
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\MT5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", abrir)

        assert _gateway._ensure_mt5() is True
        assert len(popen) == 1
        assert fake.initialize_calls == [{}]
        assert all("path" not in chamada for chamada in fake.initialize_calls)

_fastapi = importlib.import_module("backend.fastapi_gateway")


class TestVigiaDoTerminal:
    """Prova que o vigia reanima o terminal e que NAO lanca em duvida.

    MEDIDO 02/12/2026: sem vigia, o terminal ficou morto 3 minutos porque so
    um pedido do EA chamava _ensure_mt5 -- e o EA morre com o terminal.
    """

    def test_medicao_indisponivel_nao_lanca(self):
        chamou = []
        resultado = _fastapi._vigia_passo(
            lambda: None, lambda: chamou.append(1) or True
        )
        assert resultado == "indisponivel"
        assert chamou == []

    def test_terminal_vivo_nao_lanca(self):
        chamou = []
        resultado = _fastapi._vigia_passo(
            lambda: True, lambda: chamou.append(1) or True
        )
        assert resultado == "vivo"
        assert chamou == []

    def test_terminal_fechado_reanima_pelo_caminho_unico(self):
        chamou = []
        resultado = _fastapi._vigia_passo(
            lambda: False, lambda: chamou.append(1) or True
        )
        assert resultado == "reanimado"
        assert chamou == [1]

    def test_reanimacao_que_falha_e_reportada(self):
        assert _fastapi._vigia_passo(lambda: False, lambda: False) == "falhou"


class TestProntidaoDoTerminal:
    """Processo de pe nao e terminal pronto: a espera evita abrir outro.

    MEDIDO 02/12/2026 no `Logs\\20261202.log`: mesmo com `_ensure_mt5` a nao
    mandar `path=`, o trio continuava a repetir a cada ~4 min

        MetaTrader 5 x64 build 6363 started for MetaQuotes Ltd.
        terminal process already started
        shutdown with 0

    porque `_start_terminal()` devolve True no instante do `Popen` (o `tasklist`
    ja lista `terminal64.exe`) e o `initialize()` seguinte corria antes de o
    terminal se registar — o pacote, sem encontrar instancia, lancava outra.

    Prova negativa: `test_sonda_muda_ainda_anexa` reprova se a espera virar
    recusa. Recusar um terminal que existe seria pior que o trio; e
    `test_espera_consulta_a_escuta` reprova se a espera for retirada do caminho.
    """

    def test_espera_consulta_a_escuta(self, monkeypatch):
        fake = FakeMT5()
        vivo = {"valor": False}
        consultas: list[int] = []

        def abrir(_argv, **_kwargs):
            vivo["valor"] = True

        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: vivo["valor"])
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\Program Files\MetaTrader 5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", abrir)
        monkeypatch.setattr(_gateway, "_porta_prontidao_terminal", lambda: 65000)
        monkeypatch.setattr(
            _gateway, "_terminal_escuta", lambda *_a, **_k: consultas.append(1) or True
        )

        assert _gateway._ensure_mt5() is True
        assert consultas, "a prontidao nao foi medida antes do initialize"
        assert fake.initialize_calls == [{}]

    def test_sonda_muda_ainda_anexa(self, monkeypatch, capsys):
        fake = FakeMT5()
        vivo = {"valor": False}

        def abrir(_argv, **_kwargs):
            vivo["valor"] = True

        monkeypatch.setattr(_gateway, "_mt5", lambda: fake)
        monkeypatch.setattr(_gateway, "_terminal_running", lambda: vivo["valor"])
        monkeypatch.setattr(_gateway, "_terminal_path", lambda: r"C:\Program Files\MetaTrader 5\terminal64.exe")
        monkeypatch.setattr(_gateway.subprocess, "Popen", abrir)
        monkeypatch.setattr(_gateway, "_porta_prontidao_terminal", lambda: 65000)
        monkeypatch.setattr(_gateway, "_terminal_escuta", lambda *_a, **_k: False)

        assert _gateway._ensure_mt5() is True
        assert fake.initialize_calls == [{}]
        assert "sigo para initialize" in capsys.readouterr().out

    def test_porta_do_proprio_gateway_nao_e_sonda(self, monkeypatch):
        """A sonda nunca pode medir o proprio gateway: diria "pronto" com o MT5 morto."""
        monkeypatch.delenv("XAU_TERMINAL_IPC_PORT", raising=False)
        monkeypatch.setattr(_gateway, "_TERMINAL_IPC_PORT", 9027)
        monkeypatch.setattr(_gateway, "PORT", 9027)

        assert _gateway._porta_prontidao_terminal() is None

        monkeypatch.setattr(_gateway, "PORT", 9028)
        assert _gateway._porta_prontidao_terminal() == 9027


"""
Servidor MCP do adaptador MT5 (stdio) — para Copilots/agentes MCP.

Arranque:  python -m mt5_adapter.mcp_server
Config MCP (ex.: .mcp.json / settings do Copilot):
  {
    "mcpServers": {
      "mt5-adapter": {
        "command": "C:\\\\Users\\\\Micro\\\\mascote-copilot\\\\.venv\\\\Scripts\\\\python.exe",
        "args": ["-m", "mt5_adapter.mcp_server"],
        "cwd": "C:\\\\Users\\\\Micro\\\\mascote-copilot",
        "env": { "MT5_ADAPTER_ARM": "0" }
      }
    }
  }
"""
from datetime import datetime, timedelta

from mcp.server.mcpserver import MCPServer as FastMCP

try:  # execucao como modulo: python -m mt5_adapter.mcp_server
    from . import auto_operator, learning_loop, mt5_core
except ImportError:  # execucao direta (qualquer cwd): python mt5_adapter/mcp_server.py
    import pathlib
    import sys

    sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
    from mt5_adapter import mt5_core

mcp = FastMCP("mt5-adapter", description="Adaptador local para operar o MT5 por Copilots externos.")


@mcp.tool()
def mt5_health() -> dict:
    """Estado do adaptador: armed, kill-switch, cap de lote."""
    return {"armed": mt5_core.ARMED, "stop_switch": mt5_core.STOP_FILE.exists(),
            "max_lot": mt5_core.MAX_LOT}

@mcp.tool()
def mt5_account() -> dict | None:
    """Conta MT5 ligada (saldo, equity, margem, moeda, alavancagem)."""
    return mt5_core.account()

@mcp.tool()
def mt5_positions() -> list[dict]:
    """Posições abertas."""
    return mt5_core.positions()

@mcp.tool()
def mt5_orders() -> list[dict]:
    """Ordens pendentes."""
    return mt5_core.orders()

@mcp.tool()
def mt5_deals(days: int = 7) -> list[dict]:
    """Histórico de negócios dos últimos N dias (máx 90)."""
    now = datetime.now()
    return mt5_core.history_deals(now - timedelta(days=max(1, min(days, 90))), now)

@mcp.tool()
def mt5_symbol(symbol: str) -> dict:
    """Info do símbolo (digits, volume mín/máx/passo, sessões)."""
    return mt5_core.symbol_info(symbol)

@mcp.tool()
def mt5_tick(symbol: str) -> dict:
    """Tick atual (bid/ask/time/volume)."""
    return mt5_core.tick(symbol)

@mcp.tool()
def mt5_bars(symbol: str, timeframe: str = "H1", count: int = 100) -> list[dict]:
    """Barras OHLCV. timeframe: M1,M5,M15,M30,H1,H4,D1,W1."""
    return mt5_core.bars(symbol, timeframe, count)

@mcp.tool()
def mt5_order(symbol: str, side: str, volume: float, sl: float | None = None,
              tp: float | None = None, comment: str = "copilot-adapter",
              armed: bool = False) -> dict:
    """Envia ordem a mercado BUY ou SELL.
    Sem armed=true (ou MT5_ADAPTER_ARM=1) devolve dry_run SEM executar."""
    return mt5_core.order_send(symbol, side, volume, sl, tp, comment, armed=armed)

@mcp.tool()
def mt5_close_position(ticket: int, comment: str = "copilot-adapter close",
                       armed: bool = False) -> dict:
    """Fecha uma posição pelo ticket. dry_run a menos que armed=true."""
    return mt5_core.position_close(ticket, comment, armed=armed)

@mcp.tool()
def mt5_delete_order(ticket: int, armed: bool = False) -> dict:
    """Apaga ordem pendente pelo ticket. dry_run a menos que armed=true."""
    return mt5_core.order_delete(ticket, armed=armed)

@mcp.tool()
def mt5_compile(source: str) -> dict:
    """Compila um .mq5/.mqh com o MetaEditor (0 errors esperado). Devolve ex5_exists e log."""
    return mt5_core.compile_mq5(source)

@mcp.tool()
def mt5_deploy(ex5: str, dest_relative: str = "") -> dict:
    """Copia um .ex5 para a pasta Experts do terminal (subpasta opcional, ex.: 'XAU_AI_PRO')."""
    return mt5_core.deploy_ex5(ex5, dest_relative)


if __name__ == "__main__":
    mcp.run()


@mcp.tool()
def mt5_idle_status() -> dict:
    """Ociosidade da tela do celular (o mascote escreve o sinal; o piloto so age quando parar)."""
    return auto_operator.ler_estado_idle()


@mcp.tool()
def mt5_autopilot_status() -> dict:
    """Estado do piloto automatico (ligado, armado, ocioso, limites)."""
    return auto_operator.OPERADOR.status()


@mcp.tool()
def mt5_autopilot_start() -> dict:
    """Liga o piloto automatico (ele so age quando a tela ficar 10 min sem toque)."""
    return auto_operator.OPERADOR.start()


@mcp.tool()
def mt5_autopilot_stop() -> dict:
    """Desliga o piloto automatico."""
    return auto_operator.OPERADOR.stop()


@mcp.tool()
def mt5_autopilot_tick() -> dict:
    """Forca um ciclo de decisao do piloto agora."""
    return auto_operator.OPERADOR.run_once()


@mcp.tool()
def mt5_learning_status() -> dict:
    """Memoria artificial do copilot: ciclos, setups aprendidos, ajustes da IA."""
    return learning_loop.status()


@mcp.tool()
def mt5_learning_cycle() -> dict:
    """Corre um ciclo de melhoria: ler, aprender, gravar, IA, corrigir."""
    return learning_loop.ciclo()


@mcp.tool()
def mt5_modify_position(ticket: int, sl: float | None = None, tp: float | None = None,
                        armed: bool = False) -> dict:
    """Move SL/TP de uma posicao (proteger lucro, ajustar alvo)."""
    try:
        return mt5_core.position_modify(int(ticket), sl=sl, tp=tp, armed=armed)
    except mt5_core.AdapterError as e:
        return {"erro": str(e)}

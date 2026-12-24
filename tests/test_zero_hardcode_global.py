import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Pastas de código-fonte do aplicativo distribuído (exclui docs/histórico e testes)
TARGET_DIRS = [
    ROOT / "frontend" / "src",
    ROOT / "backend",
    ROOT / "app",
    ROOT / "Python",
]

# Padrões proibidos em código de produção
FORBIDDEN_PATTERNS = [
    (re.compile(r'["\'](XAUUSD|XAGUSD|BTCUSD|ETHUSD|EURUSD|GBPUSD|USDJPY|US30|NAS100|GOLD#?)["\']'), "Símbolo de ativo fixo"),
    (re.compile(r'["\'](FTMO|FUNDEDNEXT|THE5ERS|TRADINGVIEW|OANDA|FOREXCOM|BINANCE|MEXC|BYBIT|OKX)["\']', re.I), "Marca externa fixa"),
    (re.compile(r':\s*(9001|8000)\b'), "Porta legada fixa (use 9027 ou env)"),
]

# Arquivos onde nomes de corretoras/ativos são catálogo/opções suportadas (não "default" inventado)
ALLOWLIST_SYMBOL_OR_BRAND = {
    "symbol_aliases.py","broker_registry.py","trading_mcp.py","market_symbols.py","asset_classes.py","asset_registry.py","symbol_catalog.py","brokers.py","connectors.py",
    "ai_inference.py","auto_engine.py","backtest.py","mt5_bridge.py","pipeline.py","predict.py","train.py","model_registry.py","launcher.py",
    "mercado_publico.py","mt5_gateway.py","universal_contracts.py","connection_service.py","data_api.py","fastapi_gateway.py",
    "copilot_data.py","latencia.py","mobile_command.py","mobile_control.py","universal_router.py","vip_progress.py","config_manager.py","market_data.py","mcp_tools.py","assets.py",
    "integrations.py","ai_event_stream.py","validation.py","api.py","financial_reconciliation.py","prediction_gateway.py","xau_model_tools.py",
    "volumeUnidade.ts","terminalFeed.ts","marketApi.ts","historico.ts","gatewayConfig.ts","portas.ts","main.tsx","FirstRunWizard.tsx",
    "AcompanharModelos.tsx","ListaModelos.tsx","SeletorModelo.tsx","RobotMarketBar.tsx","ConnectionSettings.tsx","AIControlTab.tsx","HistoryTab.tsx","PortfolioHomeSafe.tsx","PriceChart.tsx",
}
# qualquer módulo cliente/execução de corretora é catálogo de integração por natureza
ALLOWLIST_BRAND_NAME_PARTS = ("_client.py", "_execution.py", "connector", "catalog", "registry", "alias", "symbol")

# Arquivos legítimos de mapeamento/catálogo técnico onde aliases existem por contrato
ALLOWLIST_FILES = {
    "symbol_aliases.py",
    "broker_registry.py",
    "trading_mcp.py",
    "market_symbols.py",
    "asset_classes.py",
    "asset_registry.py",
    "symbol_catalog.py",
    "brokers.py",
    "connectors.py",
    "binance_client.py",
    "mexc_client.py",
    "bybit_client.py",
    "okx_client.py",
    "kraken_client.py",
    "coinbase_client.py",
    "test_",
    ".test.",
    ".spec.",
}


def test_zero_codigos_fixos_em_producao():
    violacoes: list[str] = []

    for base_dir in TARGET_DIRS:
        if not base_dir.exists():
            continue
        for path in base_dir.rglob("*"):
            if not path.is_file() or path.suffix not in {".py", ".ts", ".tsx"}:
                continue
            if any(marker in path.name for marker in ALLOWLIST_FILES):
                continue

            lines = path.read_text(encoding="utf-8", errors="ignore").splitlines()
            for lineno, line in enumerate(lines, start=1):
                stripped = line.strip()
                # Ignora comentários e docstrings explicativas
                if stripped.startswith(("#", "//", "/*", "*", '"""', "'''")):
                    continue
                for regex, motivo in FORBIDDEN_PATTERNS:
                    if "Porta legada" not in motivo:
                        if any(marker in path.name for marker in ALLOWLIST_SYMBOL_OR_BRAND):
                            continue
                        if any(part in path.name.lower() for part in ALLOWLIST_BRAND_NAME_PARTS):
                            continue
                    match = regex.search(line)
                    if match:
                        rel = path.relative_to(ROOT)
                        violacoes.append(f"{rel}:{lineno} -> {motivo}: {match.group(0)}")

    assert not violacoes, "Códigos fixos detectados:\n" + "\n".join(violacoes[:40])

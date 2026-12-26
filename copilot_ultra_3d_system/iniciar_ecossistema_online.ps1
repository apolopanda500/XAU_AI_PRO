# ============================================================================
# PROJETO: Copilot Ultra 3D System - Ecossistema 100% Online e Vivo
# Inicia o Hub Finero (FastAPI) localmente, testa a ponte com o celular
# R9XY1016R6V e abre o painel ao vivo. O APK ja aponta para o Render por
# padrao (DynamicEndpointManager); use um endpoint local apenas para testes
# (mude o endpoint na tela de Ajustes do app, se quiser).
# ============================================================================

Write-Host "=== INICIANDO ECOSSISTEMA COPILOT ULTRA 3D (100% ONLINE E VIVO) ===" -ForegroundColor Cyan

# 1. Inicia o Hub FastAPI (FastAPI + uvicorn) numa janela nova
Write-Host "[1/4] Subindo Hub FastAPI (porta 8765)..." -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd nuvem_mcp_hub; .\.venv\Scripts\python.exe -m uvicorn cloud_copilot_hub:app --host 0.0.0.0 --port 8765"
Start-Sleep -Seconds 3

# 2. Túnel USB reverso com o dispositivo Android R9XY1016R6V
Write-Host "[2/4] Conectando ponte USB com dispositivo R9XY1016R6V..." -ForegroundColor Yellow
adb -s R9XY1016R6V reverse tcp:8765 tcp:8765

# 3. Inicia o aplicativo Copilot Ultra 3D no celular
Write-Host "[3/4] Abrindo Copilot Ultra 3D no aparelho..." -ForegroundColor Yellow
adb -s R9XY1016R6V shell monkey -p com.seuprojeto.copilot -c android.intent.category.LAUNCHER 1

# 4. Abre o Painel de Telemetria ao Vivo no navegador
Write-Host "[4/4] Abrindo Painel Web ao Vivo (http://127.0.0.1:8765)..." -ForegroundColor Green
Start-Process "http://127.0.0.1:8765"

Write-Host "=== TUDO PRONTO E SINCRONIZADO EM TEMPO REAL! ===" -ForegroundColor Cyan
Write-Host ""
Write-Host "Para testar o envio de um comando ao mascote:" -ForegroundColor Cyan
Write-Host "  curl -X POST http://127.0.0.1:8765/comando -H \"Content-Type: application/json\" -d \"{`\"comando`\":`\"FALAR`\",`\"payload`\":`\"Sistema 100% online!`\"}\"" -ForegroundColor White
Write-Host "O mascote recebera o comando no proximo heartbeat (ate 10s)." -ForegroundColor Yellow

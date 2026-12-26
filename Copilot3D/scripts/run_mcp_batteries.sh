#!/bin/bash
DEVICE="R9XY1016R6V"
PKG="com.seuprojeto.copilot"
MODO=${1:-"ALL"}

mkdir -p ./evidencias_mcp

capturar_estado() {
  local NOME=$1
  adb -s $DEVICE shell screencap -p /sdcard/${NOME}.png
  adb -s $DEVICE pull /sdcard/${NOME}.png ./evidencias_mcp/${NOME}.png >/dev/null
  adb -s $DEVICE shell uiautomator dump /sdcard/${NOME}.xml >/dev/null 2>&1
  adb -s $DEVICE pull /sdcard/${NOME}.xml ./evidencias_mcp/${NOME}.xml >/dev/null 2>&1
  echo "  -> Evidências capturadas: ${NOME}.png e ${NOME}.xml"
}

run_bat_01() {
  echo "[BAT_01] Boot, Permissões e Renderização 3D..."
  adb -s $DEVICE shell appops set $PKG SYSTEM_ALERT_WINDOW allow
  adb -s $DEVICE shell dumpsys deviceidle whitelist +$PKG
  adb -s $DEVICE shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 4
  capturar_estado "bat01_overlay"
}

run_bat_02() {
  echo "[BAT_02] Gatilho Secreto Ultra (8 toques temporizados)..."
  for i in {1..8}; do
    adb -s $DEVICE shell input tap 85 2150
    sleep 1.4
  done
  sleep 2
  capturar_estado "bat02_ultra"
}

run_bat_03() {
  echo "[BAT_03] Caos Térmico e Bateria (60 -> 30 -> 15 FPS)..."
  adb -s $DEVICE shell dumpsys battery unplug
  adb -s $DEVICE shell dumpsys battery set level 35
  sleep 2
  adb -s $DEVICE shell dumpsys battery set level 12
  adb -s $DEVICE shell dumpsys battery set temp 435
  sleep 3
  capturar_estado "bat03_thermal"
  adb -s $DEVICE shell dumpsys battery reset
}

run_bat_04() {
  echo "[BAT_04] Network Flapping & Cérebro Offline..."
  adb -s $DEVICE shell cmd connectivity airplane-mode enable
  sleep 4
  capturar_estado "bat04_offline"
  adb -s $DEVICE shell cmd connectivity airplane-mode disable
  sleep 4
}

run_bat_05() {
  echo "[BAT_05] Sobrevivência em Deep Doze Mode..."
  adb -s $DEVICE shell dumpsys deviceidle force-idle
  sleep 5
  adb -s $DEVICE shell dumpsys activity services $PKG > ./evidencias_mcp/bat05_services.txt
  adb -s $DEVICE shell dumpsys deviceidle unforce
  echo "  -> Dump de serviços salvo em bat05_services.txt"
}

run_bat_06() {
  echo "[BAT_06] Visão Computacional de Tela (ML Kit)..."
  adb -s $DEVICE shell am start -a android.settings.SETTINGS >/dev/null 2>&1
  sleep 2
  capturar_estado "bat06_vision"
  adb -s $DEVICE shell input keyevent KEYCODE_HOME
}

run_bat_07() {
  echo "[BAT_07] Simulação de Virada de Turno (00:00 SP)..."
  adb -s $DEVICE shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1
  sleep 2
  capturar_estado "bat07_midnight"
}

run_bat_08() {
  echo "[BAT_08] Auditoria de Foco de Áudio (Modo Livre)..."
  adb -s $DEVICE shell dumpsys audio > ./evidencias_mcp/bat08_audio.txt
  echo "  -> Estado de áudio salvo em bat08_audio.txt"
}

run_bat_09() {
  echo "[BAT_09] Estresse de Memória (Trim Memory CRITICAL)..."
  adb -s $DEVICE shell am send-trim-memory $PKG COMPLETE
  sleep 2
  adb -s $DEVICE shell dumpsys meminfo $PKG > ./evidencias_mcp/bat09_meminfo.txt
  echo "  -> Uso de RAM/GPU salvo em bat09_meminfo.txt"
}

run_bat_10() {
  echo "[BAT_10] Auditoria de Touch Pass-Through e Arraste..."
  adb -s $DEVICE shell input swipe 500 1000 800 1400 400
  sleep 1
  adb -s $DEVICE shell input tap 540 1200
  sleep 1
  capturar_estado "bat10_passthrough"
}

if [ "$MODO" == "ALL" ]; then
  run_bat_01
  run_bat_02
  run_bat_03
  run_bat_04
  run_bat_05
  run_bat_06
  run_bat_07
  run_bat_08
  run_bat_09
  run_bat_10
  echo "=== TODAS AS 10 BATERIAS EXECUTADAS COM SUCESSO ==="
else
  case $MODO in
    BAT_01) run_bat_01 ;;
    BAT_02) run_bat_02 ;;
    BAT_03) run_bat_03 ;;
    BAT_04) run_bat_04 ;;
    BAT_05) run_bat_05 ;;
    BAT_06) run_bat_06 ;;
    BAT_07) run_bat_07 ;;
    BAT_08) run_bat_08 ;;
    BAT_09) run_bat_09 ;;
    BAT_10) run_bat_10 ;;
    *) echo "Bateria desconhecida: $MODO" ;;
  esac
fi
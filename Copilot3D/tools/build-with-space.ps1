#requires -Version 5.1
<#
.SYNOPSIS
    Build seguro no Windows: garante espaco livre, para daemons do Gradle, compila e (opcional) instala.

.DESCRIPTION
    1. Chama ensure-windows-space.ps1 (limpa temp/gradle/build caches se espaco baixo; nunca toca fonte/segredos)
    2. gradlew --stop (evita lock de classes.dex)
    3. gradlew assembleRelease (ou task informada) --no-daemon
    4. Se -Instalar e adb disponivel + dispositivo conectado, instala no dispositivo

.PARAMETER Task
    Task do Gradle (default :app:assembleRelease).

.PARAMETER MinFreeGB
    Espaco minimo desejado (default 3).

.PARAMETER Dispositivo
    Serial adb (ex.: R9XY1016R6V). Vazio = adb sem -s.

.PARAMETER Instalar
    Instala a APK resultante com adb install -r.
#>
[CmdletBinding()]
param(
    [string]$Task = ':app:assembleRelease',
    [double]$MinFreeGB = 3.0,
    [string]$Dispositivo = '',
    [switch]$Instalar
)

$ErrorActionPreference = 'Continue'
$aqui = Split-Path -Parent $MyInvocation.MyCommand.Path
$ensure = Join-Path $aqui 'ensure-windows-space.ps1'
$app = Join-Path $aqui '..\android-mascot-app'
$app = (Resolve-Path $app).Path

# 1) garantir espaco
& $ensure -Drive C: -MinFreeGB $MinFreeGB -ProjetoRaiz $app
if ($LASTEXITCODE -ne 0) {
    Write-Warning "[build] espaco baixo apos limpeza; tentando mesmo assim..."
}

# 2) parar daemons
$gradlew = Join-Path $app 'gradlew.bat'
if (Test-Path -LiteralPath $gradlew) {
    Push-Location $app
    try { & $gradlew --stop 2>$null | Out-Null } finally { Pop-Location }
}

# 3) build
Push-Location $app
try {
    & $gradlew $Task --no-daemon
    $code = $LASTEXITCODE
} finally { Pop-Location }
if ($code -ne 0) {
    Write-Error "[build] Gradle falhou (code=$code)"
    exit $code
}

# 4) instalar
if ($Instalar) {
    $apk = Join-Path $app 'app\build\outputs\apk\release\app-release.apk'
    if (Test-Path -LiteralPath $apk) {
        $adbArgs = @()
        if ($Dispositivo) { $adbArgs += @('-s', $Dispositivo) }
        & adb @adbArgs install -r $apk
        if ($LASTEXITCODE -ne 0) { Write-Warning "[build] adb install retornou $LASTEXITCODE" }
    } else {
        Write-Warning "[build] APK nao encontrada em $apk"
    }
}

exit 0

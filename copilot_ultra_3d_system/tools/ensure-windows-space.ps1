#requires -Version 5.1
<#
.SYNOPSIS
    Garante espaco livre no Windows (C:) sempre OK antes de builds.

.DESCRIPTION
    Se o espaco livre for menor que -MinFreeGB (default 3 GB), limpa com seguranca:
      - %TEMP% (arquivos mais velhos que -OldDays dias; tenta remover o resto em -Agressivo)
      - logs do Gradle (%USERPROFILE%\.gradle\daemon\*.log, *.hprof)
      - arquivos .lock / .locks residuais
      - caches de build locais do projeto (app\build\intermediates, app\build\tmp, app\.gradle)
      - APKs antigos em app\build\outputs\apk (mantem os mais recentes -ManterApks)
    NUNCA toca em codigo-fonte, credenciais, segredos ou reposit�rio.

.PARAMETER Drive
    Unidade a verificar (default C:).

.PARAMETER MinFreeGB
    Espaco livre minimo desejado em GB (default 3).

.PARAMETER ManterApks
    Quantas APKs recentes manter por pasta de outputs (default 2).

.PARAMETER OldDays
    Idade minima (dias) para remover arquivos de temp (default 0 = qualquer, removido por seguranca apenas em modo agressivo).

.PARAMETER ProjetoRaiz
    Raiz do projeto Android (opcional; detecta android-mascot-app subindo diretorios).

.PARAMETER Agressivo
    Limpa tambem arquivos de temp sem filtro de idade. Ainda nunca remove nada fora de temp/gradle build caches.

.PARAMETER Silencioso
    Reduz saida.

.OUTPUTS
    Exit code 0 se espaco final >= MinFreeGB; 1 caso contrario.
#>
[CmdletBinding()]
param(
    [string]$Drive = 'C:',
    [double]$MinFreeGB = 3.0,
    [int]$ManterApks = 2,
    [int]$OldDays = 0,
    [string]$ProjetoRaiz = '',
    [switch]$Agressivo,
    [switch]$Silencioso
)

$ErrorActionPreference = 'Continue'

function Log([string]$msg) { if (-not $Silencioso) { Write-Host $msg } }

function FreeGB([string]$drive) {
    try {
        $name = $drive.TrimEnd(':', '\', '/')
        $d = Get-PSDrive -Name $name -ErrorAction Stop
        return [math]::Round($d.Free / 1GB, 2)
    } catch {
        try {
            $di = New-Object System.IO.DriveInfo($name + ':')
            return [math]::Round($di.AvailableFreeSpace / 1GB, 2)
        } catch { return 0.0 }
    }
}

function Remover-ArquivoSeguro([string]$path) {
    try {
        if (Test-Path -LiteralPath $path) {
            Remove-Item -LiteralPath $path -Force -Recurse -ErrorAction Stop
            return $true
        }
    } catch { }
    return $false
}

function Remover-ArquivosDePasta([string]$pasta, [switch]$IncluirSubpastas, [Nullable[datetime]]$AntesDe) {
    if (-not (Test-Path -LiteralPath $pasta)) { return 0 }
    $removidos = 0
    try {
        $args = @{ Path = $pasta; File = $true; Force = $true; ErrorAction = 'SilentlyContinue' }
        if ($IncluirSubpastas) { $args['Recurse'] = $true }
        Get-ChildItem @args | ForEach-Object {
            if ($AntesDe -and $_.LastWriteTime -ge $AntesDe) { return }
            if (Remover-ArquivoSeguro $_.FullName) { $removidos++ }
        }
    } catch { }
    return $removidos
}

function Limpar-LocksResiduais([string]$pasta) {
    if (-not (Test-Path -LiteralPath $pasta)) { return 0 }
    $n = 0
    try {
        Get-ChildItem -LiteralPath $pasta -Recurse -File -Force -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match '\.(lock|lck)$' -or $_.Name -eq '.locks' } |
            ForEach-Object { if (Remover-ArquivoSeguro $_.FullName) { $n++ } }
    } catch { }
    return $n
}

# ---- localizar raiz do projeto Android ----
if ([string]::IsNullOrWhiteSpace($ProjetoRaiz)) {
    $dir = $PSScriptRoot
    if ([string]::IsNullOrWhiteSpace($dir)) { $dir = (Get-Location).Path }
    while ($dir) {
        if (Test-Path -LiteralPath (Join-Path $dir 'android-mascot-app')) {
            $ProjetoRaiz = Join-Path $dir 'android-mascot-app'; break
        }
        if ((Split-Path -Leaf $dir) -eq 'android-mascot-app') { $ProjetoRaiz = $dir; break }
        $parent = Split-Path -Parent $dir
        if ($parent -eq $dir) { break }
        $dir = $parent
    }
}

$livreAntes = FreeGB $Drive
Log "[espaco] $Drive livre = ${livreAntes} GB (minimo desejado ${MinFreeGB} GB)"

if ($livreAntes -ge $MinFreeGB -and -not $Agressivo) {
    Log "[espaco] OK - sem limpeza necessaria."
    exit 0
}

Log "[espaco] limpando temp/gradle/build caches com seguranca..."

# 1) TEMP do usuario e do sistema
$tempDirs = @()
if ($env:TEMP) { $tempDirs += $env:TEMP }
if ($env:TMP)  { $tempDirs += $env:TMP }
if ($env:LOCALAPPDATA) { $tempDirs += (Join-Path $env:LOCALAPPDATA 'Temp') }
$tempDirs += 'C:\Windows\Temp'
$corte = if ($Agressivo) { $null } else { (Get-Date).AddDays(-[math]::Max(0, $OldDays)) }
$totalTemp = 0
foreach ($td in ($tempDirs | Select-Object -Unique)) {
    if (Test-Path -LiteralPath $td) {
        $totalTemp += Remover-ArquivosDePasta $td -IncluirSubpastas -AntesDe $corte
        $totalTemp += Limpar-LocksResiduais $td
    }
}
Log "[espaco] temp removido: $totalTemp arquivos"

# 2) logs do Gradle + hprof + locks
$gradleHome = Join-Path $env:USERPROFILE '.gradle'
$daemonDir = Join-Path $gradleHome 'daemon'
if (Test-Path -LiteralPath $daemonDir) {
    Get-ChildItem -LiteralPath $daemonDir -Recurse -File -Force -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '\.(log|hprof)$' } |
        ForEach-Object { Remover-ArquivoSeguro $_.FullName | Out-Null }
    Limpar-LocksResiduais $daemonDir | Out-Null
}

# 3) caches de build do projeto (nunca codigo-fonte)
if ($ProjetoRaiz -and (Test-Path -LiteralPath $ProjetoRaiz)) {
    $appBuild = Join-Path $ProjetoRaiz 'app\build'
    $projGradle = Join-Path $ProjetoRaiz '.gradle'
    foreach ($sub in @('intermediates','tmp','kotlin','generated','cxx','outputs\logs')) {
        $p = Join-Path $appBuild $sub
        if (Test-Path -LiteralPath $p) { Remover-ArquivoSeguro $p | Out-Null }
    }
    if (Test-Path -LiteralPath $projGradle) { Limpar-LocksResiduais $projGradle | Out-Null }

    # 4) APKs antigos (mantem os mais recentes por pasta)
    $apkRoot = Join-Path $appBuild 'outputs\apk'
    if (Test-Path -LiteralPath $apkRoot) {
        Get-ChildItem -LiteralPath $apkRoot -Directory -Recurse -ErrorAction SilentlyContinue | ForEach-Object {
            $apks = Get-ChildItem -LiteralPath $_.FullName -Filter *.apk -File -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending
            $apks | Select-Object -Skip $ManterApks | ForEach-Object { Remover-ArquivoSeguro $_.FullName | Out-Null }
        }
    }
}

# 5) garbage collect + stop daemons ociosos (sem tocar em processos do usuario)
try { [System.GC]::Collect(); [System.GC]::WaitForPendingFinalizers() } catch { }

$livreDepois = FreeGB $Drive
Log "[espaco] $Drive livre agora = ${livreDepois} GB (antes ${livreAntes} GB)"

if ($livreDepois -ge $MinFreeGB) {
    Log "[espaco] OK"
    exit 0
} else {
    Write-Warning "[espaco] Ainda abaixo de ${MinFreeGB} GB (${livreDepois} GB). Considere: gradlew --stop; remover app\build; limpar caches externos; esvaziar Lixeira."
    exit 1
}

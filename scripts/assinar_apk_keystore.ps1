<#
.SYNOPSIS
    Assina o APK de release com o keystore definitivo (CN=XAU AI PRO).

.DESCRIPTION
    Por que este script existe: o `scripts/assinar_tudo.ps1` procura o keystore em
    `%LOCALAPPDATA%\XAU_AI_PRO\secrets\xau-local-test.p12` (identidade de TESTE,
    pasta que ficou VAZIA depois da limpeza de disco de 26/12/2026) e o APK que o
    dono distribui e assinado com `%USERPROFILE%\.android\xau-ai-pro-release.jks`,
    alias `xau-ai-pro` (Docs/FUSAO_XAU_AI_PRO_COPILOT_3D.md, secao 8).

    Este script NAO imprime a senha em lugar nenhum: ela vai por variavel de
    ambiente (`--ks-pass env:XAU_KS_PASS`), como o apksigner espera.

.PARAMETER Apk
    APK de entrada. Padrao: o build de 26/12 (commit cfa07e10).

.PARAMETER Destino
    Nome final do APK assinado. Padrao: o nome que a release publica.

.PARAMETER SenhaArquivo
    Arquivo com a senha do keystore (uma linha). Se o arquivo nao existir, o
    script pergunta a senha sem eco (`Read-Host -AsSecureString`).
    Linhas no formato `storepass=...` / `password=...` sao aceitas: o prefixo
    e removido antes de usar.

.EXAMPLE
    .\scripts\assinar_apk_keystore.ps1
#>

[CmdletBinding()]
param(
    [string]$Apk = 'dist\compartilhar\app_1.2.198\XAU_AI_PRO_1.2.198_android_NOVO_26-12_SEM_ASSINAR.apk',
    [string]$Destino = 'dist\compartilhar\app_1.2.198\XAU_AI_PRO_1.2.198_android.apk',
    [string]$Keystore = (Join-Path $env:USERPROFILE '.android\xau-ai-pro-release.jks'),
    [string]$SenhaArquivo = (Join-Path $env:USERPROFILE '.android\xau-ai-pro-release.key'),
    [string]$Alias = 'xau-ai-pro'
)

$ErrorActionPreference = 'Stop'
$Repo = Split-Path -Parent $PSScriptRoot

function Resolve-PathNoRepo([string]$p) {
    if ([System.IO.Path]::IsPathRooted($p)) { return $p }
    return (Join-Path $Repo $p)
}

$apkFull = Resolve-PathNoRepo $Apk
$dstFull = Resolve-PathNoRepo $Destino

if (-not (Test-Path -LiteralPath $apkFull)) { throw "APK nao encontrado: $apkFull" }
if (-not (Test-Path -LiteralPath $Keystore)) { throw "keystore nao encontrado: $Keystore" }

# --- senha: do arquivo, ou sem eco do terminal ------------------------------
$senha = $null
if (Test-Path -LiteralPath $SenhaArquivo) {
    $linha = Get-Content -LiteralPath $SenhaArquivo -ErrorAction Stop |
        Where-Object { $_.Trim() -ne '' } | Select-Object -First 1
    if (-not $linha) { throw "arquivo de senha vazio: $SenhaArquivo" }
    $senha = ($linha.Trim() -replace '^(?i)(storepass|keypass|password|pass|ks-pass)\s*[:=]\s*', '')
    if (-not $senha) { throw "senha vazia depois de limpar o prefixo em: $SenhaArquivo" }
} else {
    Write-Host "arquivo de senha ausente ($SenhaArquivo); perguntando no terminal" -ForegroundColor Yellow
    $sec = Read-Host 'Senha do keystore' -AsSecureString
    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
    try { $senha = [System.Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
        $sec = $null
    }
}
if (-not $senha) { throw 'senha do keystore ausente' }

# --- ferramentas ------------------------------------------------------------
$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$bt = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $bt) { throw "build-tools do Android SDK nao encontrado em $sdk" }
$zipalign = Join-Path $bt.FullName 'zipalign.exe'
$apksigner = Join-Path $bt.FullName 'apksigner.bat'
foreach ($t in @($zipalign, $apksigner)) {
    if (-not (Test-Path -LiteralPath $t)) { throw "ferramenta ausente: $t" }
}

# --- alinhar + assinar ------------------------------------------------------
$alinhado = Join-Path $env:TEMP 'xau_apk_aligned.apk'
$assinado = Join-Path $env:TEMP 'xau_apk_signed.apk'
Remove-Item $alinhado, $assinado -Force -ErrorAction SilentlyContinue

Write-Host ("alinhando {0}" -f (Split-Path $apkFull -Leaf))
& $zipalign -p -f 4 $apkFull $alinhado | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'zipalign falhou' }

Write-Host 'assinando (v2 + v3)...'
$env:XAU_KS_PASS = $senha
try {
    & $apksigner sign --ks $Keystore --ks-key-alias $Alias `
        --ks-pass 'env:XAU_KS_PASS' --key-pass 'env:XAU_KS_PASS' `
        --v2-signing-enabled true --v3-signing-enabled true `
        --out $assinado $alinhado | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'apksigner sign falhou' }
}
finally {
    Remove-Item Env:XAU_KS_PASS -ErrorAction SilentlyContinue
    $senha = $null
    Remove-Item $alinhado -Force -ErrorAction SilentlyContinue
}

Write-Host 'verificando...'
$verifica = & $apksigner verify --verbose --print-certs $assinado 2>&1
if ($LASTEXITCODE -ne 0) { throw "verificacao falhou: $verifica" }
$verifica | Where-Object { $_ -match 'Verifies|scheme \(|certificate SHA-256' } |
    ForEach-Object { Write-Host ("    {0}" -f $_) }

# --- publicar no lugar (o anterior fica ao lado, com sufixo de data) --------
if (Test-Path -LiteralPath $dstFull) {
    $anterior = $dstFull -replace '\.apk$', '_25-12.apk'
    if (-not (Test-Path -LiteralPath $anterior)) {
        Move-Item -LiteralPath $dstFull -Destination $anterior -Force
        Write-Host ("anterior preservado: {0}" -f (Split-Path $anterior -Leaf))
    } else {
        Remove-Item -LiteralPath $dstFull -Force
    }
}
Move-Item -LiteralPath $assinado -Destination $dstFull -Force
Write-Host ("APK assinado em: {0}" -f $dstFull)

# --- manifesto SHA256SUMS.txt da pasta --------------------------------------
$pasta = Split-Path $dstFull -Parent
$manifesto = Join-Path $pasta 'SHA256SUMS.txt'
$arquivos = @(
    'XAU_AI_PRO_1.2.198_android.apk',
    'XAU_AI_PRO_1.2.198_windows_x64_setup.exe',
    'XAU_AI_PRO_1.2.198_windows_x64.msi'
)
$linhasNovas = @(foreach ($n in $arquivos) {
    $f = Join-Path $pasta $n
    if (Test-Path -LiteralPath $f) {
        "{0}  {1}" -f (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash, $n
    } else {
        Write-Host ("aviso: {0} nao existe, ficou fora do manifesto" -f $n) -ForegroundColor Yellow
    }
})
[System.IO.File]::WriteAllLines($manifesto, $linhasNovas)
Write-Host ("manifesto reescrito: {0}" -f $manifesto)
$linhasNovas | ForEach-Object { Write-Host ("  {0}" -f $_) }

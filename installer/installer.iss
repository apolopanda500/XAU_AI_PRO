; ============================================================
; XAU_AI_PRO - Instalador profissional (Inno Setup 6)
; ------------------------------------------------------------
; Instala o aplicativo principal em um caminho padrao por usuario:
;   {localappdata}\Programs\XAU AI PRO
;
; O MetaTrader 5 continua sendo detectado dinamicamente para futuras rotinas
; de integracao/copia do EA, mas nao e mais usado como pasta principal do app.
;
; Modelos de IA (Python/models, ~2,3 GB) NAO sao embutidos:
; o app baixa sob demanda na 1a execucao (botao "Baixar modelos"
; na aba de Treinamento) ou via URL configurada em XAU_AI_PRO_MODELS_URL.
;
; Compilacao: "C:\Program Files (x86)\Inno Setup 6\ISCC.exe" installer.iss
; ============================================================
#define MyAppName "XAU AI PRO"
#ifndef MyAppVersion
#define MyAppVersion "1.2.196"
#endif
#define MyAppPublisher "XAU AI PRO"
#define MyAppExeName "XAU_AI_PRO.exe"
; MyRoot pode ser sobrescrito na linha de comando do ISCC (CI):
;   ISCC.exe /DMyRoot="C:\caminho\do\checkout" installer.iss
; Sem o define, usa o caminho local de desenvolvimento.
#ifndef MyRoot
#define MyRoot "C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075\MQL5\Files\XAU_AI_PRO"
#endif

[Setup]
AppId={{8A1F2E34-9C57-4E6B-9A2D-1234567890AB}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
; Caminho principal fora do workspace/MetaTrader, sem exigir administrador.
DefaultDirName={code:GetDefaultDirName}
DefaultGroupName={#MyAppName}
AllowNoIcons=yes
UsePreviousAppDir=no

OutputDir={#MyRoot}\dist
OutputBaseFilename=XAU_AI_PRO_Setup_{#MyAppVersion}
; Compressao normal: lzma2/ultra64 no EXE de ~175MB levaria ~7h de build.
; lzma2/normal leva poucos minutos. NOTA: o EXE onedir NAO usa UPX
; (upx=False no spec); o Setup apenas comprime para distribuicao.
Compression=lzma2/normal
SolidCompression=yes
WizardStyle=modern
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
; Nao exige admin: instala em LOCALAPPDATA (sem UAC), como app por usuario.
; NOTA (ciclo 2026-09-23): PrivilegesRequired=lowest + VBS + autostart e o
; "DNA" de PUP para heuristicas. Mantido por ser instalacao por usuario,
; mas a task autostart abaixo fica DESMARCADA por padrao e o VBS apenas
; executa o EXE instalado (sem download, sem rede, sem escalacao).
PrivilegesRequired=lowest
SetupIconFile={#MyRoot}\app\assets\icon.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
; Metadata do Setup.exe (aba Detalhes / UAC)
VersionInfoVersion={#MyAppVersion}.0
VersionInfoDescription=XAU AI PRO - Instalador
VersionInfoProductName={#MyAppName}
VersionInfoProductVersion={#MyAppVersion}
VersionInfoCopyright=Copyright (C) 2026 XAU AI PRO
VersionInfoCompany={#MyAppPublisher}

[Languages]
Name: "brazilianportuguese"; MessagesFile: "compiler:Languages\BrazilianPortuguese.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
Name: "autostart"; Description: "Iniciar o XAU AI PRO automaticamente ao ligar o Windows"; GroupDescription: "Inicializacao:"; Flags: unchecked

[InstallDelete]
; Limpa bytecode/__pycache__ antigos em upgrades (evita .pyc obsoletos)
Type: files; Name: "{app}\Python\*.pyc"
Type: files; Name: "{app}\Python\*\*.pyc"
Type: filesandordirs; Name: "{app}\Python\__pycache__"
Type: filesandordirs; Name: "{app}\Python\*\__pycache__"
Type: filesandordirs; Name: "{app}\app\__pycache__"
Type: filesandordirs; Name: "{app}\app\*\__pycache__"
; Remove abas e modulos orfaos eliminados na varredura total (2026-09-11)
Type: files; Name: "{app}\app\tabs\search.py"
Type: files; Name: "{app}\app\tabs\system.py"
Type: files; Name: "{app}\app\tabs\training.py"
Type: files; Name: "{app}\app\tabs\community.py"
Type: files; Name: "{app}\app\tabs\subgraph.py"
Type: files; Name: "{app}\app\components\charts.py"

[Files]
; ============================================================
; 1) App principal (ONEDIR, ciclo 2026-09-23): pasta dist\XAU_AI_PRO\
;    com EXE + DLLs lado a lado, sem auto-extracao em %TEMP%\_MEI*.
;    O EXE onefile legado (dist\XAU_AI_PRO.exe) nao e mais gerado.
; ============================================================
Source: "{#MyRoot}\dist\XAU_AI_PRO\XAU_AI_PRO.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#MyRoot}\dist\XAU_AI_PRO\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "XAU_AI_PRO.exe"
Source: "{#MyRoot}\VERSION"; DestDir: "{app}"; Flags: ignoreversion

; ============================================================
; 2) Codigo Python (modulos carregados do disco). Excluimos
;    models/, __pycache__/ e testes; incluimos todos os .py,
;    dashboard, backend e o model_manager (download sob demanda).
; ============================================================
Source: "{#MyRoot}\Python\*.py"; DestDir: "{app}\Python"; Flags: ignoreversion; Excludes: "test_*.py,*__pycache__*,models,*\.pkl,*.joblib"
Source: "{#MyRoot}\Python\ai\*.py"; DestDir: "{app}\Python\ai"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\data\*.py"; DestDir: "{app}\Python\data"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\risk\*.py"; DestDir: "{app}\Python\risk"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\decision\*.py"; DestDir: "{app}\Python\decision"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\entry\*.py"; DestDir: "{app}\Python\entry"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\backtest\*.py"; DestDir: "{app}\Python\backtest"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\core\*.py"; DestDir: "{app}\Python\core"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\dashboard\*.py"; DestDir: "{app}\Python\dashboard"; Flags: ignoreversion; Excludes: "*__pycache__*"
Source: "{#MyRoot}\Python\dashboard\.streamlit\*"; DestDir: "{app}\Python\dashboard\.streamlit"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#MyRoot}\Python\backend\*.py"; DestDir: "{app}\Python\backend"; Flags: ignoreversion; Excludes: "*__pycache__*"
; ============================================================
; 3) Interface nativa (Tkinter) - app/ desktop
; ============================================================
Source: "{#MyRoot}\app\*.py"; DestDir: "{app}\app"; Flags: ignoreversion; Excludes: "*__pycache__*,*.pyc"
Source: "{#MyRoot}\app\components\*.py"; DestDir: "{app}\app\components"; Flags: ignoreversion; Excludes: "*__pycache__*,*.pyc"
Source: "{#MyRoot}\app\tabs\*.py"; DestDir: "{app}\app\tabs"; Flags: ignoreversion; Excludes: "*__pycache__*,*.pyc"
Source: "{#MyRoot}\app\theme\*.py"; DestDir: "{app}\app\theme"; Flags: ignoreversion; Excludes: "*__pycache__*,*.pyc"
Source: "{#MyRoot}\app\utils\*.py"; DestDir: "{app}\app\utils"; Flags: ignoreversion; Excludes: "*__pycache__*,*.pyc"

; ============================================================
; 4) EA MQL5 + includes + presets (estrutura COMPLETA do EA)
;    copiada de Experts\XAU_AI_PRO (raiz atual de producao).
; ============================================================
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\*.mq5"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO"; Flags: ignoreversion
; O .ex5 NAO e versionado (regra do projeto): vendia "No files found matching"
; no ISCC do CI e abortava o instalador. O operador compila no MetaEditor64
; local, como manda a regra MQL5 do AGENTS.md.
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\*.mqproj"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\AI\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\AI"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Core\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Core"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Enterprise\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Enterprise"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Filters\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Filters"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Indicators\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Indicators"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Management\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Management"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Monitoring\*.mqh"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Monitoring"; Flags: ignoreversion

; ============================================================
; 5) Include compartilhado (KCI) e Scripts de integracao
; ============================================================
Source: "{#MyRoot}\MQL5\Include\KCI\*.mqh"; DestDir: "{app}\MQL5\Include\KCI"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#MyRoot}\MQL5\Scripts\*.mq5"; DestDir: "{app}\MQL5\Scripts"; Flags: ignoreversion

; ============================================================
; 6) Presets de configuracao (.set) do EA
; ============================================================
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Release\v1.2.0\Config\XAU_AI_PRO.AUTOTRADE_ON.set"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Config"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Release\v1.2.0\Config\XAU_AI_PRO.PRO.set"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Config"; Flags: ignoreversion
Source: "{#MyRoot}\MQL5\Experts\XAU_AI_PRO\Release\v1.2.0\Config\XAU_AI_PRO.QUALITY.set"; DestDir: "{app}\MQL5\Experts\XAU_AI_PRO\Config"; Flags: ignoreversion

; ============================================================
; 7) Assets / icone / docs
; ============================================================
Source: "{#MyRoot}\app\assets\*.ico"; DestDir: "{app}\assets"; Flags: ignoreversion
Source: "{#MyRoot}\CHANGELOG.md"; DestDir: "{app}\Docs"; Flags: ignoreversion
Source: "{#MyRoot}\README.md"; DestDir: "{app}\Docs"; Flags: ignoreversion

; ============================================================
; 8) Atalhos e execucao
; ============================================================
; O atalho aponta direto para o executavel. A versao anterior usava um
; wrapper .vbs de inicializacao silenciosa e ainda oferecia "iniciar
; automaticamente": dois padroes que heuristicas de antivirus e o proprio
; relatorio de seguranca classificam como comportamento de PUP. Nada e
; instalado em area de autoexecucao do usuario.
Source: "{#MyRoot}\XAU_AI_PRO.cmd"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\XAU_AI_PRO.exe"; IconFilename: "{app}\assets\icon.ico"; WorkingDir: "{app}"
Name: "{group}\{cm:UninstallProgram,{#MyAppName}}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\XAU_AI_PRO.exe"; IconFilename: "{app}\assets\icon.ico"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\XAU_AI_PRO.exe"; Description: "{cm:LaunchProgram,{#MyAppName}}"; WorkingDir: "{app}"; Flags: nowait postinstall skipifsilent

[Code]
// ============================================================
// DETECCAO DINAMICA DO DIRETORIO DE DADOS DO MetaTrader 5
// ============================================================
// O ID do terminal tem 32 caracteres e fica em:
//   {userappdata}\MetaQuotes\Terminal\{ID}\MQL5\Files
// Cada instalacao do MT5 gera um ID diferente. Este codigo localiza o
// diretorio que contem uma pasta MQL5\Files (assinatura do terminal real).

const
  MT5Marker = 'MQL5\Files';

var
  DetectedMT5: String;

function FindTerminalDataPath(): String;
var
  base, sub, probe: String;
  rec: TFindRec;
begin
  Result := '';
  base := ExpandConstant('{userappdata}\MetaQuotes\Terminal');
  if not DirExists(base) then Exit;
  if FindFirst(base + '\*', rec) then
  begin
    try
      repeat
        if (rec.Attributes and FILE_ATTRIBUTE_DIRECTORY) <> 0 then
        begin
          sub := rec.Name;
          probe := base + '\' + sub + '\' + MT5Marker;
          if DirExists(probe) then
          begin
            Result := base + '\' + sub;
            Exit;
          end;
        end;
      until not FindNext(rec);
    finally
      FindClose(rec);
    end;
  end;
end;

function GetDefaultDirName(Param: String): String;
begin
  DetectedMT5 := FindTerminalDataPath();
  Result := ExpandConstant('{localappdata}\Programs\XAU AI PRO');
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then
  begin
    if DetectedMT5 = '' then
      DetectedMT5 := FindTerminalDataPath();
    if DetectedMT5 = '' then
    begin
      if (Pos('/SILENT', UpperCase(GetCmdTail())) = 0) and (Pos('/VERYSILENT', UpperCase(GetCmdTail())) = 0) then
      MsgBox('Nao foi possivel localizar uma instalacao do MetaTrader 5.' + #13#10 +
             'O XAU AI PRO foi instalado em {app}.' + #13#10 +
             'Abra o MetaTrader 5 e carregue o EA manualmente, se aplicavel.',
             mbInformation, MB_OK);
    end;
  end;
end;
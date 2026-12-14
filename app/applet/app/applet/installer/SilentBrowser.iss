; ============================================================================
; Silent Browser - Inno Setup Installer Script (x86 & x64 + Upgrade Support)
; ============================================================================

#define MyAppName "Silent Browser"
#define MyAppVersion "0.0.8"
#define MyAppPublisher "SilentBot"
#define MyAppURL "https://browser.silentbot.online/"
#define MyAppExeName "SilentBrowser.exe"

; Keep this AppId GUID identical across ALL future versions so Windows
; recognizes upgrades and replaces old files cleanly in the same app entry.
#define MyAppId "{{9B6E7D4A-2C5F-4B8A-9E1D-7F3A6C8B2D4E}"

; Source directories produced by your build step before running ISCC.exe
; - 64-bit build output: dist\win-x64\
; - 32-bit build output: dist\win-x86\
; - Icon file:         public\assets\brand\icons\favicon\favicon.ico
#define SrcDir64 "..\dist\win-x64"
#define SrcDir32 "..\dist\win-x86"
#define AppIconPath "..\public\assets\brand\icons\favicon\favicon.ico"

[Setup]
AppId={#MyAppId}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
VersionInfoVersion={#MyAppVersion}.0

; Default install folder with explicit backslash separator
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes

; Output installer file name (includes version and target architecture)
OutputDir=..\dist\installer
OutputBaseFilename=SilentBrowser-Setup-{#MyAppVersion}-{#TargetArch}

; Branding & Compression
SetupIconFile={#AppIconPath}
UninstallDisplayIcon={app}\{#MyAppExeName}
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern

; Allows installing without forcing admin elevation when running in user context,
; while still supporting standard Program Files installs when elevated.
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog

; Architecture directives optimized for Windows 7, 10, and 11 compatibility
#if TargetArch == "x64"
ArchitecturesAllowed=x64
ArchitecturesInstallIn64BitMode=x64
#else
ArchitecturesAllowed=x86 x64
ArchitecturesInstallIn64BitMode=
#endif

; Close running SilentBrowser.exe automatically during upgrade/uninstall
CloseApplications=yes
RestartApplications=no

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
#if TargetArch == "x64"
Source: "{#SrcDir64}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
#else
Source: "{#SrcDir32}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
#endif

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent

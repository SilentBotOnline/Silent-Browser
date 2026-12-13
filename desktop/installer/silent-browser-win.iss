; Silent Browser Desktop — Inno Setup Script (32-bit x86 & 64-bit x64)
; Preserves original application icon (..\resources\icon.ico) and targets Windows 7 SP1+ through Windows 11.
; Build 64-bit: iscc /DTargetArch=x64 silent-browser-win.iss
; Build 32-bit: iscc /DTargetArch=ia32 silent-browser-win.iss

#ifndef TargetArch
  #define TargetArch "x64"
#endif

#ifndef AppVersion
  #define AppVersion "0.0.8"
#endif

#define MyAppName "Silent Browser"
#define MyAppPublisher "Silent Bot LLC"
#define MyAppURL "https://browser.silentbot.online/"
#define MyAppExeName "Silent Browser.exe"
#define MyAppId "{{C4F28A7E-9A41-48B5-8D13-9C7B41E05A22}"

#if TargetArch == "ia32"
  #define StagingSubdir "win-ia32-unpacked"
  #define OutputArchTag "ia32"
  #define AllowedArchitectures "x86compatible x64compatible"
  #define InstallMode64Bit ""
#else
  #define StagingSubdir "win-unpacked"
  #define OutputArchTag "x64"
  #define AllowedArchitectures "x64compatible"
  #define InstallMode64Bit "x64compatible"
#endif

[Setup]
AppId={#MyAppId}
AppName={#MyAppName}
AppVersion={#AppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
DefaultDirName={localappdata}\Programs\{#MyAppName}
DefaultGroupName={#MyAppName}
AllowNoIcons=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
MinVersion=6.1sp1
ArchitecturesAllowed={#AllowedArchitectures}
#if InstallMode64Bit != ""
ArchitecturesInstallIn64BitMode={#InstallMode64Bit}
#endif
OutputDir=..\release
OutputBaseFilename=SilentBrowser-InnoSetup-{#AppVersion}-{#OutputArchTag}
SetupIconFile=..\resources\icon.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
Source: "..\release\{#StagingSubdir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "..\resources\icon.ico"; DestDir: "{app}\resources"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\resources\icon.ico"
Name: "{group}\{cm:UninstallProgram,{#MyAppName}}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\resources\icon.ico"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent

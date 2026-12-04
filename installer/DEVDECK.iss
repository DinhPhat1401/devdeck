#ifndef ReleaseDir
  #error Specify ReleaseDir with the absolute path of an extracted verified ZIP.
#endif
#ifndef InstallerOutput
  #define InstallerOutput "..\dist\installer"
#endif

[Setup]
AppId=DEVDECK.Host
AppName=DEVDECK Host
AppVersion=1.10.0-rc.4
DefaultDirName={localappdata}\Programs\DEVDECK Host
DefaultGroupName=DEVDECK Host
OutputDir={#InstallerOutput}
OutputBaseFilename=DEVDECK-Setup-v1.10.0-rc.4
ArchitecturesAllowed=x64os
ArchitecturesInstallIn64BitMode=x64os
MinVersion=10.0.22000
PrivilegesRequired=lowest
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
SetupIconFile=..\windows-agent\src\DevDeck.Tray\Assets\devdeck.ico
CloseApplications=no
RestartApplications=no
UninstallDisplayIcon={app}\tray\DevDeck.Tray.exe

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"; Flags: unchecked
Name: "autostart"; Description: "Start DEVDECK at Windows logon"; Flags: unchecked

[Files]
Source: "{#ReleaseDir}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{group}\DEVDECK Host"; Filename: "{app}\tray\DevDeck.Tray.exe"; WorkingDir: "{app}"
Name: "{group}\Production guide"; Filename: "{app}\docs\PRODUCTION.md"
Name: "{userdesktop}\DEVDECK Host"; Filename: "{app}\tray\DevDeck.Tray.exe"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "pwsh.exe"; Parameters: "-NoProfile -NonInteractive -File ""{app}\scripts\setup.ps1"" -Production"; WorkingDir: "{app}"; Flags: runhidden waituntilterminated
Filename: "pwsh.exe"; Parameters: "-NoProfile -NonInteractive -File ""{app}\scripts\autostart.ps1"" -Action Install"; WorkingDir: "{app}"; Tasks: autostart; Flags: runhidden waituntilterminated
Filename: "{app}\tray\DevDeck.Tray.exe"; Description: "Open DEVDECK in the notification area"; Flags: postinstall nowait skipifsilent

[UninstallRun]
Filename: "pwsh.exe"; Parameters: "-NoProfile -NonInteractive -File ""{app}\scripts\autostart.ps1"" -Action Remove"; Flags: runhidden waituntilterminated; RunOnceId: "remove-logon"

[Code]
function RuntimePresent(): Boolean;
var
  Code: Integer;
begin
  Result := Exec('pwsh.exe', '-NoProfile -NonInteractive -Command "$r = dotnet --list-runtimes; if ($LASTEXITCODE -ne 0 -or !($r -match ''^Microsoft.WindowsDesktop.App 10\.'') -or !($r -match ''^Microsoft.AspNetCore.App 10\.'')) {exit 1}"',
    '', SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 0);
end;

function InitializeSetup(): Boolean;
var
  Code: Integer;
begin
  Result := False;
  if IsArm64 then begin
    MsgBox('This candidate supports Windows 11 x64 only. ARM64 is not validated.', mbError, MB_OK);
    exit;
  end;
  if not RuntimePresent() then begin
    MsgBox('Install the x64 .NET Desktop Runtime 10 and ASP.NET Core Runtime 10 before installing DEVDECK.', mbError, MB_OK);
    exit;
  end;
  if not Exec('pwsh.exe', '-NoProfile -NonInteractive -Command "$j = java -version 2>&1 | Out-String; if ($PSVersionTable.PSVersion -lt [version]''7.4'' -or $j -notmatch ''version\s+\x2221[.]'') {exit 1}"',
    '', SW_HIDE, ewWaitUntilTerminated, Code) or (Code <> 0) then begin
    MsgBox('Install PowerShell 7.4+ and Java 21 x64 on PATH before installing DEVDECK.', mbError, MB_OK);
    exit;
  end;
  Result := True;
end;

function StopExisting(): Boolean;
var
  Code: Integer;
begin
  Result := True;
  if FileExists(ExpandConstant('{app}\scripts\stop.ps1')) then
    Result := Exec('pwsh.exe', ExpandConstant('-NoProfile -NonInteractive -File "{app}\scripts\stop.ps1"'),
      '', SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 0);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if CheckForMutexes('Local\DEVDECK.Tray.' + GetUserNameString()) then
    Result := 'Choose Exit DEVDECK from the notification area and try again.'
  else if not StopExisting() then
    Result := 'DEVDECK could not stop its owned processes. Check the logs and stop DEVDECK before trying again.';
end;

function DeleteUserData(): Boolean;
var Code: Integer;
begin
  Result := Exec('pwsh.exe', ExpandConstant('-NoProfile -NonInteractive -File "{app}\scripts\remove-user-data.ps1" -ConfirmDeletion'), '', SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 0);
  if not Result then MsgBox('User data could not be safely removed. It was retained wholly or partly. Review the private data directory manually before retrying.', mbError, MB_OK);
end;

function InitializeUninstall(): Boolean;
begin
  if CheckForMutexes('Local\DEVDECK.Tray.' + GetUserNameString()) then begin
    MsgBox('Choose Exit DEVDECK from the notification area before uninstalling.', mbError, MB_OK);
    Result := False;
  end else Result := StopExisting();
  if Result and (not UninstallSilent) and FileExists(ExpandConstant('{localappdata}\DEVDECK\production\production.json')) then
    if MsgBox('Delete this Windows user''s DEVDECK identity, paired devices, macros and preferences permanently? Choose No to retain data for reinstall.', mbConfirmation, MB_YESNO or MB_DEFBUTTON2) = IDYES then
      Result := DeleteUserData();
end;

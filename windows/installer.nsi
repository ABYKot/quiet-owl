Unicode true
!include MUI2.nsh
!include FileFunc.nsh
Name "Quiet Owl"
OutFile "Quiet-Owl-Setup.exe"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\Quiet Owl"
InstallDirRegKey HKCU "Software\Quiet Owl" "Folder"
SetCompressor /SOLID lzma
ManifestDPIAware true
!define UN "Software\Microsoft\Windows\CurrentVersion\Uninstall\Quiet Owl"
VIProductVersion 1.5.1.0
VIAddVersionKey ProductName "Quiet Owl"
VIAddVersionKey FileDescription "Quiet Owl setup"
VIAddVersionKey FileVersion "1.5.1"
VIAddVersionKey ProductVersion "1.5.1"
VIAddVersionKey CompanyName "AYK Dev Arena"
VIAddVersionKey LegalCopyright "GPL-3.0"
!define MUI_ICON app/owl.ico
!define MUI_UNICON app/owl.ico
!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TITLE "Quiet Owl"
!define MUI_WELCOMEPAGE_TEXT "A quiet browser that blocks ads, trackers and scams.$\r$\n$\r$\nIt installs for your Windows account only and does not need an administrator.$\r$\n$\r$\nClose Quiet Owl first if it is open."
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\QuietOwl.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Open Quiet Owl"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE English

!macro Closed UN
Function ${UN}Closed
  StrCpy $9 0
  again:
  System::Call 'kernel32::OpenMutexW(i 0x100000, i 0, w "QuietOwlBrowser") p .r0'
  StrCmp $0 0 ok
  System::Call 'kernel32::CloseHandle(p r0)'
  ; started by Quiet Owl itself: it is on its way out, so give it up to 30 seconds
  StrCmp $8 1 0 ask
  IntCmp $9 120 ask 0 ask
  IntOp $9 $9 + 1
  Sleep 250
  Goto again
  ask:
  MessageBox MB_RETRYCANCEL "Quiet Owl is open. Close it, then choose Retry." /SD IDCANCEL IDRETRY again
  Abort
  ok:
FunctionEnd
!macroend
!insertmacro Closed ""
!insertmacro Closed "un."

Function .onInit
  StrCpy $8 0
  ${GetParameters} $0
  ClearErrors
  ${GetOptions} $0 "/UPDATE" $1
  IfErrors +2 0
  StrCpy $8 1
  ReadRegDWORD $0 HKLM "SOFTWARE\Microsoft\NET Framework Setup\NDP\v4\Full" "Release"
  IntCmp $0 461808 fine 0 fine
  MessageBox MB_OK "Quiet Owl needs Windows 10 (2018 or later) or Windows 11."
  Abort
  fine:
FunctionEnd

Section
  Call Closed
  ; tells Quiet Owl to stay closed until every file is in place
  System::Call 'kernel32::CreateMutexW(p 0, i 0, w "QuietOwlSetup") p .R9'
  SetOutPath "$INSTDIR"
  ; only ever clears a folder that already holds Quiet Owl
  IfFileExists "$INSTDIR\QuietOwl.exe" 0 +2
  RMDir /r "$INSTDIR\data"
  File /r "dist\*.*"
  ; an update leaves shortcuts as the person has them
  StrCmp $8 1 +3 0
  CreateShortcut "$SMPROGRAMS\Quiet Owl.lnk" "$INSTDIR\QuietOwl.exe"
  CreateShortcut "$DESKTOP\Quiet Owl.lnk" "$INSTDIR\QuietOwl.exe"
  ; Quiet Owl lists itself as a browser only when the person asks for that in its settings.
  ; Someone who did, and now installs to another folder, keeps working links.
  ReadRegStr $3 HKCU "Software\Classes\QuietOwlURL\shell\open\command" ""
  StrCmp $3 "" listed
  StrCmp $3 '"$INSTDIR\QuietOwl.exe" "%1"' listed
  WriteRegStr HKCU "Software\Classes\QuietOwlURL\shell\open\command" "" '"$INSTDIR\QuietOwl.exe" "%1"'
  WriteRegStr HKCU "Software\Classes\QuietOwlURL\DefaultIcon" "" "$INSTDIR\QuietOwl.exe,0"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\QuietOwl\shell\open\command" "" '"$INSTDIR\QuietOwl.exe"'
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\QuietOwl\DefaultIcon" "" "$INSTDIR\QuietOwl.exe,0"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\QuietOwl\Capabilities" "ApplicationIcon" "$INSTDIR\QuietOwl.exe,0"
  listed:
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "Software\Quiet Owl" "Folder" "$INSTDIR"
  WriteRegStr HKCU "${UN}" "DisplayName" "Quiet Owl"
  WriteRegStr HKCU "${UN}" "DisplayVersion" "1.5.1"
  WriteRegStr HKCU "${UN}" "Publisher" "AYK Dev Arena"
  WriteRegStr HKCU "${UN}" "DisplayIcon" "$INSTDIR\QuietOwl.exe"
  WriteRegStr HKCU "${UN}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UN}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKCU "${UN}" "NoModify" 1
  WriteRegDWORD HKCU "${UN}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  IntFmt $0 "0x%08X" $0
  WriteRegDWORD HKCU "${UN}" "EstimatedSize" "$0"
  System::Call 'kernel32::CloseHandle(p R9)'
  ; someone tried to open it meanwhile, or the update was asked to open it again
  ReadRegDWORD $2 HKCU "Software\Quiet Owl" "Reopen"
  DeleteRegValue HKCU "Software\Quiet Owl" "Reopen"
  StrCmp $2 1 reopen
  ${GetParameters} $0
  ClearErrors
  ${GetOptions} $0 "/REOPEN" $1
  IfErrors done
  reopen:
  Exec '"$INSTDIR\QuietOwl.exe"'
  done:
SectionEnd

Section Uninstall
  Call un.Closed
  ExecWait '"$INSTDIR\QuietOwl.exe" --unregister'
  Delete "$SMPROGRAMS\Quiet Owl.lnk"
  Delete "$DESKTOP\Quiet Owl.lnk"
  RMDir /r "$INSTDIR\data"
  Delete "$INSTDIR\QuietOwl.exe"
  Delete "$INSTDIR\QuietOwl.exe.config"
  Delete "$INSTDIR\Microsoft.Web.WebView2.Core.dll"
  Delete "$INSTDIR\Microsoft.Web.WebView2.WinForms.dll"
  Delete "$INSTDIR\WebView2Loader.dll"
  Delete "$INSTDIR\LICENSE.txt"
  Delete "$INSTDIR\NOTICE.md"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${UN}"
  DeleteRegKey HKCU "Software\Quiet Owl"
  MessageBox MB_YESNO|MB_DEFBUTTON2 "Also delete your bookmarks, history, passwords and settings from this PC?" /SD IDNO IDNO keep
  RMDir /r "$LOCALAPPDATA\Quiet Owl"
  keep:
SectionEnd

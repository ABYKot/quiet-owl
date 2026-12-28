# Quiet Owl for Windows

Needs Windows 10 (2018 or later) or 11 with Microsoft Edge WebView2, which Windows normally already has.

- `engine/` the Android app's engine, translated by `tools/j2cs.py`; `engine/Shim.cs` holds the helpers it needs
- `app/` the window, tabs, opening rules, video controls and storage (C#, WinForms)
- `pages/` built-in pages and `bridge.js`, which runs first in every site
- `build.sh` then `pack` builds `dist/`; `makensis installer.nsi` makes the installer (Ubuntu packages: dotnet-sdk-8.0, mono-devel, nsis). `lib/` holds Microsoft's WebView2 files. Paths assume /home/claude/qs and /home/claude/qw
- `test/` runs the shared checks; built with `QO_TEST=1`, `QuietOwl.exe --selftest C:\some\folder` checks the real thing on Windows and writes a report there

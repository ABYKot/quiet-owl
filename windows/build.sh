#!/bin/bash
# csc from the .NET SDK, reference assemblies of .NET Framework 4.8 (part of Windows 10 and 11)
cd /home/claude/qw; A=/usr/lib/mono/4.8-api
CSC="dotnet $(find /usr/lib/dotnet -name csc.dll | head -1) -nologo -langversion:latest -nostdlib -noconfig -nowarn:1591,0168,0219,0414,0649,1587,0162,0108,0252,8632,8981"
REF="-r:$A/mscorlib.dll -r:$A/System.dll -r:$A/System.Core.dll"
APP="$REF -r:$A/System.Drawing.dll -r:$A/System.Windows.Forms.dll -r:$A/System.Web.Extensions.dll -r:lib/Microsoft.Web.WebView2.Core.dll -r:lib/Microsoft.Web.WebView2.WinForms.dll"
pack() {
  rm -rf dist; mkdir -p dist/data/pages/font dist/data/pages/wall; B=/home/claude/qs/assets
  $CSC $APP ${QO_TEST:+-define:SELFTEST} -target:winexe -platform:x64 -optimize+ -win32icon:app/owl.ico -win32manifest:app/app.manifest -out:dist/QuietOwl.exe engine/Shim.cs engine/gen/*.cs app/*.cs || return 1
  cp app/app.config dist/QuietOwl.exe.config; cp lib/*.dll dist/
  cp -r $B/lists $B/threats $B/res $B/lists.txt $B/threats.txt $B/resindex.txt $B/scriptlets.dat $B/page.js $B/readability.js dist/data/; rm -f dist/data/lists/ub_filters-mobile.txt
  cp pages/bridge.js dist/data/; cp pages/{app.html,app.js,app.css,icons.js,owl.js,owl.png} dist/data/pages/; cp $B/font/*.ttf dist/data/pages/font/; cp $B/wall/*.jpg $B/wall/hd.json dist/data/pages/wall/
  [ -z "$QO_TEST" ] || cp /home/claude/qs/test/v.webm dist/data/test.webm
  cp /home/claude/qs/LICENSE.txt dist/; cp NOTICE.md dist/ 2>/dev/null
}

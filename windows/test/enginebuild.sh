cd /home/claude/qw; . ./build.sh; python3 tools/j2cs.py && $CSC $REF -out:build/enginetest.exe "$@" engine/Shim.cs engine/gen/*.cs

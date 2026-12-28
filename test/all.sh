cd /home/claude/qs; rm -rf out; mkdir out; javac -nowarn -cp /usr/share/java/core-3.4.1.jar -d out core/app/quietstream/core/*.java test/*.java 2>&1 | grep -v -E "warning|Picked|^$|Note"
java -cp out EngineTest 2>&1 | tail -1
java -cp out:/usr/share/java/core-3.4.1.jar V4Test 2>&1 | tail -3
java -cp out SafetyTest 2>&1 | tail -20
env -u JAVA_TOOL_OPTIONS -u HTTPS_PROXY -u https_proxy timeout 150 python3 test/run.py
python3 - <<'P'
d=open('/tmp/pt/dns.bin','rb').read()
def cs(b):
    if len(b)%2:b+=b'\0'
    s=sum(b[i]<<8|b[i+1] for i in range(0,len(b),2))
    while s>>16:s=(s&65535)+(s>>16)
    return s
print('dns ip',hex(cs(d[:20])),'udp',hex(cs(d[12:20]+b'\0\x11'+d[24:26]+d[20:])),len(d))
P

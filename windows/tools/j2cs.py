"""Turns the Android engine (Java) into C#, so both apps share one source. Java-like helpers live in engine/Shim.cs."""
import re, os
SRC='/home/claude/qs/core/app/quietstream/core/'; OUT='/home/claude/qw/engine/gen/'
FILES=['Rule','Hosts','Links','Threats','Downloads','Lookalike','Warning','Versions','Engine','Page']
os.makedirs(OUT,exist_ok=True)
def split(s):
    """code pieces vs strings, chars and comments"""
    return re.split(r'("(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\])+\'|//[^\n]*|/\*.*?\*/)',s,flags=re.S)
def code(c):
    c=re.sub(r'\b(in|out|is|ref|params|object|string|event|base|lock)\b(?!\s*:)',r'@\1',c)
    c=re.sub(r'@Override\s*','',c)
    c=re.sub(r'\bprivate\b|\bprotected\b','internal',c)
    c=re.sub(r'\bfinal\b\s*','',c)
    c=re.sub(r'\bvolatile\s+','',c)
    c=re.sub(r'\bboolean\b','bool',c); c=re.sub(r'\bString\b(?=\.format)','JString',c); c=re.sub(r'\bString\b','string',c)
    c=re.sub(r'\bstring\.\.\.','params string[]',c)
    c=re.sub(r'\bMap\.Entry\b','JEntry',c)
    c=re.sub(r'\b(Linked)?HashSet\b|\bSet\b','JSet',c); c=re.sub(r'\b(Linked)?HashMap\b|\bMap\b','JMap',c); c=re.sub(r'\bArrayList\b|\bList\b|\bIterable\b','JList',c)
    c=re.sub(r'\bBoolean\.FALSE\b','false',c); c=re.sub(r'\bBoolean\b','bool',c)
    c=re.sub(r'\bInputStream\b','System.IO.Stream',c); c=re.sub(r'\bIOException\b','System.IO.IOException',c)
    c=re.sub(r'\bRuntimeException\b','System.Exception',c)
    c=re.sub(r'\bthrows\s+[\w.]+(\s*,\s*[\w.]+)*','',c)
    c=re.sub(r'\binterface (\w+) \{ ',r'interface \1 { ',c)
    c=re.sub(r'\bfor \((\w[\w.<>\[\], ]*?) (@?\w+) : ',r'foreach (\1 \2 in ',c)
    c=re.sub(r'\bbyte\b','byte',c)
    c=re.sub(r'\bCharacter\.isLetterOrDigit\b','char.IsLetterOrDigit',c)
    c=re.sub(r'\bInteger\.MIN_VALUE\b','int.MinValue',c); c=re.sub(r'\bInteger\.parseInt\b','int.Parse',c)
    c=re.sub(r'\bMath\.(abs|max|min)\b',lambda m:'System.Math.'+m[1].capitalize(),c)
    c=re.sub(r'\b0x([0-9a-fA-F]{16})L\b',r'unchecked((long)0x\1UL)',c)
    c=re.sub(r'\b(startsWith|endsWith|indexOf|lastIndexOf)\b',r'\1',c)
    c=re.sub(r'\bjava\.text\.Normalizer\.normalize\b','JString.nfd',c); c=re.sub(r',\s*java\.text\.Normalizer\.Form\.NFD','',c)
    c=re.sub(r'\bCollections\.synchronized(?:Set|Map)\(','(',c); c=re.sub(r'\bCollections\.emptySet\(\)','new JSet<string>()',c); c=re.sub(r'\bCollections\.emptyMap\(\)','new JMap<string, JList<string>>()',c)
    c=c.replace('.length()','.Length').replace('.clone()','.Clone()')
    c=re.sub(r'(\w)\.length\b',r'\1.Length',c)
    c=re.sub(r'\bchar\[\]',r'char[]',c)
    c=re.sub(r'\b(\w+) == null \? ',r'\1 == null ? ',c)
    return c
for f in FILES:
    s=open(SRC+f+'.java').read()
    s=re.sub(r'^package .*?;\n|^import .*?;\n','',s,flags=re.M)
    if f=='Page':     # the parts for other browsers' traffic are not needed here
        i=s.index('    private String inline('); s=s[:i]+'}\n'
    s=''.join(p if k%2 else code(p) for k,p in enumerate(split(s)))
    s=re.sub(r"\(String\.valueOf",'(JString.valueOf',s).replace('string.valueOf','JString.valueOf').replace('string.CASE','')
    s=s.replace('/** ','/// ').replace(' */','') if False else s
    s=re.sub(r'foreach \(([\w<>\[\], ]+) (@?\w+) in ((?:(?!\) ).)*?)\) \{(?=\s*\n)',r'foreach (\1 \2_ in \3) { \1 \2 = \2_;',s)
    s=re.sub(r"(char \w+ = [^;\n]*?) : 0;",r"\1 : '\\0';",s)
    s=re.sub(r'new string\((bytes\(@in\)), "UTF-8"\)',r'Encoding.UTF8.GetString(\1)',s)
    # static { } blocks
    s=re.sub(r'^    static \{',f'    static {f}() {{',s,flags=re.M)
    # members without a modifier are package-private in Java
    out=[];stack=[];prev=';'
    for line in s.split('\n'):
        t=line.strip()
        if stack and stack[-1]=='c' and prev[-1:] in ';{}' and t and not re.match(r'(public|internal|/|\*|\}|\{|static \w+\(\) \{)',t) and (re.match(r'[\w.<>\[\], @]+[;=({]',t)):
            line=line[:len(line)-len(line.lstrip())]+'internal '+t
        bare=''.join(p for k,p in enumerate(split(line)) if k%2==0)
        if bare.strip(): prev=bare.strip()
        cls=bool(re.search(r'\b(class|interface)\b',bare)); 
        for ch in bare:
            if ch=='{': stack.append('i' if 'interface' in bare else 'c' if cls else 'b'); cls=False
            elif ch=='}': stack.pop()
        if re.search(r'internal static class Acc|class Scriptlet|class StandIn|class Risk|class Verdict',line) or 'class ' in bare and '{' in bare and '}' in bare:
            line=re.sub(r'(class \w+ \{ )(?!internal|public)',r'\1internal ',line); line=re.sub(r'; (?=(string|bool|int|byte|JSet|JList|Rule)[\[\w<> ,\]]* [\w, =.]+;)',r'; internal ',line)
        out.append(line)
    s='\n'.join(out)
    s=re.sub(r'\b(public|internal) static (class|interface)',r'\1 \2',s); s=re.sub(r'^class',r'internal class',s,flags=re.M)
    s=s.replace('internal static Pattern','internal static Pattern')
    open(OUT+f+'.cs','w').write('// Generated from the Android source by tools/j2cs.py. Do not edit.\nnamespace QuietOwl.Core {\nusing QuietOwl.Core.J;\nusing System.Text;\n'+s+'\n}\n')

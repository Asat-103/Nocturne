#!/usr/bin/env python3
import pathlib,re,hashlib,subprocess,sys,os
bench=pathlib.Path(__file__).resolve().parent;q=bench.parent;root=q.parent;classes=pathlib.Path(os.environ.get('QA_CLASSES',str(bench/'classes')));classes.mkdir(parents=True,exist_ok=True);a=pathlib.Path(os.environ.get('QA_SOURCE',str(root/'nocturne-towns')));src=a/'src/com/nocturne/towns';p=src/'transport/SimplexTransport.java';s=p.read_text()
finger=sys.argv[1] if len(sys.argv)>1 else (root/'simplex-native-startup/relay/config/fingerprint').read_text().strip()
values={'SMP':'smp://'+finger+'@127.0.0.1:'+('15224' if os.environ.get('QA_FALLBACK')=='1' else '15223'),'SMP_DIRECT':'smp://'+finger+'@127.0.0.1:15223','SMP_ONE':'smp://'+finger+'@127.0.0.1:'+('15225' if os.environ.get('QA_FALLBACK')=='1' else '15223'),'XFTP':'xftp://'+finger+'@127.0.0.1:15443'}
if os.environ.get('QA_FALLBACK_DISTINCT')=='1':
 values['SMP']=values['SMP'].replace('@127.0.0.1:','@127.0.0.2:')
 values['SMP_ONE']=values['SMP_ONE'].replace('@127.0.0.1:','@127.0.0.3:')
for key,val in values.items():
 s,n=re.subn(r'(public static final String '+key+r'=")[^"]+(";)',lambda m:m[1]+val+m[2],s)
 assert n==1 or (key=='SMP_ONE' and n==0),key
copy=classes/'sources/com/nocturne/towns/transport/SimplexTransport.java';copy.parent.mkdir(parents=True,exist_ok=True);copy.write_text(s)
# The only substitution is the three relay addresses. No behavior changes to provider/adapter/model.
hashes={str(x.relative_to(a)):hashlib.sha256(x.read_bytes()).hexdigest() for x in [p,src/'transport/SimplexCore.java',src/'transport/SimplexTownPort.java',a/'src/chat/simplex/common/platform/CoreKt.java',src/'RemoteTownClient.java',src/'TownNetworkPort.java']}
(classes/'source-hashes.txt').write_text('\n'.join(k+' '+v for k,v in hashes.items())+'\n')
core=src/'transport/SimplexCore.java'
if os.environ.get('QA_DIAG_SOURCE')=='1':
 text=core.read_text();needle='detailCode=errorTag(result);throw new IllegalStateException'
 repl='detailCode=errorTag(result);if(command.startsWith("/_servers ")){JSONObject ce=result.optJSONObject("chatError");JSONObject et=ce==null?null:ce.optJSONObject("errorType");String message=et==null?"":et.optString("message");message=message.replaceAll("(?:smp|xftp)://[^\\\\s,;]+","<fixture-relay>").replaceAll("[A-Za-z0-9_+=/-]{30,}","<fixture-token>");System.out.println("SYNTHETIC_SERVER_VALIDATION "+message);};throw new IllegalStateException'
 assert needle in text;text=text.replace(needle,repl);core=classes/'sources/com/nocturne/towns/transport/SimplexCore.java';core.write_text(text)
paths=list(src.glob('*.java'))+[core,src/'transport/SimplexTownPort.java',a/'src/chat/simplex/common/platform/CoreKt.java',copy]+list((q/'stubs').rglob('*.java'))+[q/'src/com/nocturne/towns/transport/AdapterInviteWorker.java',bench/'NativeGameWorker.java',bench/'WirePrivacyAudit.java']
cp=':'.join([str(q/'json.jar'),str(root/'nocturne-towns/libs/zxing-core-3.5.3.jar')])
sdk=root/'android-native-sdk/jdk/bin/javac'
base=[str(sdk)]if sdk.exists()else['java','-jar',str(q/'ecj.jar'),'-17','-proc:none']
subprocess.run(base+['-cp',cp,'-d',str(classes)]+list(map(str,paths)),check=True)
print('PASS exact Java adapter/model source compile; only relay endpoint constants changed for loopback fixture',flush=True)

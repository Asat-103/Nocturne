package com.nocturne.towns.transport;
import android.content.Context;
import com.nocturne.towns.*;
import static com.nocturne.towns.TownProtocol.*;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;
import com.google.zxing.*;import com.google.zxing.common.*;import com.google.zxing.qrcode.*;
public final class AdapterInviteWorker{
 static final String CHAT_HOST="Synthetic fixture host message",CHAT_GUEST="Synthetic fixture guest message";
 static BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
 static void log(String s){System.out.println(s);System.out.flush();}
 static void ck(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static <T>T get(CompletableFuture<T> f)throws Exception{return f.get(110,TimeUnit.SECONDS);}
 interface Probe{boolean good()throws Exception;}
 static void waitFor(Probe p,String what)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(120);while(System.nanoTime()<end){if(p.good())return;Thread.sleep(300);}throw new AssertionError("Timed out: "+what);}
 static String wrapper(String raw){return "nocturne://join?invite="+android.net.Uri.encode(raw);}
 static String decodeActualQr(String wrap)throws Exception{
  BitMatrix code=new QRCodeWriter().encode(wrap,BarcodeFormat.QR_CODE,512,512);byte[] luma=new byte[512*512];for(int y=0;y<512;y++)for(int x=0;x<512;x++)luma[y*512+x]=(byte)(code.get(x,y)?17:255);
  PlanarYUVLuminanceSource src=new PlanarYUVLuminanceSource(luma,512,512,0,0,512,512,false);Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);hints.put(DecodeHintType.TRY_HARDER,true);hints.put(DecodeHintType.CHARACTER_SET,"UTF-8");
  try{return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(src)),hints).getText();}catch(ReaderException e){hints.put(DecodeHintType.PURE_BARCODE,true);return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(src)),hints).getText();}
 }
 static UUID town(RemoteTownClient a){return a.listTowns().get(0).townId();}
 static void host(RemoteTownClient a,SimplexTownPort port,Context ctx,boolean inviteOnly)throws Exception{
  get(a.connectAsync(true));log("PASS host adapter startup via production model");
  if(a.listTowns().isEmpty())get(a.createTownAsync("Synthetic Local Town"));UUID t=town(a);ck(a.canInvite(t),"host invite available");log("PASS actual UI-create Town route");
  if("1".equals(System.getenv("QA_FALLBACK"))){long before=ctx.getSharedPreferences("towns-transport-bindings",0).getAll().keySet().stream().filter(k->k.startsWith("host.")).count();boolean rejected=false;try{get(a.inviteAsync(t));}catch(Exception e){rejected=true;}ck(rejected,"dead primary returns explicit retry instead of auto invite");String diag=port.diagnostics();ck(diag.contains("relay-ready-retry"),"prepared backup typed diagnostic");long after=ctx.getSharedPreferences("towns-transport-bindings",0).getAll().keySet().stream().filter(k->k.startsWith("host.")).count();ck(after==before,"no app pending invitation from failed first operation");log("PASS real failed primary, backup selected, no implicit resend; explicit second tap");}String raw=get(a.inviteAsync(t));ck(raw.startsWith("nocturne-town:"),"owned invite prefix");String wrap=wrapper(raw);String decoded=decodeActualQr(wrap);ck(wrap.equals(decoded),"QR decodes to exact share wrapper");ck(raw.equals(SimplexTransport.extractInvite(decoded)),"QR decoded link roundtrip canonical exact");log("PASS production inviteAsync and actual 512px QR roundtrip");if(inviteOnly)return;
  // Relay this synthetic invitation only over the private process-to-process pipe; orchestration never logs it.
  log("PIPE_INVITE:"+Base64.getEncoder().encodeToString(decoded.getBytes(StandardCharsets.UTF_8)));
  waitFor(()->a.snapshot(t).members().size()==2,"actual authenticated member state");log("PASS host authenticated member roster");
  waitFor(()->a.chatHistory(t).stream().anyMatch(m->m.text().equals(CHAT_GUEST)),"host receives guest chat");
  long item=get(a.sendChatTrackedAsync(t,CHAT_HOST));ck(item>0,"actual sent item ID");log("PASS host receives guest message and sends tracked reply");
  // Guest explicitly tells parent completion, then parent tells host to close; no invite payload printed.
  in.readLine();
 }
 static void guest(RemoteTownClient a)throws Exception{
  get(a.connectAsync(true));log("PASS guest adapter startup via production model");
  String encoded=in.readLine();ck(encoded!=null,"fixture invitation provided");String decoded=new String(Base64.getDecoder().decode(encoded),StandardCharsets.UTF_8);
  get(a.joinInviteAsync(decoded));log("PASS actual UI joinInviteAsync accepts decoded QR link");
  waitFor(()->!a.listTowns().isEmpty()&&a.isSynchronized(town(a))&&a.snapshot(town(a)).members().size()==2,"guest bound town + synchronized public state");
  UUID t=town(a);log("PASS guest bound authenticated town, full public roster");
  long item=get(a.sendChatTrackedAsync(t,CHAT_GUEST));ck(item>0,"guest actual item ID");
  waitFor(()->a.chatHistory(t).stream().anyMatch(m->m.text().equals(CHAT_HOST)),"guest receives tracked host message");log("PASS guest actual group message roundtrip");
  try{get(a.joinInviteAsync(decoded));log("Replay returned without additional membership");}catch(Exception acceptedRejection){log("PASS one-use replay rejected without duplicating Town");}
  ck(a.listTowns().size()==1&&a.snapshot(t).members().size()==2,"no duplicate join or membership replay");log("PASS no duplicate joining from reused invite");
 }
 public static void main(String[] a)throws Exception{
  File home=new File(a[1]);Context c=new Context(new File(home,"core"));SimplexTownPort port=new SimplexTownPort(c);RemoteTownClient r=RemoteTownClient.open(new File(home,"model"),a[0].startsWith("host")?"Synthetic Host":"Synthetic Guest",port);
  boolean failed=false;try{if(a[0].startsWith("host"))host(r,port,c,a[0].equals("host-check"));else guest(r);log("DONE "+a[0]);}catch(Throwable e){failed=true;Throwable x=e;while(x.getCause()!=null)x=x.getCause();log("ERROR_CATEGORY "+a[0]+" "+x.getClass().getSimpleName());for(StackTraceElement frame:x.getStackTrace()){if(frame.getClassName().startsWith("com.nocturne")&&frame.getLineNumber()>0){log("AT "+frame.getClassName()+"."+frame.getMethodName()+":"+frame.getLineNumber());break;}}log(port.diagnostics().replace('\n',' '));String msg=x.getMessage();if(msg!=null&&java.util.Set.of("Unexpected relay invitation","Core command refused","Connect first","Too many outstanding invites; wait or create a new invitation later").contains(msg))log("KNOWN_SAFE_ERROR "+msg);try{var tf=SimplexTownPort.class.getDeclaredField("transport");tf.setAccessible(true);Object transport=tf.get(port);var cf=transport.getClass().getDeclaredField("core");cf.setAccessible(true);Object core=cf.get(transport);var code=core.getClass().getDeclaredMethod("diagnosticCode");code.setAccessible(true);log("SAFE_CORE_TAG "+code.invoke(core));}catch(Exception ignored){}log("FAIL "+a[0]);}finally{r.close();Thread.sleep(1800);}System.exit(failed?1:0);
 }
}

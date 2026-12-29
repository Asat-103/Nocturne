package com.nocturne.towns;
import java.nio.charset.StandardCharsets;import java.util.*;import org.json.*;
import static com.nocturne.towns.TownProtocol.*;
/** Test-only analysis of actual provider group message history; no raw packets retained/logged. */
public final class WirePrivacyAudit {
 private WirePrivacyAudit(){}
 public static int audit(List<TownNetworkPort.Inbound> history,String marker,UUID current)throws Exception{
  RemoteWire.Assembler assembler=new RemoteWire.Assembler();int count=0;
  for(TownNetworkPort.Inbound in:history){
   String text=in.text();if(text.contains(marker))throw new AssertionError("private marker in actual group chat");
   if(!text.startsWith(RemoteWire.PREFIX))continue;
   Optional<RemoteWire.Message> packet=assembler.accept("actual:"+in.localGroupId()+":"+in.memberId(),text);if(!packet.isPresent())continue;
   RemoteWire.Message m=packet.get();count++;
   if(new String(m.body(),StandardCharsets.ISO_8859_1).contains(marker))throw new AssertionError("private marker in group wire body");
   switch(m.kind()){
    case CLAIM:case REPLY:case COMMAND:throw new AssertionError("private command/reply lane in group history");
    case EVENT:{EventFrame event=RemoteWire.event(m.body());if(event.payload() instanceof GameArchived archive&&archive.archive().gameId().equals(current)&&archive.archive().publishedGrim().isPresent())throw new AssertionError("premature explicit archive reveal");break;}
    case HOST:RemoteWire.hostNotice(m.body());break;
    case SYNC:case DISCOVER:RemoteWire.sync(m.body());break;
    case SNAPSHOT:{RemoteWire.Snapshot snap=RemoteWire.snapshot(m.body());for(ArchiveView archive:snap.view().archivedGames())if(archive.gameId().equals(current)&&archive.publishedGrim().isPresent())throw new AssertionError("premature explicit archive reveal");break;}
   }
  }return count;
 }
 public static JSONArray directTiming(JSONArray items)throws Exception{
  JSONArray out=new JSONArray();RemoteWire.Assembler assembler=new RemoteWire.Assembler();
  for(int k=0;k<items.length();k++){JSONObject item=items.getJSONObject(k),content=item.optJSONObject("content"),dir=item.optJSONObject("chatDir"),meta=item.optJSONObject("meta");if(content==null||dir==null||meta==null)continue;JSONObject body=content.optJSONObject("msgContent");if(body==null)continue;String text=body.optString("text"),direction=dir.optString("type");if(!text.startsWith(RemoteWire.PREFIX))continue;
   Optional<RemoteWire.Message> packet=assembler.accept("audited-direct:"+direction,text);if(!packet.isPresent())continue;RemoteWire.Message m=packet.get();UUID request;
   if(m.kind()==RemoteWire.Kind.CLAIM)request=RemoteWire.claim(m.body()).request().requestId();
   else if(m.kind()==RemoteWire.Kind.REPLY){RemoteWire.Response response=RemoteWire.reply(m.body());if(!(response.receipt() instanceof Claimed)&&response.error()!=Code.TOKEN_UNAVAILABLE)continue;request=response.request();}
   else continue;
   // Only synthetic request correlation and timing; never role, cipher, key, link, seat or contact IDs.
   out.put(new JSONObject().put("request",request.toString()).put("kind",m.kind().name()).put("direction",direction).put("createdAt",meta.optString("createdAt")).put("itemTs",meta.optString("itemTs")).put("updatedAt",meta.optString("updatedAt")));
  }return out;
 }
}

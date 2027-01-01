package com.nocturne.towns.transport;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.lang.reflect.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class SimplexCore18Spec {
 @Test public void envelopeParsingFailsClosed()throws Exception{
  Assert.assertEquals("cmdOk",SimplexCore.parseResponse("{\"result\":{\"type\":\"cmdOk\"}}").getString("type"));
  Assert.assertEquals("cmdOk",SimplexCore.parseResponse("{\"resp\":{\"type\":\"cmdOk\"}}").getString("type"));
  Assert.assertEquals("unexpectedRemoteHost",SimplexCore.parseResponse("{\"remoteHostId\":1,\"result\":{\"type\":\"cmdOk\"}}").getJSONObject("chatError").getString("type"));
  Assert.assertEquals("denied",SimplexCore.parseResponse("{\"error\":{\"type\":\"denied\"},\"result\":{\"type\":\"cmdOk\"}}").getJSONObject("chatError").getString("type"));
  Assert.assertEquals("invalidEnvelope",SimplexCore.parseResponse("{\"result\":null}").getJSONObject("chatError").getString("type"));
 }
 static JSONObject record(String address,boolean preset,boolean enabled)throws Exception{return new JSONObject().put("server",address).put("preset",preset).put("enabled",enabled).put("deleted",false);}
 static JSONArray relays(boolean preset,boolean extra,boolean chat)throws Exception{
  JSONObject local=new JSONObject().put("smpServers",new JSONArray().put(record("smp://fixture",preset,true))).put("xftpServers",new JSONArray().put(record("xftp://fixture",false,true))).put("chatRelays",new JSONArray());
  if(extra)local.getJSONArray("smpServers").put(record("smp://other",false,true));if(chat)local.getJSONArray("chatRelays").put(new JSONObject().put("enabled",true));return new JSONArray().put(local);
 }
 @Test public void relayReadbackMustBeExact()throws Exception{
  var method=SimplexCore.class.getDeclaredMethod("verifyRelays",JSONArray.class,String.class,String.class);method.setAccessible(true);SimplexCore core=new SimplexCore();
  method.invoke(core,relays(false,false,false),"smp://fixture","xftp://fixture");
  for(var bad:new JSONArray[]{relays(true,false,false),relays(false,true,false),relays(false,false,true)})try{method.invoke(core,bad,"smp://fixture","xftp://fixture");Assert.fail("Unexpected relay accepted");}catch(InvocationTargetException expected){Assert.assertTrue(expected.getCause() instanceof IllegalStateException);}
  try{core.createGroup("Fixture");Assert.fail("Unconfigured relay action accepted");}catch(IllegalStateException expected){}
 }
}

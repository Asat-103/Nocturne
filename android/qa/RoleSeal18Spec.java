package com.nocturne.towns;
import static com.nocturne.towns.TownProtocol.*;
import java.security.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class RoleSeal18Spec {
 static UUID id(long n){return new UUID(1,n);}
 static RoleSeal.Context context(long request,String member){return new RoleSeal.Context(id(1),id(2),id(3),id(request),new AuthorityStamp(id(4),9,id(5)),member);}
 static ScriptRef script(){return new ScriptRef("test","Fixture",ScriptKind.FULL,List.of(new PublicCharacter("imp","Imp","demon","Fixture")));}
 @Test public void oneShotSealAndNoReplay()throws Exception {
  Assert.assertTrue(RoleSeal.providerAvailable());
  try(RoleSeal.Prepared prep=RoleSeal.prepare();RoleSeal.Recipient recipient=prep.activate(System.nanoTime())){
   EphemeralReveal source=new EphemeralReveal(new RoleSpec("imp","Private source name",Team.DEMON));
   byte[] cipher=RoleSeal.seal(RoleSeal.validateRecipient(recipient.publicKey()),source,context(6,"member"));
   Assert.assertEquals(256,cipher.length);Assert.assertEquals(0,source.remainingMillis());
   try(EphemeralReveal opened=recipient.open(cipher,context(6,"member"),script())){
    Assert.assertArrayEquals("imp".toCharArray(),opened.copyRoleId());Assert.assertArrayEquals("Imp".toCharArray(),opened.copyRoleLabel());Assert.assertEquals(Team.DEMON,opened.team());Assert.assertTrue(opened.remainingMillis()<=7000);
   }
   Assert.assertEquals(0,recipient.remainingMillis());try{recipient.open(cipher,context(6,"member"),script());Assert.fail("replay");}catch(IllegalStateException expected){}
  }
 }
 @Test public void wrongContextConsumesKeyAndExpiryIsFailClosed()throws Exception{
  try(RoleSeal.Prepared prep=RoleSeal.prepare();RoleSeal.Recipient recipient=prep.activate(System.nanoTime())){
   byte[] cipher=RoleSeal.seal(RoleSeal.validateRecipient(recipient.publicKey()),new EphemeralReveal(new RoleSpec("imp","Imp",Team.DEMON)),context(6,"member"));
   try{recipient.open(cipher,context(7,"other"),script());Assert.fail("cross-recipient replay");}catch(GeneralSecurityException expected){}
   Assert.assertEquals(0,recipient.remainingMillis());
  }
  try(RoleSeal.Prepared prep=RoleSeal.prepare()){
   try{prep.activate(System.nanoTime()-7_100_000_000L);Assert.fail("expired tap");}catch(GeneralSecurityException expected){}
   try{prep.activate(System.nanoTime());Assert.fail("closed prepared key");}catch(GeneralSecurityException expected){}
  }
  Assert.assertFalse(RoleSeal.supportedRole(new RoleSpec("bad role","Bad",Team.DEMON)));Assert.assertFalse(RoleSeal.supportedRole(null));
  try{RoleSeal.validateRecipient(new byte[10]);Assert.fail("malformed key");}catch(GeneralSecurityException expected){}
 }
}

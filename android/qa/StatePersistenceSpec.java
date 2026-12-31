package com.pocketgrimoire.v2.nativeapp;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class StatePersistenceSpec {
 static class Fake implements StatePersistence.Storage {
    final Map<String,String> strings=new HashMap<>();
    final Map<String,Boolean> flags=new HashMap<>();
    int calls;final Set<Integer> failures=new HashSet<>();
    public String text(String key){return strings.get(key);}
    public boolean flag(String key){return flags.getOrDefault(key,false);}
    public boolean commit(Map<String,String>s,Map<String,Boolean>f,Set<String>r){calls++;if(failures.contains(calls))return false;strings.putAll(s);flags.putAll(f);for(String k:r){strings.remove(k);flags.remove(k);}return true;}
 }
 @Test public void exactQuarantineAndRepairTransaction(){
    Fake f=new Fake();StatePersistence p=new StatePersistence(f);
    String damaged="malformed bytes \t {";
    assertTrue(p.save(damaged)); f.failures.add(2);
    assertFalse(p.quarantine(damaged));assertTrue(p.recoveryBlocked());assertTrue(p.recoveryPending());assertEquals(damaged,p.damagedSave());assertEquals(damaged,p.state());
    assertFalse(p.save("must not overwrite"));assertEquals(2,f.calls);
    f.failures.add(3);assertFalse(p.restore("validated state"));assertTrue(p.recoveryBlocked());assertEquals(damaged,p.state());
    f.failures.add(5);assertFalse(p.restore("validated state"));assertFalse(p.recoveryBlocked());assertTrue(p.recoveryPending());assertNull(p.state());assertEquals(damaged,p.damagedSave());
    assertTrue(p.needsRecoveryNotice());p.markRecoveryNoticeSeen();assertFalse(p.needsRecoveryNotice());
    assertTrue(p.restore("validated state"));assertEquals("validated state",p.state());assertFalse(p.recoveryPending());assertEquals(damaged,p.damagedSave());
 }
 @Test public void commitFailureDoesNotClearPriorState(){
   Fake f=new Fake();StatePersistence p=new StatePersistence(f);assertTrue(p.save("prior"));
   f.failures.add(2);assertFalse(p.save("new"));assertEquals("prior",p.state());
   f.failures.add(3);assertFalse(p.restore("new"));assertEquals("prior",p.state());assertFalse(p.recoveryPending());
 }
}

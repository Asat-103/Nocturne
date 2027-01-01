package com.nocturne.towns;

import static com.nocturne.towns.TownProtocol.*;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

/** Contract regression coverage independent of the Android renderer. */
public class TownContract19Spec {
    private static UUID id(long n) { return new UUID(1,n); }
    @Test public void copiesAndFreezesEveryCollection() {
        var roster=new ArrayList<>(List.of(new PublicCharacter("imp","Imp","demon","Ability")));
        var script=new ScriptRef("id","Script",ScriptKind.FULL,roster); roster.clear();
        assertEquals(1,script.roster().size());
        assertThrows(UnsupportedOperationException.class,()->script.roster().clear());
        var roles=new ArrayList<>(List.of(new RoleSpec("secret","Private role",Team.DEMON)));
        var bag=new SetBag(id(1),2,roles,null); roles.clear();
        assertEquals(1,bag.roles().size());
        assertThrows(UnsupportedOperationException.class,()->bag.roles().clear());
        assertThrows(NullPointerException.class,()->new SetBag(id(1),2,Arrays.asList((RoleSpec)null),null));
        var seats=new ArrayList<>(List.of(new SeatView(id(2),"Player",true,false,false)));
        var available=new ArrayList<>(List.of(id(3))); var slots=new ArrayList<>(List.of(new SlotView(1,id(3),false)));
        var view=new GameView(id(1),id(4),"Game",script,Stage.DRAWING,5,1,null,0,seats,available,slots);
        seats.clear(); available.clear(); slots.clear();
        assertEquals(1,view.seats().size()); assertEquals(1,view.availableTokens().size()); assertEquals(1,view.slots().size());
        assertThrows(UnsupportedOperationException.class,()->view.seats().clear());
        var published=new ArrayList<>(List.of(new PublishedRole(id(2),"imp","Imp",Team.DEMON)));
        var archive=new ArchiveView(id(1),id(4),"Game",script,5,3,Winner.EVIL,view.seats(),Optional.of(published)); published.clear();
        assertEquals(1,archive.publishedGrim().get().size());
        assertThrows(UnsupportedOperationException.class,()->archive.publishedGrim().get().clear());
    }
    @Test public void valueSemanticsRedactionAndNullableInvalidInput() {
        var actual=new RoleSpec("secret","Private role",Team.DEMON); var shown=new RoleSpec("visible","Shown role",Team.TOWNSFOLK);
        var entry=new BagEntry(actual,shown); var copy=new BagEntry(new RoleSpec("secret","Private role",Team.DEMON),shown);
        assertEquals(entry,copy); assertEquals(entry.hashCode(),copy.hashCode());
        var cmd=new SetPrivateBag(id(1),1,List.of(entry),"Private reason");
        assertEquals(cmd,new SetPrivateBag(id(1),1,List.of(copy),"Private reason"));
        assertEquals(cmd.hashCode(),new SetPrivateBag(id(1),1,List.of(copy),"Private reason").hashCode());
        assertFalse(cmd.toString().contains("Private reason")); assertFalse(entry.toString().contains("secret"));
        assertFalse(new Request(id(7),id(8),1,cmd).toString().contains("secret"));
        assertEquals("Session[private]",new Session(id(8)).toString());
        assertNull(new SetBag(id(1),1,null,null).roles());
        assertNull(new CreateGame(null,null).script());
        assertNull(new Request(id(1),null,0,null).command());
        assertNull(new RoleSpec(null,null,null).team());
    }
    @Test public void revealCopyAndExpiryRemainFailClosed() {
        var reveal=new EphemeralReveal(new RoleSpec("imp","Secret",Team.DEMON));
        var copy=reveal.copyRoleId();copy[0]='x';assertArrayEquals("imp".toCharArray(),reveal.copyRoleId());
        assertEquals("EphemeralReveal[private]",reveal.toString());
        reveal.limitToLocalTap(System.nanoTime()-7_100_000_000L);
        assertEquals(0,reveal.remainingMillis());
        assertThrows(IllegalStateException.class,reveal::copyRoleId);
        assertThrows(IllegalStateException.class,reveal::team);
        reveal.close();
    }
}

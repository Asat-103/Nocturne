package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.*;import android.view.*;import android.widget.*;
import java.util.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class GlossaryQuerySpec {
    List<GrimoireData.Role> legacy(CharactersUi ui,CharactersUi.CatalogState options,boolean picking,Set<String> favouriteIds){
        ArrayList<GrimoireData.Role> result=new ArrayList<>();String q=CharactersUi.fold(options.query);
        for(int i=0;i<ui.all.size();i++){GrimoireData.Role r=ui.all.get(i);
            boolean source=options.source==3?favouriteIds.contains(r.id)&&(picking||ui.isHomebrew(r)==(ui.state.tab==1)):options.source==2||options.source==1&&ui.isHomebrew(r)||options.source==0&&!ui.isHomebrew(r);
            if(!source||picking&&!ui.playableIds.contains(r.id)||!options.teams.contains(r.team)||!options.editions.contains(ui.roleEdition(r)))continue;
            if(!q.isEmpty()){boolean matches=true;for(String part:q.split("\\s+"))if(!ui.searchText.get(i).contains(part)){matches=false;break;}if(!matches)continue;}result.add(r);
        }
        Comparator<GrimoireData.Role> alphabetical=Comparator.comparing(r->CharactersUi.fold(r.name));
        Comparator<GrimoireData.Role> ordered=options.order==1?alphabetical.reversed():options.order==2?Comparator.<GrimoireData.Role>comparingInt(r->CharactersUi.rank(r.team,CharactersUi.TEAMS)).thenComparing(alphabetical):options.order==3?Comparator.<GrimoireData.Role>comparingInt(r->CharactersUi.rank(ui.roleEdition(r),CharactersUi.EDITIONS)).thenComparing(alphabetical):alphabetical;
        if(options.grouping==0)ordered=Comparator.<GrimoireData.Role>comparingInt(r->CharactersUi.rank(r.team,CharactersUi.TEAMS)).thenComparing(ordered);
        else if(options.grouping==1)ordered=Comparator.<GrimoireData.Role>comparingInt(r->CharactersUi.rank(ui.roleEdition(r),CharactersUi.EDITIONS)).thenComparing(ordered);
        result.sort(ordered);return result;
    }
    @Test public void exactLegacyPublicRosterSelections(){
        Context c=RuntimeEnvironment.getApplication();new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();CharactersUi ui=new CharactersUi(a);
        HashSet<String> fav=new HashSet<>();for(int i=0;i<ui.all.size();i+=5)fav.add(ui.all.get(i).id);
        CharactersUi.CatalogState s=new CharactersUi.CatalogState();int tests=0;
        String[] terms={"","imp","each night","  LEARN\t a ","townsfolk","Fabled","demon  kill","impossible phrase","\u00a0","good evil"};
        for(boolean picking:new boolean[]{false,true})for(int tab=0;tab<2;tab++)for(int source=0;source<4;source++)
            for(int group=0;group<3;group++)for(int order=0;order<4;order++)for(String q:terms)for(int filter=0;filter<3;filter++){
                s.query=q;s.source=source;s.grouping=group;s.order=order;ui.state.tab=tab;
                s.teams.clear();s.editions.clear();s.teams.addAll(Arrays.asList(CharactersUi.TEAMS));s.editions.addAll(Arrays.asList(CharactersUi.EDITIONS));
                if(filter==1){s.teams.remove("demon");s.editions.remove("tb");}else if(filter==2){s.teams.clear();s.editions.clear();}
                Assert.assertEquals(legacy(ui,s,picking,fav),GlossaryQuery.INSTANCE.select(ui,s,picking,fav));tests++;
            }
        System.out.println("Glossary exact legacy parity "+tests+" query/filter/group/sort/source combinations over "+ui.all.size()+" roles");
    }
    @Test public void collapsedGroupRoundTrip(){
        CharactersUi.CatalogState original=new CharactersUi.CatalogState();
        original.grouping=0;
        original.collapsedGroups.add("0:Townsfolk");
        original.collapsedGroups.add("1:Trouble Brewing");
        Bundle bundle=GlossaryStateCodec.pack(original);
        CharactersUi.CatalogState restored=new CharactersUi.CatalogState();
        GlossaryStateCodec.unpack(restored,bundle);
        Assert.assertEquals(original.collapsedGroups,restored.collapsedGroups);
        Assert.assertEquals(original.grouping,restored.grouping);
        bundle.remove("collapsedGroups");
        GlossaryStateCodec.unpack(restored,bundle);
        Assert.assertTrue(restored.collapsedGroups.isEmpty());
    }
}

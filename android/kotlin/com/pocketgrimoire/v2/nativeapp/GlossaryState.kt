package com.pocketgrimoire.v2.nativeapp

import android.os.Bundle
import java.util.ArrayList
import java.util.LinkedHashSet

/** Exact persisted adaptive/session keys from the previous native controller.
 * No game assignments and no import-side writes: only public browser state. */
internal object GlossaryStateCodec{
    @JvmStatic fun pack(s:CharactersUi.CatalogState):Bundle=Bundle().apply{
        putString("query",s.query);putInt("grouping",s.grouping);putInt("order",s.order)
        putInt("first",s.first);putInt("offset",s.offset);putInt("source",s.source);putInt("lastSource",s.lastSource)
        putStringArrayList("teams",ArrayList(s.teams));putStringArrayList("editions",ArrayList(s.editions));putStringArrayList("collapsedGroups",ArrayList(s.collapsedGroups))
    }
    @JvmStatic fun unpack(s:CharactersUi.CatalogState,b:Bundle?){
        b?:return
        s.query=b.getString("query","");s.grouping=b.getInt("grouping");s.order=b.getInt("order")
        s.first=maxOf(0,b.getInt("first"));s.offset=b.getInt("offset");s.source=b.getInt("source");s.lastSource=b.getInt("lastSource")
        b.getStringArrayList("teams")?.let{s.teams.clear();s.teams.addAll(it)}
        b.getStringArrayList("editions")?.let{s.editions.clear();s.editions.addAll(it)}
        s.collapsedGroups.clear();b.getStringArrayList("collapsedGroups")?.let{s.collapsedGroups.addAll(it)}
    }
    @JvmStatic fun save(s:CharactersUi.UiState,out:Bundle){
        val b=Bundle()
        b.putInt("mode",s.mode);b.putInt("tab",s.tab);b.putInt("homebrewTab",s.homebrewTab)
        b.putBundle("official",pack(s.glossary));b.putBundle("saved",pack(s.homebrew))
        val d=s.discovery;val f=d.filter
        b.putInt("discoverPage",d.page);b.putBoolean("discoverGrid",d.grid);b.putInt("status",f.status)
        b.putInt("discoverFirst",d.first);b.putInt("discoverTop",d.top);b.putInt("sort",f.sort)
        b.putString("search",f.search);b.putString("creator",f.creator);b.putString("collection",f.collection)
        b.putStringArrayList("teams",ArrayList(f.teams));b.putStringArrayList("tags",ArrayList(f.tags))
        val c=s.collections
        b.putInt("collectionPage",c.page);b.putString("collectionQuery",c.filter.query);b.putBoolean("collectionCurated",c.filter.curated)
        b.putInt("collectionScroll",c.scrollY);b.putInt("collectionSort",c.filter.sort)
        out.putBundle("nocturne.catalogue.glossary",b)
    }
    @JvmStatic fun restore(s:CharactersUi.UiState,b:Bundle){
        s.mode=b.getInt("mode").coerceIn(0,1);s.tab=b.getInt("tab").coerceIn(0,1);s.homebrewTab=b.getInt("homebrewTab").coerceIn(0,2)
        unpack(s.glossary,b.getBundle("official"));unpack(s.homebrew,b.getBundle("saved"))
        val d=s.discovery;val f=d.filter
        d.page=maxOf(1,b.getInt("discoverPage",1));d.grid=b.getBoolean("discoverGrid")
        f.status=b.getInt("status",0).coerceIn(0,2);d.first=maxOf(0,b.getInt("discoverFirst",0));d.top=b.getInt("discoverTop",0)
        f.sort=b.getInt("sort");f.search=b.getString("search","");f.creator=b.getString("creator","");f.collection=b.getString("collection","")
        b.getStringArrayList("teams")?.let{f.teams.clear();f.teams.addAll(it)}
        // Retain the old addAll behavior for an already restored session.
        b.getStringArrayList("tags")?.let{f.tags.addAll(it)}
        val c=s.collections
        c.page=maxOf(1,b.getInt("collectionPage",1));c.filter.query=b.getString("collectionQuery","")
        c.filter.curated=b.getBoolean("collectionCurated",true);c.scrollY=maxOf(0,b.getInt("collectionScroll",0));c.filter.sort=b.getInt("collectionSort")
    }
}

/** Catalogue hydration/index, deliberately separated from view mounting.
 * Imported role discovery is only a read of retained, explicit selections. */
internal object GlossaryIndex {
    @JvmStatic fun reload(ui:CharactersUi)=reload(ui,true)
    @JvmStatic fun reload(ui:CharactersUi,rebuild:Boolean){
        val data=ui.data
        if(rebuild)ui.model=ScriptBuilderModel(data)
        val playable=ui.model.available()
        ui.playableIds.clear();playable.forEach{ui.playableIds.add(it.id)}
        ui.byId.clear();ui.byId.putAll(data.official);ui.importedById.clear()
        try{
            for(e in ui.homebrew.entries()){
                ui.importedById[e.id()]=e
                val role=e.role();ui.byId.putIfAbsent(role.id,role)
            }
        }catch(_:IllegalStateException){ui.a.toast("Homebrew collection unavailable; saved data retained")}
        ui.all.clear();ui.all.addAll(ui.byId.values)
        playable.forEach{ui.byId.putIfAbsent(it.id,it)}
        ui.searchText.clear()
        for(role in ui.all){
            val e=ui.importedById[role.id]
            ui.searchText.add(CharactersUi.fold(role.name+" "+role.id+" "+role.ability+" "+CharactersUi.teamLabel(role.team)+" "+
                CharactersUi.editionLabel(role.edition)+(if(e==null)"" else " Homebrew "+e.creator()+" "+e.sourceNamespace())))
        }
    }
}

/** The Java nested type names remain for existing native controllers and QA;
 * the mutable state now belongs to this Kotlin state model. */
internal open class GlossaryCatalogState{
    @JvmField var query=""
    @JvmField val teams=LinkedHashSet(CharactersUi.TEAMS.asList())
    @JvmField val editions=LinkedHashSet(CharactersUi.EDITIONS.asList())
    @JvmField var grouping=2
    @JvmField val collapsedGroups=LinkedHashSet<String>()
    @JvmField var order=0
    @JvmField var layout=0
    @JvmField var first=0
    @JvmField var offset=0
    @JvmField var source=0
    @JvmField var lastSource=0
}
internal open class GlossaryUiState{
    @JvmField var mode=0
    @JvmField var tab=0
    @JvmField var homebrewTab=0
    @JvmField val discovery=HomebrewDiscovery.Session()
    @JvmField val collections=HomebrewBrowseUi.Session()
    @JvmField val glossary=CharactersUi.CatalogState()
    @JvmField val homebrew=CharactersUi.CatalogState().apply{source=1;lastSource=1}
    @JvmField val picker=CharactersUi.CatalogState()
}

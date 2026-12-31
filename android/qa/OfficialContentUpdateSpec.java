package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.nio.file.Files;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.Assert;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

/** Real Android private storage + app hydration test. Publisher transport is injected
 * rather than depending on an internet connection or inserting fake roles in assets. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class OfficialContentUpdateSpec {
    static byte[] read(Context c,String path)throws IOException{
        try(InputStream in=c.getAssets().open(path)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];
            for(int n;(n=in.read(b))>=0;)out.write(b,0,n);return out.toByteArray();}
    }
    static JSONObject role(String id,String team)throws JSONException{
        return new JSONObject().put("id",id).put("name","Fixture "+id).put("edition",team.equals("fabled")?"fabled":"carousel")
            .put("team",team).put("setup",false).put("ability","Fixture ability").put("reminders",new JSONArray().put("Fixture reminder"));
    }
    static byte[] json(Object o){return o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);}
    @Test public void hydrateNewRolesAndPreserveOfflineBackup()throws Exception{
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        Context c=a.getApplicationContext();final int original=a.data.official.size();
        Assert.assertEquals(181,original);
        JSONObject collision=role("alpha08collision","townsfolk");
        c.getSharedPreferences("nocturne_homebrew_catalog",Context.MODE_PRIVATE).edit().putString("entries_v1",
            new JSONArray().put(new JSONObject().put("definition",collision)).toString()).commit();
        JSONArray rows=new JSONArray(new String(read(c,"data/roles.json"),java.nio.charset.StandardCharsets.UTF_8));
        rows.put(role("alpha08new","townsfolk")).put(role("alpha08fabled","fabled")).put(collision);
        byte[] roster=json(rows),nights=read(c,"data/nightsheet.json"),jinxes=read(c,"data/jinxes.json");
        byte[] fixtureArt=read(c,"characters/chef_g.webp");
        OfficialContentUpdates.Provider provider=(path,limit)->{
            switch(path){
                case "data/roles.json":return roster;
                case "data/nightsheet.json":return nights;
                case "data/jinxes.json":return jinxes;
                default: if(path.startsWith("characters/"))return fixtureArt;
                         throw new IOException("unknown fixture");
            }
        };
        OfficialContentUpdates.Result refreshed=OfficialContentUpdates.refresh(c,provider,false);
        Assert.assertEquals(2,refreshed.getAdditions());Assert.assertEquals(183,refreshed.getTotal());
        Assert.assertEquals(1,refreshed.getBlocked());Assert.assertEquals(0,refreshed.getMissingArt());
        Assert.assertEquals("running game catalogue remains immutable",181,a.data.official.size());
        GrimoireData d=new GrimoireData(a);
        Assert.assertEquals(183,d.official.size());
        Assert.assertFalse(d.official.containsKey("alpha08collision"));
        Assert.assertNotNull(d.role("alpha08new"));Assert.assertNotNull(d.role("alpha08fabled"));
        Bitmap b=d.roleArtAt(d.role("alpha08new"),"good",80);Assert.assertNotNull(b);
        Assert.assertArrayEquals(fixtureArt,OfficialContentUpdates.readArt(c,"characters/alpha08new_g.webp"));
        Assert.assertNull(OfficialContentUpdates.readArt(c,"characters/../../secrets.webp"));
        JSONArray script=new JSONArray().put(new JSONObject().put("id","_meta").put("name","Future fixture"))
            .put("chef").put("alpha08new").put("imp");
        JSONArray normal=d.normalizePublic(script);
        boolean embedded=false;
        for(int i=0;i<normal.length();i++){
            JSONObject role=normal.optJSONObject(i);
            if(role!=null&&role.optString("id").equals("alpha08new"))embedded=role.has("ability");
        }
        Assert.assertTrue("future official content carried with the script",embedded);
        d.applyScript(script,false);d.fabled.add("alpha08fabled");d.save();
        JSONObject backup=d.fullJson();
        Assert.assertEquals("alpha08fabled",backup.getJSONArray("supplementalRoles").getJSONObject(0).getString("id"));
        File snapshot=new File(c.getFilesDir(),"official-content-v1/catalogue.json");byte[] previous=Files.readAllBytes(snapshot.toPath());
        try{
            OfficialContentUpdates.refresh(c,(path,limit)->path.equals("data/jinxes.json")?json(new JSONArray().put(new JSONObject())):provider.get(path,limit),false);
            Assert.fail("Malformed publisher transaction accepted");
        }catch(Exception expected){}
        Assert.assertArrayEquals(previous,Files.readAllBytes(snapshot.toPath()));
        Assert.assertTrue(snapshot.delete());
        GrimoireData offline=new GrimoireData(a);
        Assert.assertEquals(181,offline.official.size());
        Assert.assertNotNull(offline.role("alpha08new"));Assert.assertNotNull(offline.role("alpha08fabled"));
        Assert.assertEquals("Fixture ability",offline.role("alpha08new").ability);
        Assert.assertEquals("Fixture ability",offline.role("alpha08fabled").ability);
        Assert.assertTrue(offline.supplementalRoleIds.contains("alpha08fabled"));
        Assert.assertTrue(offline.fabled.contains("alpha08fabled"));
        Assert.assertEquals("alpha08fabled",offline.gameJson().getJSONArray("supplementalRoles").getJSONObject(0).getString("id"));
    }
}

package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Public character IDs only. Independent of any game, player or imported draft. */
final class FavoriteRoles {
 private static final String PREFS="nocturne_character_favorites",KEY="ids";
 private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 static boolean valid(String id){return id!=null&&id.matches("[A-Za-z0-9_:-]{1,120}")&&!"_meta".equals(id);}
 static Set<String> ids(Context c){return new LinkedHashSet<>(prefs(c).getStringSet(KEY,Collections.emptySet()));}
 static boolean contains(Context c,String id){return valid(id)&&ids(c).contains(id);}
 static synchronized boolean set(Context c,String id,boolean favorite){if(!valid(id))return false;Set<String> all=ids(c);if(favorite)all.add(id);else all.remove(id);return prefs(c).edit().putStringSet(KEY,new LinkedHashSet<>(all)).commit();}
 private FavoriteRoles(){}
}

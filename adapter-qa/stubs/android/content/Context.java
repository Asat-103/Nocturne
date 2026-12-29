package android.content;
import java.io.*;import java.util.*;import java.util.concurrent.*;
/** Host-only synthetic paths/preferences. No Android/keystore claim. */
public final class Context {
 public static final int MODE_PRIVATE=0;
 final File home; final Map<String,SharedPreferences> prefs=new ConcurrentHashMap<>();
 public Context(File dir){home=dir;home.mkdirs();}
 public Context getApplicationContext(){return this;}
 public File getFilesDir(){return home;}
 public File getFileStreamPath(String name){return new File(home,name);}
 public SharedPreferences getSharedPreferences(String n,int mode){return prefs.computeIfAbsent(n,k->new SharedPreferences(new File(home,k+".properties")));}
}

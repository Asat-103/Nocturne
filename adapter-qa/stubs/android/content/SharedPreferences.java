package android.content;
import java.io.*;import java.util.*;
public final class SharedPreferences {
 final File path; final Map<String,Object> state=new HashMap<>();
 SharedPreferences(File p){path=p;if(path.isFile())try(ObjectInputStream i=new ObjectInputStream(new FileInputStream(path))){state.putAll((Map<String,Object>)i.readObject());}catch(Exception e){throw new RuntimeException(e);}}
 public synchronized String getString(String k,String d){Object x=state.get(k);return x instanceof String?(String)x:d;}
 public synchronized boolean getBoolean(String k,boolean d){Object x=state.get(k);return x instanceof Boolean?(Boolean)x:d;}
 public synchronized long getLong(String k,long d){Object x=state.get(k);return x instanceof Long?(Long)x:d;}
 public synchronized int getInt(String k,int d){Object x=state.get(k);return x instanceof Integer?(Integer)x:d;}
 public synchronized boolean contains(String k){return state.containsKey(k);}
 public synchronized Map<String,?> getAll(){return new HashMap<>(state);}
 public Editor edit(){return new Editor();}
 public class Editor {final Map<String,Object> set=new HashMap<>();final Set<String> rem=new HashSet<>();boolean clear;
 public Editor putString(String k,String v){set.put(k,v);rem.remove(k);return this;}public Editor putBoolean(String k,boolean v){set.put(k,v);rem.remove(k);return this;}public Editor putLong(String k,long v){set.put(k,v);rem.remove(k);return this;}public Editor putInt(String k,int v){set.put(k,v);rem.remove(k);return this;}public Editor remove(String k){set.remove(k);rem.add(k);return this;}public Editor clear(){clear=true;return this;}public void apply(){commit();}
 public boolean commit(){synchronized(SharedPreferences.this){if(clear)state.clear();rem.forEach(state::remove);state.putAll(set);try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(path))){o.writeObject(state);return true;}catch(IOException e){return false;}}}
 }
}

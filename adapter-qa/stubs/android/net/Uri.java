package android.net;import java.util.*;
public final class Uri {
 final java.net.URI u;Uri(String s){u=java.net.URI.create(s);}
 public static Uri parse(String s){return new Uri(s);}public String getScheme(){return u.getScheme();}public String getHost(){return u.getHost();}
 public String getFragment(){return u.getFragment();}
 public Set<String> getQueryParameterNames(){Set<String> out=new LinkedHashSet<>();String q=u.getRawQuery();if(q!=null)for(String t:q.split("&"))out.add(decode(t.split("=",2)[0]));return out;}
 public List<String> getQueryParameters(String n){List<String> out=new ArrayList<>();String q=u.getRawQuery();if(q!=null)for(String t:q.split("&")){String[] s=t.split("=",2);if(decode(s[0]).equals(n))out.add(s.length==2?decode(s[1]):"");}return out;}
 public String getQueryParameter(String n){List<String> a=getQueryParameters(n);return a.isEmpty()?null:a.get(0);}
 public static String decode(String s){if(s==null)return null;try{return java.net.URLDecoder.decode(s.replace("+","%2B"),java.nio.charset.StandardCharsets.UTF_8);}catch(Exception e){return s;}}
 public static String encode(String s){return java.net.URLEncoder.encode(s,java.nio.charset.StandardCharsets.UTF_8).replace("+","%20");}
}

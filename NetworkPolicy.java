package app.dalgatv.izle;

import java.net.URI;
import java.util.*;
import org.json.*;

final class NetworkPolicy {
 static final String AGENT="LydiaLive/7.9.2 (Android; Media3)";
 static final String ROOT="https://raw.githubusercontent.com/elnino9000/Dalga-TV/main/";

 private static String saved="";
 private static long timestamp;

 // Preserve the supplied transport. Configuration stays on HTTPS.
 static String media(String url){
  URI u=URI.create(url);
  if(u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||
     !u.getPath().matches("(?i).*\\.(m3u8|mpd)"))return "";
  if(u.getPort()==0||u.getPort()>65535)return "";
  return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))?url:"";
 }

 private static final java.util.regex.Pattern EXPIRY=java.util.regex.Pattern.compile("(?i)[?&](?:exp|expires|expiry)=([0-9]{10}(?:[0-9]{3})?)(?:&|$)");
 static boolean expired(String url,long now){
  if(url==null||url.indexOf('?')<0)return false;
  java.util.regex.Matcher match=EXPIRY.matcher(url);
  if(!match.find())return false;
  String value=match.group(1);
  long until=Long.parseLong(value)*(value.length()==10?1000L:1L);
  return until<=now;
 }
 static long stamp(String raw,long now){
  try{
   JSONObject data=new JSONObject(raw);
   data.getJSONArray("matches");
   long t=data.getLong("updated");
   return t>0&&t<=now+120000?t:0;
  }catch(Exception invalid){return 0;}
 }
 static synchronized void remember(String raw,long now){
  long t=stamp(raw,now);
  if(t>0&&t>=timestamp&&now-t<=600000){timestamp=t;saved=raw;}
 }
 static synchronized String cached(long now){
  return timestamp>0&&now-timestamp<=600000&&now>=timestamp-120000?saved:"";
 }
 static String mirror(String url){
  if(!url.startsWith(ROOT))return "";
  String path=url.substring(ROOT.length());
  if(!path.matches("(assets/)?[a-zA-Z0-9_-]+[.](json|txt|m3u)"))return "";
  return "https://cdn.jsdelivr.net/gh/elnino9000/Dalga-TV@main/"+path;
 }
 static String world(){
  long now=System.currentTimeMillis();
  String raw="";
  try{raw=Feeds.quick(Feeds.WORLD);}catch(Exception ignored){}
  remember(raw,now);
  String cache=cached(now);
  if(!cache.isEmpty())return cache;
  long newest=stamp(raw,now);
  try{
   String alt=Feeds.readPage(mirror(Feeds.WORLD),3500,4500);
   if(stamp(alt,now)>newest)raw=alt;
   remember(alt,now);
  }catch(Exception ignored){}
  // Feeds.world uses older reports only for matches corroborated by a live index.
  return stamp(raw,now)>0?raw:cached(now);
 }
 static boolean validPath(String line){return line.matches("/competitions/[a-z0-9-]{1,80}/[a-z0-9-]{1,140}/");}
 static List<String> leagues(List<String> bundled,String text){
  Set<String> paths=new LinkedHashSet<>(bundled);
  for(String line:text.split("\\r?\\n")){
   if(paths.size()>=3000)break;
   if(validPath(line))paths.add(line);
  }
  return Collections.unmodifiableList(new ArrayList<>(paths));
 }
}

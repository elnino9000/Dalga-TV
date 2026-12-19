package app.dalgatv.izle;

import java.net.URI;
import java.util.*;
import org.json.*;

final class NetworkPolicy {
 static final String AGENT="LydiaLive/6.0 (Android; Media3)";
 static final String ROOT="https://raw.githubusercontent.com/elnino9000/Dalga-TV/main/";
 private static long retryAfter;
 private static String saved="";
 private static long timestamp;

 // Only upgrade conventional HTTP. Never downgrade HTTPS or forward user info.
 static String media(String url){
  URI u=URI.create(url);
  if(u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||
     !u.getPath().matches("(?i).*\\.(m3u8|mpd)"))return "";
  if("https".equalsIgnoreCase(u.getScheme()))return url;
  if(!"http".equalsIgnoreCase(u.getScheme()))return "";
  if(Feeds.validSport(url))return url;
  if(u.getPort()!=-1&&u.getPort()!=80)return "";
  return "https://"+u.getHost()+u.getRawPath()+(u.getRawQuery()==null?"":"?"+u.getRawQuery());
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
 static synchronized boolean reserve(long now){
  if(now<retryAfter)return false;
  retryAfter=now+120000;
  return true;
 }
 static synchronized void limit(long now,long reset){
  retryAfter=Math.max(retryAfter,Math.min(now+3600000,Math.max(now+300000,reset)));
 }
 static String world(){
  long now=System.currentTimeMillis();
  String raw="";
  try{raw=Feeds.quick(Feeds.WORLD);}catch(Exception ignored){}
  remember(raw,now);
  String cache=cached(now);
  if(!cache.isEmpty())return cache;
  long newest=stamp(raw,now);
  if(reserve(now))try{
   JSONObject data=new JSONObject(Feeds.quick("https://api.github.com/repos/elnino9000/Dalga-TV/contents/live.json?ref=main"));
   String alt=new String(Base64.getMimeDecoder().decode(data.getString("content")),"UTF-8");
   if(stamp(alt,now)>newest)raw=alt;
   remember(alt,now);
  }catch(Exception ignored){}
  // Feeds.world uses older reports only for matches corroborated by a live index.
  return stamp(raw,now)>0?raw:cached(now);
 }
 static List<String> leagues(List<String> bundled,String text){
  Set<String> paths=new LinkedHashSet<>(bundled);
  for(String line:text.split("\\r?\\n")){
   if(paths.size()>=3000)break;
   if(line.matches("/competitions/[a-z0-9-]{1,80}/[a-z0-9-]{1,140}/"))paths.add(line);
  }
  return Collections.unmodifiableList(new ArrayList<>(paths));
 }
}

package app.dalgatv.izle;

import java.net.URI;
import java.util.*;
import org.json.*;

final class NetworkPolicy {
 static final String AGENT="LydiaLive/11.14 (Android; Media3)";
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
 static boolean expiring(String url,long now,long within){
  return expired(url,now+within);
 }
 static boolean expired(String url,long now){
  return expiresAt(url)<=now;
 }
 static long expiresAt(String url){
  if(url==null||url.indexOf('?')<0)return Long.MAX_VALUE;
  java.util.regex.Matcher match=EXPIRY.matcher(url);
  if(!match.find())return Long.MAX_VALUE;
  String value=match.group(1);
  long until=Long.parseLong(value)*(value.length()==10?1000L:1L);
  return until;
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
 // Use the shared report only for source hints on a live score fixture.
 // Never replace a recent valid snapshot with a stale mirror or an error page.
 interface ReportReader {String get(String url)throws Exception;}
 static String report(ReportReader reader,long now){
  String best=cached(now);
  long newest=stamp(best,now);
  for(String url:Arrays.asList(Feeds.WORLD,mirror(Feeds.WORLD))){
   if(Thread.currentThread().isInterrupted())break;
   try{
    String raw=reader.get(url);
    long updated=stamp(raw,now);
    if(updated>newest&&now-updated<=1500000){
     best=raw;newest=updated;remember(raw,now);
    }
    if(updated>0&&now-updated<=600000)break;
   }catch(InterruptedException stopped){Thread.currentThread().interrupt();break;}
    catch(Exception unavailable){/* try the independent mirror */}
  }
  return best;
 }
 static boolean validPath(String line){return line.matches("/competitions/[a-z0-9-]{1,80}/[a-z0-9-]{1,140}/");}
 static List<String> leagues(List<String> bundled,String text){
  Set<String> paths=new LinkedHashSet<>(bundled);
  for(String line:text.split("\\r?\\n")){
   if(validPath(line))paths.add(line);
  }
  return Collections.unmodifiableList(new ArrayList<>(paths));
 }
}

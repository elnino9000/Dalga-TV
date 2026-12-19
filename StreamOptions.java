package app.dalgatv.izle;

import java.net.*;
import java.util.*;
import org.json.JSONObject;

// Only presentation headers are accepted from a personal playlist.
final class StreamOptions {
 private static volatile Map<String,Map<String,String>> options=Collections.emptyMap();
 static void install(List<String[]> rows){
  Map<String,Map<String,String>> next=new HashMap<>();
  for(String[] row:rows)if(row.length>=4&&!row[3].isEmpty())next.put(row[1],parse(row[3]));
  options=next;
 }
 static Map<String,String> forUrl(String url){return options.getOrDefault(url,Collections.emptyMap());}
 static Map<String,String> parse(String raw){
  Map<String,String> result=new LinkedHashMap<>();
  try{
   JSONObject json=new JSONObject(raw);
   for(Iterator<String> keys=json.keys();keys.hasNext();){
    String key=keys.next();
    put(result,key,json.optString(key));
   }
  }catch(Exception ignored){}
  return Collections.unmodifiableMap(result);
 }
 static void pairs(Map<String,String> headers,String raw){
  for(String pair:raw.split("&")){
   int eq=pair.indexOf('=');
   if(eq<1)continue;
   try{put(headers,pair.substring(0,eq),URLDecoder.decode(pair.substring(eq+1),"UTF-8"));}catch(Exception ignored){}
  }
 }
 static void put(Map<String,String> headers,String key,String value){
  if(value.isEmpty()||value.length()>1024||!value.matches("[ -~]+"))return;
  key=key.toLowerCase(Locale.ROOT).trim().replaceFirst("^http-","");
  if(key.equals("user-agent")){headers.put("User-Agent",value);return;}
  if(!key.matches("referer|referrer|origin"))return;
  try{
   URI u=URI.create(value);
   if(u.getHost()==null||u.getUserInfo()!=null||!value.matches("https?://.+"))return;
   headers.put(key.equals("origin")?"Origin":"Referer",value);
  }catch(IllegalArgumentException invalid){}
 }
}

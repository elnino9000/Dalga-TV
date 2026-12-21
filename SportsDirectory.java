package app.dalgatv.izle;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.util.*;
import org.json.JSONArray;
import static app.dalgatv.izle.BroadcastGuide.*;

// Read the public stream metadata incrementally. An advertised quality only
// orders the probes. A foreign edition must not inherit a domestic channel.
final class SportsDirectory {
 static final String FEED="https://iptv-org.github.io/api/streams.json";
 final Map<String,String> names=new HashMap<>();
 SportsDirectory(String raw)throws Exception{
  JSONArray rows=new JSONArray(raw);
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.getJSONArray(i);
   names.put(row.getString(0).toLowerCase(Locale.ROOT),row.getString(1));
  }
 }
 void add(Map<String,Channel> pool,String tvg,String feed,String title,String url,String quality){
  tvg=tvg.toLowerCase(Locale.ROOT);
  String canonical=names.get(tvg);
  if(canonical==null)return;
  try{
   java.net.URL endpoint=new java.net.URL(url);
   if(!Feeds.normalPort(endpoint)||!endpoint.getHost().matches("(?i)[a-z0-9.-]+[.][a-z]{2,}")||
     endpoint.getHost().toLowerCase(Locale.ROOT).endsWith(".local"))return;
  }catch(java.net.MalformedURLException invalid){return;}
  if(feed.equalsIgnoreCase("international"))return;
  String region=iso(tvg.substring(tvg.lastIndexOf('.')+1));
  if(region.length()!=2)return;
  // Country-labelled services such as a Spanish feed of a UK platform
  // belong to the feed territory. Do not guess an ambiguous edition.
  String override=feed.matches("(?i)sd|hd|fhd|uhd|4k")?"":iso(feed);
  if(override.length()==2)region=override;
  else if(!feed.toLowerCase(Locale.ROOT).matches("(|sd|hd|fhd|uhd|4k|english|europe|main|default|international)"))return;
  if(title.isEmpty())title=canonical;
  if(override.isEmpty()&&key(title,region).equals(key(canonical,region)))title=canonical;
  String id=key(title,region);
  if(id.isEmpty())return;
  int h=Scout.hint(quality);
  Channel c=channel(pool,title,region);
  c.offer(url,h);
  if(c.urls.isEmpty())pool.remove(id);
 }
 void read(Map<String,Channel> pool,String body)throws IOException{
  try(JsonReader input=new JsonReader(new StringReader(body))){
   input.beginArray();
   while(input.hasNext()){
    String id="",feed="",title="",url="",quality="";boolean custom=false;
    input.beginObject();
    while(input.hasNext()){
     String k=input.nextName();
     if(input.peek()!=JsonToken.STRING){input.skipValue();continue;}
     String value=input.nextString();
     switch(k){
      case "channel":id=value;break;
      case "feed":feed=value;break;
      case "title":title=value;break;
      case "url":url=value;break;
      case "quality":quality=value;break;
      case "user_agent":case "referrer":custom|=!value.isEmpty();break;
     }
    }
    input.endObject();
    if(!custom)add(pool,id,feed,title,url,quality);
   }
   input.endArray();
  }
 }
}

package app.dalgatv.izle;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.util.*;
import org.json.JSONArray;
import java.util.regex.Pattern;
import static app.dalgatv.izle.BroadcastGuide.*;

// Read the public stream metadata incrementally. An advertised quality only
// orders the probes. A foreign edition must not inherit a domestic channel.
final class SportsDirectory {
 static final String FEED="https://iptv-org.github.io/api/streams.json";
 final Map<String,Integer> nationalIds=new HashMap<>();
 final Map<String,Channel> nationalNames=new HashMap<>();
 void classify(Collection<Channel> channels){
  for(Channel c:channels){
   Channel known=nationalNames.get(c.id);
   if(known!=null)c.inheritMenu(known);
  }
 }
 void includeNational(String raw)throws Exception{
  JSONArray rows=new JSONArray(raw);
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.getJSONArray(i);
   String id=row.getString(0).toLowerCase(Locale.ROOT);
   if(!id.endsWith(".tr"))continue;
   names.put(id,row.getString(1));
   nationalIds.put(id,10000+i);
   Channel known=new Channel(row.getString(1),"tr");
   if(!known.id.isEmpty()){
    known.nationalOrder=10000+i;
    nationalNames.put(known.id,known);
   }
  }
 }
 final Map<String,String> names=new HashMap<>();
 SportsDirectory(String raw)throws Exception{
  JSONArray rows=new JSONArray(raw);
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.getJSONArray(i);
   names.put(row.getString(0).toLowerCase(Locale.ROOT),row.getString(1));
  }
 }
 // A guide listing contributes identities only. Never promote an address
 // to a different market simply because the provider has the same name.
 final Map<String,Map<String,String>> targets=new HashMap<>();
 static final Pattern QUALITY_SUFFIX=Pattern.compile("(?i)\\s*(?:\\b(?:full hd|fhd|sd|[0-9]{3,4}p)|(?<![a-z])hd)$");
 static String signature(String name){
  return Feeds.norm(QUALITY_SUFFIX.matcher(name.trim()).replaceFirst("").replace("+"," Plus "));
 }
 void includeTargets(String raw)throws Exception{
  JSONArray rows=new JSONArray(raw);
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.getJSONArray(i);
   for(String region:row.getString(1).split(" ")){
    String title=row.getString(0);
    for(int j=0;j<row.length();j++){
     if(j==1)continue;
     String name=signature(row.getString(j));
     targets.computeIfAbsent(name,k->new LinkedHashMap<>()).putIfAbsent(region,title);
    }
   }
  }
 }
 void rememberTargets(BroadcastGuide guide){
  for(Map<String,String> editions:targets.values())
   editions.forEach((region,title)->guide.remember(title,region));
 }
 boolean target(Map<String,Channel> pool,String label,String region,String group,String url,int hint,String backup){
  if(label.isEmpty()||label.length()>100||targets.isEmpty())return false;
  Map<String,String> editions=targets.get(signature(label));
  if(editions==null)return false;
  if(region.isEmpty())region=iso(group);
  if(region.isEmpty()){
   if(editions.size()==1)region=editions.keySet().iterator().next();
   else region="int";
  }
  String title=editions.get(region);
  if(title==null&&region.equals("int"))title=label;
  if(title==null||key(title,region).isEmpty())return false;
  Channel c=channel(pool,title,region);
  if(publicUrl(url))c.offer(url,hint);
  if(!backup.isEmpty()&&Feeds.validSport(backup)&&publicUrl(backup))c.offer(backup,0);
  if(c.urls.isEmpty())pool.remove(c.id);
  return true;
 }
 static boolean publicUrl(String url){
  try{
   java.net.URL endpoint=new java.net.URL(url);
   if(!Feeds.normalPort(endpoint)||!endpoint.getHost().matches("(?i)[a-z0-9.-]+[.][a-z]{2,}")||
     endpoint.getHost().toLowerCase(Locale.ROOT).endsWith(".local"))return false;
  }catch(java.net.MalformedURLException invalid){return false;}
  return true;
 }
 // Metadata in independent playlists often lacks a stable TVG ID.
 static final Pattern SPORTS=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:sports?|sporttv|sporting|deportes?|esportes?|spor|calcio|f[uú]tbol|futebol|fußball|football|soccer|tennis|basketball|motorsport|cricket|rugby|golf|спорт|футбол|الرياضية|رياضة|体育|體育|スポーツ|스포츠)(?!\\p{L})");
 static final Pattern EVENT=Pattern.compile("(?iu)\\d{1,2}:\\d{2}|\\b(?:highlights|replay|schedule|offline|promo|trailer|event|test)\\b");
 void addLabel(Map<String,Channel> pool,String title,String region,String group,String url,int hint){
  if(title.isEmpty()||title.length()>100)return;
  boolean sport=SPORTS.matcher(group).find()||SPORTS.matcher(title).find();
  if(!sport&&!region.isEmpty()&&!region.equals("tr"))return;
  boolean known=!nationalNames.isEmpty()&&(region.isEmpty()||region.equals("tr"))&&nationalNames.containsKey(key(title,"tr"));
  if(!sport&&!known)return;
  if(region.isEmpty())region=iso(group);
  // Resolve untagged national channels before treating them as international.
  if(region.isEmpty()&&known)region="tr";
  if(!sport&&!region.equals("tr"))return;
  if(EVENT.matcher(title).find()||Directory.VERSUS.matcher(title).find()||!publicUrl(url))return;
  if(region.isEmpty())region="int";
  String id=key(title,region);
  if(id.isEmpty())return;
  Channel c=channel(pool,title,region);
  c.offer(url,hint);
  if(c.urls.isEmpty())pool.remove(id);
 }
 void add(Map<String,Channel> pool,String tvg,String feed,String title,String url,String quality){
  tvg=tvg.toLowerCase(Locale.ROOT);
  String canonical=names.get(tvg);
  if(canonical==null){
   String country=tvg.contains(".")?iso(tvg.substring(tvg.lastIndexOf('.')+1)):"";
   if(!feed.isEmpty()&&!feed.matches("(?i)sd|hd|fhd|uhd|4k|default|main|english"))country=iso(feed);
   int hint=Scout.hint(quality);
   if(!target(pool,title,country,"",url,hint,""))addLabel(pool,title,country,"",url,hint);
   return;
  }
  if(!publicUrl(url))return;
  String region=iso(tvg.substring(tvg.lastIndexOf('.')+1));
  if(region.length()!=2)return;
  // Country-labelled services such as a Spanish feed of a UK platform
  // belong to the feed territory. Do not guess an ambiguous edition.
  String override=feed.matches("(?i)sd|hd|fhd|uhd|4k")?"":iso(feed);
  if(override.length()==2||override.equals("int"))region=override;
  else if(feed.equalsIgnoreCase("DACH")&&Arrays.asList("de","at","ch").contains(region))region="int";
  else if(!feed.toLowerCase(Locale.ROOT).matches("(|sd|hd|fhd|uhd|4k|english|europe|main|default|international)"))return;
  boolean domestic=nationalIds.containsKey(tvg)&&region.equals("tr");
  // Preserve a known football station's identity if the displayed label is generic.
  Map<String,String> mapped=targets.get(signature(canonical));
  if(domestic||title.isEmpty())title=canonical;
  else if(mapped!=null&&mapped.containsKey(region)&&
    (title.matches("(?iu)(?:feed|stream|channel|live|hd|fhd|uhd)(?: *[0-9]+)?")||signature(title).equals(signature(canonical))))
   title=mapped.get(region);
  if(override.isEmpty()&&key(title,region).equals(key(canonical,region)))title=canonical;
  String id=key(title,region);
  if(id.isEmpty())return;
  int h=Scout.hint(quality);
  Channel c=channel(pool,title,region);
  if(domestic){
   c.nationalOrder=Math.min(c.nationalOrder,nationalIds.get(tvg));
  }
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

package app.dalgatv.izle;

import java.util.*;
import org.json.*;

// Short grace period for returning to the app. Only a real video check can
// renew the timestamp. Never persist signed HLS addresses or personal lists.
final class RecentLive {
 static final long TTL=90000;
 final Map<String,JSONObject> saved=new LinkedHashMap<>();
 static String key(Feeds.Match m){
  return m.eventId.isEmpty()?m.start+"|"+Feeds.team(m.home)+"|"+Feeds.team(m.away):m.eventId;
 }
 static boolean valid(JSONObject row,long now){
  long age=now-row.optLong("at");
  return age>=0&&age<TTL;
 }
 static boolean safe(String link,String id){
  return id.matches("[0-9]+")&&Feeds.supported(link)&&link.matches(".*[?&]eid="+id+"(&.*)?")||
   Feeds.validSport(link)&&!link.contains("?")&&!link.contains("/hls/stream");
 }
 void remember(Feeds.Match m,Map<String,String> links,long now){
  if(m.evidence.contains("Son kontrol")||links.isEmpty()||!LiveGate.eligible(m,now)||!Competitions.includes(m))return;
  try{
   JSONArray options=new JSONArray();
   for(Map.Entry<String,String> entry:links.entrySet()){
    if(!LiveGate.fullHd(Scout.height(entry.getKey()))||!safe(entry.getValue(),m.eventId))continue;
    options.put(new JSONArray().put(entry.getKey()).put(entry.getValue()));
    if(options.length()==5)break;
   }
   if(options.length()==0)return;
   JSONObject row=new JSONObject().put("at",now).put("home",m.home).put("away",m.away)
    .put("league",m.league).put("country",m.country).put("competition",m.competition)
    .put("id",m.eventId).put("start",m.start).put("options",options);
   saved.put(key(m),row);
  }catch(JSONException ignored){}
 }
 void read(String text,long now){
  try{
   JSONArray data=new JSONArray(text);
   for(int i=0;i<Math.min(data.length(),80);i++){
    JSONObject row=data.getJSONObject(i);
    if(!valid(row,now))continue;
    Feeds.Match m=fixture(row);
    if(Competitions.includes(m)&&LiveGate.eligible(m,now))saved.put(key(m),row);
   }
  }catch(Exception ignored){}
 }
 String write(long now){
  saved.values().removeIf(row->!valid(row,now));
  return new JSONArray(saved.values()).toString();
 }
 private Feeds.Match fixture(JSONObject row){
  Feeds.Match m=new Feeds.Match();
  m.home=row.optString("home");m.away=row.optString("away");m.league=row.optString("league");
  m.country=row.optString("country");m.competition=row.optString("competition");
  m.start=row.optLong("start");m.eventId=row.optString("id");m.time="Son kontrol";
  m.evidence.add("Son kontrol");
  return m;
 }
 LinkedHashMap<String,String> options(Feeds.Match m,long now){
  LinkedHashMap<String,String> result=new LinkedHashMap<>();
  JSONObject row=saved.get(key(m));
  if(row==null||!valid(row,now)||!LiveGate.eligible(m,now))return result;
  JSONArray pairs=row.optJSONArray("options");
  if(pairs==null)return result;
  for(int i=0;i<pairs.length();i++){
   JSONArray pair=pairs.optJSONArray(i);if(pair==null)continue;
   String url=pair.optString(1);
   if(LiveGate.fullHd(Scout.height(pair.optString(0)))&&safe(url,m.eventId))result.put(pair.optString(0),url);
  }
  return result;
 }
 List<Feeds.Match> restore(long now){
  List<Feeds.Match> result=new ArrayList<>();
  for(JSONObject row:saved.values()){
   if(!valid(row,now))continue;
   Feeds.Match m=fixture(row);
   for(Map.Entry<String,String> entry:options(m,now).entrySet()){
    String link=entry.getValue();
    if(Feeds.supported(link))m.web.put(entry.getKey(),link);
    else m.checked.put(entry.getKey(),link);
   }
   if(!m.web.isEmpty()||!m.checked.isEmpty())result.add(m);
  }
  result.sort(Comparator.comparingInt(Competitions::priority));
  return result;
 }
}
